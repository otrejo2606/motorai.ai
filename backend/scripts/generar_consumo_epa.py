#!/usr/bin/env python3
"""Genera la carga de consumo de referencia (catalog.fuel_economy) a partir del CSV publico de la EPA.

Fuente: U.S. EPA / DOE, https://www.fueleconomy.gov/feg/download.shtml (vehicles.csv, dominio publico).
El CSV es un dato externo: lealo siempre con `python3 -I` y deje el CSV en un directorio distinto al de este script.

    python3 -I backend/scripts/generar_consumo_epa.py /ruta/vehicles.csv \
        > backend/src/main/resources/db/reference/R__consumo_referencia_epa.sql

La salida es una migracion REPETIBLE de Flyway (se vuelve a aplicar sola cuando cambia el archivo) e idempotente
(ON CONFLICT DO NOTHING, id determinista = md5 de la clave): repetir la carga con un CSV mas nuevo solo agrega filas,
nunca reescribe ni borra. Sin dependencias fuera de la biblioteca estandar. La salida es ASCII puro y estable (mismo
CSV, mismo archivo byte a byte).

Reglas (las mismas claves las calcula FuelEconomyKeys.java; si cambia una, cambie la otra y sus pruebas):
  * Solo turismos, SUV, pickups y minivans (se excluyen las vans de carga y de pasajeros).
  * marca -> codigo del catalogo (VehicleCatalogCodes.slug); modelo -> clave sin tokens de traccion, carroceria ni
    hibrido ("RAV4 Hybrid AWD" -> RAV4; "F150 Pickup 2WD" -> F150; Mazda "3" y "Mazda3" -> 3).
  * MPG -> km/L multiplicando por 0,425144, un decimal; kWh/100 mi -> kWh/100 km dividiendo entre 1,609344.
  * Las variantes identicas (misma marca, modelo, anio, cilindrada, combustible, transmision y traccion) se promedian
    en una fila; `samples` dice cuantas eran y `source_ref` es el id EPA mas bajo del grupo.
"""
import csv
import re
import sys
import unicodedata
from collections import OrderedDict

MPG_TO_KML = 0.425144
KM_PER_MILE = 1.609344
SOURCE = 'EPA'
CHUNK = 500

EXCLUDED_CLASSES = ('vans', 'vans, cargo type', 'vans, passenger type', 'vans passenger')

# Tokens que no distinguen el modelo (traccion, carroceria, variante de combustible). Igual que FuelEconomyKeys.NOISE.
NOISE = frozenset((
    '2WD', '4WD', 'AWD', 'FWD', 'RWD', '4X4', '4X2',
    '2DR', '3DR', '4DR', '5DR', '2DOOR', '3DOOR', '4DOOR', '5DOOR',
    'PICKUP', 'WAGON', 'SEDAN', 'HATCHBACK', 'COUPE', 'CONVERTIBLE', 'CABRIOLET', 'CAB', 'CHASSIS',
    'HYBRID', 'PLUGIN', 'PHEV', 'FFV', 'BIFUEL', 'CNG', 'LPG', 'ELECTRIC', 'EV',
))


def slug_tokens(name):
    """Tokens A-Z0-9 en mayuscula, sin diacriticos (misma regla que VehicleCatalogCodes.slug)."""
    if name is None:
        return []
    pre = (name.replace('\u00df', 'ss').replace('\u00c6', 'AE').replace('\u00e6', 'ae')
           .replace('\u0141', 'L').replace('\u0142', 'l').replace('\u00d8', 'O').replace('\u00f8', 'o'))
    text = unicodedata.normalize('NFD', pre).upper()
    text = ''.join(c for c in text if unicodedata.category(c) != 'Mn')
    return [t for t in re.split(r'[^A-Z0-9]+', text) if t]


def make_code(name):
    tokens = slug_tokens(name)
    return '-'.join(tokens) if tokens else None


def model_tokens(make, model):
    """Tokens utiles del modelo: sin ruido y sin el nombre de la marca al inicio."""
    raw = re.sub(r'(?i)plug[- ]?in', 'plugin', model or '')
    raw = re.sub(r'(?i)bi[- ]?fuel', 'bifuel', raw)
    raw = re.sub(r'(?i)\b([2-5])[- ]?(door|dr)\b', r'\1dr', raw)
    tokens = slug_tokens(raw)
    useful = [t for t in tokens if t not in NOISE]
    if not useful:
        useful = tokens
    make_tokens = slug_tokens(make)
    if make_tokens and len(useful) > len(make_tokens) and useful[:len(make_tokens)] == make_tokens:
        useful = useful[len(make_tokens):]
    elif make_tokens and useful:
        joined = ''.join(make_tokens)
        if useful[0].startswith(joined) and len(useful[0]) > len(joined):
            useful = [useful[0][len(joined):]] + useful[1:]
    return useful


def model_key(make, model):
    tokens = model_tokens(make, model)
    return ''.join(tokens) if tokens else None


def fuel_type(row):
    atv = (row.get('atvType') or '').strip().lower()
    fuel1 = (row.get('fuelType1') or '').strip().lower()
    if atv == 'ev' or fuel1 == 'electricity':
        return 'ELECTRICO'
    if atv == 'plug-in hybrid':
        return 'HIBRIDO_PHEV'
    if atv == 'hybrid':
        return 'HIBRIDO'
    if fuel1 == 'diesel':
        return 'DIESEL'
    if fuel1 == 'natural gas':
        return 'GNC'
    if fuel1.endswith('gasoline'):
        return 'GASOLINA'
    return None


def transmission(row):
    trany = (row.get('trany') or '').strip().lower()
    if trany.startswith('manual'):
        return 'MANUAL'
    if not trany.startswith('automatic'):
        return None
    if 'variable gear' in trany or '(av' in trany or 'cvt' in trany:
        return 'CVT'
    if '(am' in trany:
        return 'DCT'
    return 'AUTOMATICA'


def drive_type(row):
    drive = (row.get('drive') or '').strip().lower()
    vclass = (row.get('VClass') or '').lower()
    if drive == 'front-wheel drive':
        return 'FWD'
    if drive == 'rear-wheel drive':
        return 'RWD'
    if drive == 'all-wheel drive':
        return 'AWD'
    if drive in ('4-wheel drive', 'part-time 4-wheel drive'):
        return '4X4'
    if drive == '4-wheel or all-wheel drive':
        truck = 'pickup' in vclass or 'sport utility' in vclass or 'special purpose' in vclass
        return '4X4' if truck else 'AWD'
    if drive == '2-wheel drive':
        return '4X2'
    return None


def number(value):
    try:
        parsed = float(value)
    except (TypeError, ValueError):
        return None
    return parsed if parsed > 0 else None


def displacement_cc(row):
    liters = number(row.get('displ'))
    if liters is None or liters > 12:
        return None
    return int(round(liters * 10)) * 100


def kml(mpg):
    return None if mpg is None else mpg * MPG_TO_KML


def kwh_100km(kwh_100mi):
    return None if kwh_100mi is None else kwh_100mi / KM_PER_MILE


def read(path):
    groups = OrderedDict()
    skipped = 0
    with open(path, newline='', encoding='utf-8', errors='replace') as handle:
        for row in csv.DictReader(handle):
            vclass = (row.get('VClass') or '').strip().lower()
            make = make_code(row.get('make'))
            model = model_key(row.get('make'), row.get('model'))
            fuel = fuel_type(row)
            try:
                year = int(row.get('year') or '')
                epa_id = int(row.get('id') or '')
            except ValueError:
                skipped += 1
                continue
            if (vclass in EXCLUDED_CLASSES or make is None or model is None or fuel is None
                    or year < 1984 or year > 2100 or len(make) > 60 or len(model) > 80):
                skipped += 1
                continue
            electric = fuel == 'ELECTRICO'
            city, highway, combined = (kml(number(row.get(k))) for k in ('city08', 'highway08', 'comb08'))
            kwh = kwh_100km(number(row.get('combE'))) if fuel in ('ELECTRICO', 'HIBRIDO_PHEV') else None
            if electric:
                city = highway = combined = None
                if kwh is None:
                    skipped += 1
                    continue
            elif city is None or highway is None or combined is None:
                skipped += 1
                continue
            key = (make, model, year, None if electric else displacement_cc(row), fuel, transmission(row),
                   drive_type(row))
            groups.setdefault(key, []).append((city, highway, combined, kwh, epa_id))
    return groups, skipped


def average(values):
    present = [v for v in values if v is not None]
    return None if not present else sum(present) / len(present)


def literal(value, decimals=None):
    if value is None:
        return 'NULL'
    if decimals is not None:
        return ('%.' + str(decimals) + 'f') % (round(value + 1e-9, decimals))
    if isinstance(value, int):
        return str(value)
    if not re.fullmatch(r'[A-Z0-9_-]+', value):
        raise ValueError('valor inesperado: %r' % (value,))
    return "'" + value + "'"


def sort_key(item):
    make, model, year, displacement, fuel, trans, drive = item[0]
    return (make, model, year, displacement or 0, fuel, trans or '', drive or '')


def emit(groups, skipped, out):
    rows = []
    for key, samples in sorted(groups.items(), key=sort_key):
        make, model, year, displacement, fuel, trans, drive = key
        rows.append('(' + ', '.join((
            literal(make), literal(model), literal(year), literal(displacement), literal(fuel), literal(trans),
            literal(drive),
            literal(average([s[0] for s in samples]), 1), literal(average([s[1] for s in samples]), 1),
            literal(average([s[2] for s in samples]), 1), literal(average([s[3] for s in samples]), 1),
            literal(len(samples)), literal(min(s[4] for s in samples)))) + ')')
    years = [key[2] for key in groups]
    out.write('-- Consumo de referencia por marca, modelo y anio (catalog.fuel_economy, tabla en V123).\n')
    out.write('-- GENERADO por backend/scripts/generar_consumo_epa.py: no lo edite a mano, vuelva a generarlo.\n')
    out.write('-- Fuente: U.S. EPA / DOE, fueleconomy.gov (vehicles.csv, dominio publico). Pruebas de laboratorio de\n')
    out.write('-- EE. UU.: es una referencia para una version equivalente, no el dato del fabricante en Costa Rica.\n')
    out.write('-- %d filas (anios modelo %d a %d); %d filas del CSV fuera de alcance o sin dato.\n'
              % (len(rows), min(years), max(years), skipped))
    out.write('-- Migracion repetible e idempotente: solo inserta (ON CONFLICT DO NOTHING); nunca reescribe ni borra.\n')
    out.write('-- Columnas: marca, modelo, anio, cc, combustible, transmision, traccion, km/L ciudad, carretera y\n')
    out.write('-- combinado, kWh/100 km, variantes promediadas, id EPA de referencia.\n')
    for start in range(0, len(rows), CHUNK):
        out.write('\nINSERT INTO catalog.fuel_economy (id, make_code, model_key, model_year, displacement_cc, fuel_type,'
                  ' transmission,\n                                  drive_type, city_kml, highway_kml, combined_kml,'
                  ' kwh_per_100km, samples, source,\n                                  source_ref, created_at,'
                  ' created_by)\n')
        out.write("SELECT md5(concat_ws('|', '" + SOURCE + "', v.make_code, v.model_key, v.model_year,"
                  " coalesce(v.displacement_cc::text, '-'),\n                     v.fuel_type,"
                  " coalesce(v.transmission::text, '-'), coalesce(v.drive_type::text, '-')))::uuid,\n"
                  "       v.make_code, v.model_key, v.model_year, v.displacement_cc::integer, v.fuel_type,"
                  " v.transmission::varchar,\n       v.drive_type::varchar, v.city_kml::numeric,"
                  " v.highway_kml::numeric, v.combined_kml::numeric,\n       v.kwh_per_100km::numeric, v.samples, '"
                  + SOURCE + "',\n       'fueleconomy.gov/id/' || v.epa_id, now(), 'system'\n  FROM (VALUES\n")
        chunk = rows[start:start + CHUNK]
        for index, row in enumerate(chunk):
            out.write('    ' + row + (',\n' if index < len(chunk) - 1 else '\n'))
        out.write('  ) AS v (make_code, model_key, model_year, displacement_cc, fuel_type, transmission, drive_type,'
                  ' city_kml,\n          highway_kml, combined_kml, kwh_per_100km, samples, epa_id)\n'
                  'ON CONFLICT (id) DO NOTHING;\n')
    return len(rows)


def main(argv):
    if len(argv) != 2:
        sys.stderr.write(__doc__)
        return 2
    groups, skipped = read(argv[1])
    if not groups:
        sys.stderr.write('El CSV no tiene filas utiles\n')
        return 1
    count = emit(groups, skipped, sys.stdout)
    sys.stderr.write('%d filas generadas, %d filas del CSV omitidas\n' % (count, skipped))
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
