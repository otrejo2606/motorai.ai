# Tasks

Marcas: (A) agente, (B) puerta del dueño. Migración **V115**.

## 0. Puertas
- [ ] 0.1 (B) Confirmar con Credid si entrega traspasos, fecha de inscripción, anotación por colisión y anotaciones, con qué nombres, y si pueden mostrarse al comprador. Luego configurar `MOTORIA_CREDID_*_FIELD`.
- [ ] 0.2 (B) Decidir si se contrata un proveedor de historial de título de EE. UU. (`UsHistoryProvider`).
- [ ] 0.3 (B) Calibrar los promedios anuales del kilometraje saludable con datos reales de Costa Rica.
- [ ] 0.4 (B) Convenio o API de COSEVI / DEKRA, si llegara a existir.

## 1. Backend
- [x] 1.1 (A) V115: `vehicle.registry_extra` y `vehiclereport.vin_lookup`.
- [x] 1.2 (A) Puertos y adaptadores de lectura (vehicle, listing, inspection, ai).
- [x] 1.3 (A) Datos opcionales de Credid por configuración (`RegistryExtrasReader`), vacíos por defecto.
- [x] 1.4 (A) `VinValidator`, `NhtsaParser`, `NhtsaVinAdapter`, `DemoVinAdapter`, caché y `VinInsightService`.
- [x] 1.5 (A) `MileageAnalysis`, `HealthyMileage`, `HealthyMileageService`.
- [x] 1.6 (A) `VehicleReportService` y recursos REST con control de acceso, cuota y auditoría.
- [x] 1.7 (A) `MarketPointsService` y `GET /pricing/listings/{id}/market-points`.
- [x] 1.8 (A) Tres cifras en la página SEO de modelo.
- [x] 1.9 (A) Pruebas: parser con respuestas reales, VIN, composición, acceso (404), kilometraje, percentiles, anonimato, mínimos y conversión de moneda.

- [x] 1.10 (A) `ReviewMileageCheck`: declarado frente a la tarjeta de revisión técnica (confirmada; pendiente marcada sin confirmar), `verify` y `review` en el kilometraje saludable, `mileage-max-km-per-year` (SUPUESTO) y pruebas de los casos a–e, bordes y millas.
- [x] 1.11 (A) Avisos de la tarjeta sin «alteración del odómetro».
- [ ] 1.12 (B) Señal del sello de confianza por inconsistencia de kilometraje abierta (decisión de negocio; hoy alerta al analista).
- [ ] 1.13 (B) Explicación del vendedor guardada junto al anuncio.

## 2. Frontend
- [x] 2.1 (A) Cliente y tipos (`packages/api/src/vehicleReport.ts`), textos es/en.
- [x] 2.2 (A) Página «Informe Motoria» imprimible y sus tres rutas.
- [x] 2.3 (A) Gráfica del kilometraje saludable y chip en el anuncio.
- [x] 2.4 (A) Barra de posición del precio y dispersión con dos pestañas.
- [x] 2.5 (A) Enlaces desde el anuncio, el informe de una verificación y Mi garaje.
- [x] 2.6 (A) Pruebas vitest.
- [ ] 2.7 (A) Vista en backoffice (pendiente; el endpoint ya existe).

- [x] 2.8 (A) «Kilometraje por verificar» en el chip y el informe, bloque «Kilometraje declarado y revisión técnica», rombo y leyenda de la tarjeta en la gráfica, alerta en la revisión del anuncio del backoffice; sin kilometraje del vehículo se explica y no se dibuja la banda.

## 3. Demo
- [x] 3.1 (A) `deploy/demo/seed/informe-vehiculo.sql` y variables del demo.
- [x] 3.2 (A) Capturas en `capturas-concepto/informe-vehiculo/`.
- [x] 3.3 (A) Semilla: tarjeta ficticia coherente (DEMO311) y declarado menor que la tarjeta (DEMO313); capturas `13-*`.
