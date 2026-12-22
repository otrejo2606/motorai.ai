# Propuesta · add-tipo-cambio-bccr

## Por qué
Motoria convierte entre colones y dólares en varios lugares (financiamiento, comisiones, venta asistida, gama alta,
simulador de seguros) con un valor fijo configurado (₡505). El tipo de cambio se mueve todos los días y el comprador
que ve un carro en dólares quiere saber cuánto es en colones hoy y si le conviene esperar. El Banco Central de Costa
Rica (BCCR) publica a diario el tipo de cambio de referencia.

## Qué cambia
- **Tasa diaria** (`fx.daily_rate`, V109): una fila por fecha con compra (indicador 317) y venta (318), fuente
  `BCCR`, `MANUAL` o `DEMO`. La venta es la referencia para convertir (D2).
- **Cliente del BCCR** detrás del puerto `ExchangeRateSource`: servicio clásico `wsindicadoreseconomicos.asmx`,
  método GET `ObtenerIndicadoresEconomicosXML`, URL configurable. Correo y token solo por `MOTORIA_BCCR_EMAIL` y
  `MOTORIA_BCCR_TOKEN`. Parser XML seguro (sin DTD ni entidades). Timeouts cortos y reintentos acotados.
- **Job diario** (quarkus-scheduler, hora de Costa Rica) y relleno de huecos de los últimos 90 días al arrancar, en una
  sola consulta por rango; upsert idempotente por fecha.
- **Puerto `ExchangeRatePort`** (`common.port`): todas las conversiones usan la tasa vigente; el valor configurado
  queda como respaldo. Lo ya guardado (tasa de la venta asistida, comisiones, líneas de liquidación) no se recalcula.
- **Público**: `GET /exchange-rates/current` (tasa vigente, fecha, fuente, variaciones a 1, 7 y 30 días y serie de 30
  días; `Cache-Control: public, max-age=600`).
- **Ficha del anuncio**: equivalente en la otra moneda y, para precios en dólares, la fluctuación a 30 días solo por
  el tipo de cambio, con fecha y fuente.
- **Backoffice** «Tipo de cambio» (BACKOFFICE/ADMIN, auditado): tasa vigente, estado del servicio y de la última
  carga, «Cargar ahora», historial y registro manual.
- **Demo**: 90 días de tasas de EJEMPLO (fuente `DEMO`), presentadas como «Tipo de cambio de ejemplo (demo)».

## Fuera de alcance
- La búsqueda por rango de precio sigue comparando solo anuncios de la misma moneda (add-busqueda-dinamica D5): no se
  convierte en SQL con la tasa del día (cambiaría resultados y facetas cada día y su caché).
- Las tarjetas de búsqueda no muestran conversión hoy; no se agrega.
- Mini gráfico de 30 días en la ficha: la serie ya viene en el endpoint; el gráfico queda pendiente.
