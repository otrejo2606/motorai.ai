import type { BodyType, Currency, Drivetrain, Fuel } from '@motoria/api';
import { searchHref } from '../home/searchLinks';
import type { SearchState } from '../search/searchState';

/**
 * Portadas por categoría (add-portadas-categorias): /motos, /comerciales, /electricos, /cuadraciclos, /casas-rodantes y
 * /suv-4x4. Cada portada es una vitrina con su propio buscador; todos sus enlaces llevan a /search con filtros que ya
 * existen en GET /listings (sección, carrocería, combustible, tracción, cilindrada, carga, plazas). Las cifras salen de
 * GET /listings/facets con esos mismos filtros: nada se inventa.
 */
export const LANDING_SLUGS = ['motos', 'comerciales', 'electricos', 'cuadraciclos', 'casas-rodantes', 'suv-4x4'] as const;
export type LandingSlug = (typeof LANDING_SLUGS)[number];

/** Grupo de la faceta que cuenta un subtipo (las facetas de lista son disyuntivas: no se filtran por sí mismas). */
type FacetGroup = 'bodyTypes' | 'fuels' | 'drivetrains';

export interface LandingSubtype {
  /** Clave de texto en landing.<slug>.types.<key>. */
  key: string;
  patch: Partial<SearchState>;
  /** Valores de la faceta que suman su conteo; sin esto, la tarjeta no muestra cifra. */
  count?: { group: FacetGroup; values: string[] };
  icon: { kind: 'body'; value: BodyType } | { kind: 'fuel'; value: Fuel } | { kind: 'drivetrain'; value: Drivetrain };
}

export interface LandingChip {
  /** Clave de texto en landing.<slug>.chips.<key>. */
  key: string;
  patch: Partial<SearchState>;
}

/** Segundo campo del buscador: un filtro numérico mínimo del API o la marca (facets.makes). */
export type LandingExtraField =
  | { kind: 'min'; param: 'minDisplacement' | 'minCargoCapacityKg' | 'minSeats'; options: number[] }
  | { kind: 'make' };

export interface LandingCrossSell {
  key: string;
  to: string;
}

/** Foto de la portada (public/categorias) y su crédito (public/categorias/ATTRIBUTION.md). */
export interface LandingPhoto {
  src: string;
  author: string;
  license: string;
  source: string;
  /** Encuadre CSS (background-position / object-position). */
  position: string;
}

export interface Landing {
  slug: LandingSlug;
  /** Filtros que definen la categoría. */
  base: Partial<SearchState>;
  subtypes: LandingSubtype[];
  chips: LandingChip[];
  extra: LandingExtraField;
  maxPrices: Record<Currency, number[]>;
  crossSell: [LandingCrossSell, LandingCrossSell];
  photo: LandingPhoto | null;
}

const commons = (file: string) => 'https://commons.wikimedia.org/wiki/File:' + file;

/**
 * Fotos de Wikimedia Commons con licencia libre que permite uso comercial (autor y licencia en
 * public/categorias/ATTRIBUTION.md); null usa el degradado de la marca.
 */
const PHOTOS: Record<LandingSlug | 'gama-alta', LandingPhoto | null> = {
  motos: {
    src: '/categorias/motos.jpg',
    author: 'Steffen Prößdorf',
    license: 'CC BY-SA 4.0',
    source: commons('2021-07-24_Motorsport,_IDM,_86._Internationales_Schleizer_Dreieckrennen_1DX_7768_by_Stepro.jpg'),
    position: '70% 40%',
  },
  comerciales: {
    src: '/categorias/comerciales.jpg',
    author: 'Pierre André',
    license: 'CC BY-SA 4.0',
    source: commons('Bakersfield,_(CA)_Truck_Peterbilt_at_Flying_J_Travel_Plaza_(en2016)_(1).JPG'),
    position: '100% 40%',
  },
  electricos: {
    src: '/categorias/electricos.jpg',
    author: 'Calreyn88',
    license: 'CC BY-SA 4.0',
    source: commons('2022_Porsche_Taycan_GTS_Sport_Turismo.jpg'),
    position: '100% 50%',
  },
  cuadraciclos: {
    src: '/categorias/cuadraciclos.jpg',
    author: 'U4Racer4900',
    license: 'CC BY-SA 4.0',
    source: commons('33_Cody_Quattlebaum.jpg'),
    position: '100% 50%',
  },
  'casas-rodantes': {
    src: '/categorias/casas-rodantes.jpg',
    author: 'Kahvilokki',
    license: 'CC0',
    source: commons('20200526_Adria_Mobil_Matrix.jpg'),
    position: '70% 60%',
  },
  'suv-4x4': {
    src: '/categorias/suv-4x4.jpg',
    author: 'UltraTech66',
    license: 'CC BY-SA 4.0',
    source: commons('2023_Ford_Bronco_Raptor.jpg'),
    position: '70% 55%',
  },
  'gama-alta': {
    src: '/categorias/gama-alta.jpg',
    author: 'Calreyn88',
    license: 'CC BY-SA 4.0',
    source: commons('2015_Lamborghini_Huracan_1.jpg'),
    position: '70% 50%',
  },
};

const body = (value: BodyType) => ({ kind: 'body' as const, value });

export const WORK_BODY_TYPES: BodyType[] = ['TRUCK', 'MICROBUS', 'VAN', 'PICKUP'];
export const ELECTRIFIED_FUELS: Fuel[] = ['ELECTRIC', 'PLUG_IN_HYBRID', 'HYBRID'];

export const LANDINGS: Record<LandingSlug, Landing> = {
  motos: {
    slug: 'motos',
    base: { category: 'MOTORCYCLE' },
    subtypes: [
      { key: 'sport', patch: { bodyTypes: ['SPORT_BIKE'] }, count: { group: 'bodyTypes', values: ['SPORT_BIKE'] }, icon: body('SPORT_BIKE') },
      { key: 'naked', patch: { bodyTypes: ['NAKED'] }, count: { group: 'bodyTypes', values: ['NAKED'] }, icon: body('NAKED') },
      {
        key: 'dualSport',
        patch: { bodyTypes: ['DUAL_SPORT', 'ENDURO'] },
        count: { group: 'bodyTypes', values: ['DUAL_SPORT', 'ENDURO'] },
        icon: body('DUAL_SPORT'),
      },
      {
        key: 'touring',
        patch: { bodyTypes: ['TOURING', 'CRUISER'] },
        count: { group: 'bodyTypes', values: ['TOURING', 'CRUISER'] },
        icon: body('TOURING'),
      },
      { key: 'scooter', patch: { bodyTypes: ['SCOOTER'] }, count: { group: 'bodyTypes', values: ['SCOOTER'] }, icon: body('SCOOTER') },
    ],
    chips: [
      { key: 'superbike', patch: { bodyTypes: ['SPORT_BIKE'], minDisplacement: 1000 } },
      { key: 'supersport', patch: { bodyTypes: ['SPORT_BIKE'], minDisplacement: 600 } },
      { key: 'naked', patch: { bodyTypes: ['NAKED'] } },
      { key: 'dualSport', patch: { bodyTypes: ['DUAL_SPORT', 'ENDURO'] } },
      { key: 'touring', patch: { bodyTypes: ['TOURING'] } },
    ],
    extra: { kind: 'min', param: 'minDisplacement', options: [125, 250, 400, 600, 1000] },
    maxPrices: { CRC: [2_000_000, 4_000_000, 6_000_000, 10_000_000, 15_000_000, 25_000_000], USD: [4_000, 8_000, 12_000, 20_000, 30_000, 50_000] },
    crossSell: [
      { key: 'verify', to: '/verificar' },
      { key: 'financing', to: '/financiamiento' },
    ],
    photo: PHOTOS['motos'],
  },
  comerciales: {
    slug: 'comerciales',
    base: { bodyTypes: WORK_BODY_TYPES },
    subtypes: [
      { key: 'truck', patch: { bodyTypes: ['TRUCK'] }, count: { group: 'bodyTypes', values: ['TRUCK'] }, icon: body('TRUCK') },
      { key: 'pickup', patch: { bodyTypes: ['PICKUP'] }, count: { group: 'bodyTypes', values: ['PICKUP'] }, icon: body('PICKUP') },
      { key: 'van', patch: { bodyTypes: ['VAN'] }, count: { group: 'bodyTypes', values: ['VAN'] }, icon: body('VAN') },
      { key: 'microbus', patch: { bodyTypes: ['MICROBUS'] }, count: { group: 'bodyTypes', values: ['MICROBUS'] }, icon: body('MICROBUS') },
    ],
    chips: [
      { key: 'cargo3t', patch: { minCargoCapacityKg: 3000 } },
      { key: 'closedBox', patch: { cargoBodyTypes: ['CLOSED_BOX'] } },
      { key: 'microbus15', patch: { bodyTypes: ['MICROBUS'], minSeats: 15 } },
      { key: 'diesel', patch: { fuels: ['DIESEL'] } },
    ],
    extra: { kind: 'min', param: 'minCargoCapacityKg', options: [1000, 3000, 5000, 8000] },
    maxPrices: { CRC: [8_000_000, 15_000_000, 25_000_000, 40_000_000, 60_000_000], USD: [15_000, 30_000, 50_000, 80_000, 120_000] },
    crossSell: [
      { key: 'tires', to: '/accesorios/llantas' },
      { key: 'financing', to: '/financiamiento' },
    ],
    photo: PHOTOS['comerciales'],
  },
  electricos: {
    slug: 'electricos',
    base: { fuels: ELECTRIFIED_FUELS },
    subtypes: [
      { key: 'electric', patch: { fuels: ['ELECTRIC'] }, count: { group: 'fuels', values: ['ELECTRIC'] }, icon: { kind: 'fuel', value: 'ELECTRIC' } },
      {
        key: 'plugIn',
        patch: { fuels: ['PLUG_IN_HYBRID'] },
        count: { group: 'fuels', values: ['PLUG_IN_HYBRID'] },
        icon: { kind: 'fuel', value: 'PLUG_IN_HYBRID' },
      },
      { key: 'hybrid', patch: { fuels: ['HYBRID'] }, count: { group: 'fuels', values: ['HYBRID'] }, icon: { kind: 'fuel', value: 'HYBRID' } },
    ],
    chips: [
      { key: 'electric', patch: { fuels: ['ELECTRIC'] } },
      { key: 'plugIn', patch: { fuels: ['PLUG_IN_HYBRID'] } },
      { key: 'suv', patch: { bodyTypes: ['SUV'] } },
      { key: 'certified', patch: { certification: 'AI_INSPECTED' } },
    ],
    extra: { kind: 'make' },
    maxPrices: { CRC: [10_000_000, 15_000_000, 20_000_000, 30_000_000, 45_000_000], USD: [20_000, 30_000, 40_000, 60_000, 90_000] },
    crossSell: [
      { key: 'tint', to: '/servicios/polarizado-y-ppf' },
      { key: 'verify', to: '/verificar' },
    ],
    photo: PHOTOS['electricos'],
  },
  cuadraciclos: {
    slug: 'cuadraciclos',
    base: { category: 'ATV' },
    subtypes: [
      { key: 'quad', patch: { bodyTypes: ['QUAD'] }, count: { group: 'bodyTypes', values: ['QUAD'] }, icon: body('QUAD') },
      { key: 'utv', patch: { bodyTypes: ['UTV'] }, count: { group: 'bodyTypes', values: ['UTV'] }, icon: body('UTV') },
    ],
    chips: [
      { key: 'quad', patch: { bodyTypes: ['QUAD'] } },
      { key: 'utv', patch: { bodyTypes: ['UTV'] } },
      { key: 'taxPaid', patch: { taxPaid: true } },
    ],
    extra: { kind: 'make' },
    maxPrices: { CRC: [3_000_000, 5_000_000, 8_000_000, 12_000_000, 20_000_000], USD: [6_000, 10_000, 16_000, 24_000, 40_000] },
    crossSell: [
      { key: 'offRoad', to: '/accesorios/off-road' },
      { key: 'financing', to: '/financiamiento' },
    ],
    photo: PHOTOS['cuadraciclos'],
  },
  'casas-rodantes': {
    slug: 'casas-rodantes',
    base: { category: 'RV' },
    subtypes: [
      { key: 'motorhome', patch: { bodyTypes: ['MOTORHOME'] }, count: { group: 'bodyTypes', values: ['MOTORHOME'] }, icon: body('MOTORHOME') },
      { key: 'camperVan', patch: { bodyTypes: ['CAMPER_VAN'] }, count: { group: 'bodyTypes', values: ['CAMPER_VAN'] }, icon: body('CAMPER_VAN') },
      { key: 'caravan', patch: { bodyTypes: ['CARAVAN'] }, count: { group: 'bodyTypes', values: ['CARAVAN'] }, icon: body('CARAVAN') },
    ],
    chips: [
      { key: 'camperVan', patch: { bodyTypes: ['CAMPER_VAN'] } },
      { key: 'caravan', patch: { bodyTypes: ['CARAVAN'] } },
      { key: 'seats4', patch: { minSeats: 4 } },
    ],
    extra: { kind: 'min', param: 'minSeats', options: [2, 4, 6] },
    maxPrices: { CRC: [15_000_000, 25_000_000, 40_000_000, 60_000_000], USD: [30_000, 50_000, 80_000, 120_000] },
    crossSell: [
      { key: 'verify', to: '/verificar' },
      { key: 'financing', to: '/financiamiento' },
    ],
    photo: PHOTOS['casas-rodantes'],
  },
  'suv-4x4': {
    slug: 'suv-4x4',
    base: { bodyTypes: ['SUV'] },
    subtypes: [
      {
        key: 'fourWdLow',
        patch: { drivetrains: ['FOUR_WD'] },
        count: { group: 'drivetrains', values: ['FOUR_WD'] },
        icon: { kind: 'drivetrain', value: 'FOUR_WD' },
      },
      {
        key: 'fourWd',
        patch: { drivetrains: ['FOUR_WD_NO_LOW'] },
        count: { group: 'drivetrains', values: ['FOUR_WD_NO_LOW'] },
        icon: { kind: 'drivetrain', value: 'FOUR_WD_NO_LOW' },
      },
      { key: 'awd', patch: { drivetrains: ['AWD'] }, count: { group: 'drivetrains', values: ['AWD'] }, icon: { kind: 'drivetrain', value: 'AWD' } },
      {
        key: 'twoWd',
        patch: { drivetrains: ['FWD', 'RWD'] },
        count: { group: 'drivetrains', values: ['FWD', 'RWD'] },
        icon: { kind: 'drivetrain', value: 'FWD' },
      },
    ],
    chips: [
      { key: 'fourByFour', patch: { drivetrains: ['FOUR_WD', 'FOUR_WD_NO_LOW'] } },
      { key: 'seats7', patch: { minSeats: 7 } },
      { key: 'diesel', patch: { fuels: ['DIESEL'] } },
      { key: 'certified', patch: { certification: 'AI_INSPECTED' } },
    ],
    extra: { kind: 'min', param: 'minSeats', options: [5, 7] },
    maxPrices: { CRC: [10_000_000, 15_000_000, 20_000_000, 30_000_000, 45_000_000], USD: [20_000, 30_000, 40_000, 60_000, 90_000] },
    crossSell: [
      { key: 'offRoad', to: '/accesorios/off-road' },
      { key: 'tires', to: '/accesorios/llantas' },
    ],
    photo: PHOTOS['suv-4x4'],
  },
};

/** Tarjeta de /gama-alta en «Explore otras categorías» (la vitrina ya existía: add-gama-alta-coleccion). */
export const HIGH_END_PHOTO: LandingPhoto | null = PHOTOS['gama-alta'];

export function isLandingSlug(value: string): value is LandingSlug {
  return (LANDING_SLUGS as readonly string[]).includes(value);
}

/** Enlace a la búsqueda con los filtros de la categoría más los del atajo (el atajo reemplaza la lista que toca). */
export function landingSearchHref(landing: Landing, patch: Partial<SearchState>, currency: Currency): string {
  return searchHref({ ...landing.base, ...patch }, currency);
}
