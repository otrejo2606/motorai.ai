# Propuesta · add-valor-fiscal-estadisticas

## Por qué
El dueño pidió guardar el valor fiscal que trae Credid y ver cuánto se aparta el valor de mercado del valor fiscal. Con
esas cifras Motoria entiende el mercado por marca, modelo, año y carrocería, y el notario recibe un aviso cuando el
precio pactado queda muy por debajo del valor fiscal de vehículos parecidos.

## Qué cambia
- **Valor fiscal por vehículo** (`vehicle.vehicle_fiscal_value`, V110): en colones, con fecha y fuente `CREDID`,
  `NOTARY` o `DEMO`. Credid: campo configurable `motoria.vehicle.registry.credid.fiscal-value-field` (por defecto
  `ValorHacienda`, ver D1), lectura tolerante. Notario: el valor que confirma en los términos del expediente. V110 pasa
  los valores que los notarios ya habían confirmado.
- **Dato interno** (decisión del dueño): nunca se muestra al público, ni al dueño en el portal, ni en la ficha, ni en
  APIs públicas. Solo lo usan las estadísticas agregadas del backoffice y el notario en su expediente, como ya existía.
- **Estadísticas** `GET /backoffice/fiscal-values/statistics` (BACKOFFICE y ADMIN, auditado): por marca, marca y
  modelo, marca-modelo-año, año, rango de 5 años o carrocería; muestras, mediana y promedio del cociente mercado/fiscal,
  desviación mediana, percentiles 25 y 75, desviación estándar; atípicos fuera de [0,1; 10] excluidos y contados; grupos
  con menos de 5 vehículos solo con su cantidad («pocas muestras»). Tres fuentes de valor de mercado: precio publicado,
  precio de cierre real (venta asistida o precio pactado notarial) y precio de referencia; USD a colones con la tasa
  vigente.
- **Backoffice** «Valor fiscal vs. mercado» (Consultas): filtros, resumen, distribución de la desviación, tabla
  ordenable y CSV.
- **Desviación esperada** reutilizable (`VehicleFiscalValuePort.expectedDeviation`) y **aviso al notario** en el
  expediente cuando el precio pactado queda bajo el valor fiscal y bajo el P25 de vehículos similares, o bajo
  `motoria.notary.fiscal-warning.min-ratio` (0,5) del valor fiscal. Es un aviso para revisar montos: no bloquea ni
  afirma reglas de Hacienda.
- **Demo**: `deploy/demo/seed/valor-fiscal.sql` con valores ficticios `DEMO`.
