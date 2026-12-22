# Diseño · add-valor-fiscal-estadisticas

## D1. Valor fiscal de Credid
- El nombre del campo sale del contrato del gateway WSO2 de MNK: `ValorHacienda` dentro de `Dato`
  (design D1 de `add-consulta-credid-vehiculos`, que lo descartaba a propósito). Ese diseño no confirma su tipo ni su
  unidad (puerta 0.3), y en el repositorio no hay ninguna respuesta real de Credid.
- Por eso la ruta es configurable: `motoria.vehicle.registry.credid.fiscal-value-field`
  (`MOTORIA_CREDID_FISCAL_VALUE_FIELD`), ruta con puntos dentro de `Dato`; vacía = no se guarda. Por defecto
  `ValorHacienda`. **Pendiente: confirmarlo con una respuesta real de Credid** (nombre, tipo y que venga en colones).
- Lectura tolerante (`FiscalValueReader`): número JSON o texto; quita ₡, ¢, `CRC` y espacios; con punto y coma, el que
  aparece último es el decimal; con un solo tipo de separador, es de miles si se repite o si lo siguen exactamente tres
  dígitos. Cero, negativos, textos ilegibles o montos mayores que 10^11 se ignoran (null), nunca un error: el valor
  fiscal es un extra y no cambia el resultado de la consulta.
- Nunca se escribe en bitácoras ni en `toString`.

## D2. Almacenamiento
- `vehicle.vehicle_fiscal_value`: una fila por vehículo, fuente y día (`UNIQUE (vehicle_id, source, observed_on)`);
  la misma fuente el mismo día reemplaza el valor. Se guarda aunque el resto de la respuesta de Credid no se aplique
  (vehículo en revisión), porque describe el vehículo de la placa.
- Valor vigente para las estadísticas: el día más reciente; el mismo día, NOTARY antes que CREDID antes que DEMO.
- El notario escribe por `VehicleFiscalValuePort.recordNotaryFiscalValue` al guardar los términos.

## D3. Valor de mercado
Puertos de solo lectura (`MarketPriceSamplePort`), cada módulo en su esquema:
- `listing`: anuncios PUBLISHED o SOLD; por vehículo, el más reciente.
- `assistedsale` (precio final de ventas CLOSED, por anuncio) y `notary` (precio pactado de expedientes no cancelados,
  en colones): fuente CLOSING; por vehículo, el más reciente.
- `ai`: precios de referencia activos y vigentes; se cruzan por marca, modelo y año (mediana si hay varios).
- Marca, modelo, año y carrocería salen del anuncio más reciente del vehículo; si no tiene, de sus datos registrales.
  Marca y modelo se normalizan (mayúsculas, sin tildes, espacios simples).
- USD a colones con `CurrencyConversionPort` (implementado por `financing` con `ExchangeRate`, la tasa vigente).

## D4. Cifras
- Cociente `mercado / fiscal`; desviación `(mercado − fiscal) / fiscal`.
- Atípicos evidentes: cociente fuera de [0,1; 10]; se excluyen de todo y se informan.
- Mediana y percentiles con interpolación lineal (como `percentile_cont`); desviación estándar muestral (n − 1).
- Mínimo `motoria.vehicle.fiscal-stats.min-samples` (5, nunca menos de 2): un grupo con menos solo trae su cantidad, y
  la distribución solo se da con el mínimo. Privacidad: la respuesta nunca trae vehículos, placas ni valores fiscales.
- Los pares de un país y una fuente se calculan en memoria y se guardan `cache-ttl` (5 min); un valor del notario
  invalida la caché.

## D5. Desviación esperada y aviso al notario
- `expectedDeviation(país, marca, modelo, año)`: el grupo más estrecho con el mínimo (marca-modelo-año, marca-modelo,
  marca), primero con precios de cierre y si no con precios publicados.
- `FiscalPriceCheck`: con precio pactado y valor fiscal, `BELOW_FLOOR` si el cociente es menor que
  `motoria.notary.fiscal-warning.min-ratio` (0,5); `BELOW_EXPECTED` si es menor que 1 y que el P25 esperado; si no,
  `OK`. Solo lo ven la notaría y Motoria; si las estadísticas fallan, solo aplica el piso.

## D6. Pendientes y decisiones
- Confirmar con Credid el campo, el tipo y la moneda del valor fiscal (D1).
- La vista de las partes del expediente ya mostraba el valor fiscal en los términos y en la escritura (existía antes);
  no se cambió. Si el dueño quiere ocultarlo también a las partes, es otro cambio (la escritura lo necesita).
- La tasa de cambio la mantiene `ExchangeRate`; cuando pase a la tasa diaria del BCCR, las estadísticas la usan sin
  cambios.
