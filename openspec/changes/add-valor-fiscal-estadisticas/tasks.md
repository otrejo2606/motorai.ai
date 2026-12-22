# Tareas · add-valor-fiscal-estadisticas

- [x] V110: `vehicle.vehicle_fiscal_value` y paso de los valores fiscales de los expedientes
- [x] Credid: campo configurable `fiscal-value-field` y `FiscalValueReader` (pruebas de formatos, ausente, no configurado)
- [x] Guardar CREDID al aplicar la consulta y NOTARY al guardar los términos del expediente
- [x] Puertos `MarketPriceSamplePort` (listing, assistedsale, notary, ai) y `CurrencyConversionPort` (financing)
- [x] `FiscalStatistics` (mediana, percentiles, atípicos, mínimo) y `FiscalStatsService` (pares, grupos, filtros, caché)
- [x] `GET /backoffice/fiscal-values/statistics` (BACKOFFICE y ADMIN, auditado) y pruebas de roles
- [x] `VehicleFiscalValuePort.expectedDeviation` y aviso `FiscalPriceCheck` en el expediente (notaría y Motoria)
- [x] Backoffice «Valor fiscal vs. mercado»: filtros, resumen, distribución, tabla ordenable, CSV; i18n es/en
- [x] Semilla demo `valor-fiscal.sql` (fuente DEMO), en el compose; probada dos veces en postgres:16-alpine
- [ ] Confirmar con una respuesta real de Credid el nombre, el tipo y la moneda del valor fiscal (D1)
