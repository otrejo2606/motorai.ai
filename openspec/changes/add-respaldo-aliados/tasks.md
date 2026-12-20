# Tasks · add-respaldo-aliados

Base: `feat/catalogo-vehiculos`. Migración `V74__respaldo_aliados.sql`.

## 0. Puertas del dueño
- [ ] 0.1 (B) Aseguradora o canal autorizado: dos propuestas para el mismo vehículo usado (responsabilidad civil, daños propios y robo), deducibles, criterios de aceptación y si acepta el informe de Motoria como insumo de suscripción.
- [ ] 0.2 (B) Cumplimiento: actividades permitidas a Motoria según la Ley 8653 (art. 19), quién puede recibir cada pago, conflicto de interés y texto de los consentimientos.
- [ ] 0.3 (B) Proveedor de garantías: planes de 3, 6 y 12 meses, kilometraje, antigüedad, topes, exclusiones, talleres; naturaleza jurídica de la garantía frente a SUGESE y la garantía legal del vendedor (Ley 7472).
- [ ] 0.4 (B) Bancos: si reportan el desembolso y si aceptan una póliza externa.
- [ ] 0.5 (B) Convenios firmados con montos, ventana de atribución, plazos de rechazo y devoluciones.
- [ ] 0.6 (B) Documentación de integración de OmniaBrain (webhooks entrantes y salientes, firma, tipificación y estados del ticket).
- [ ] 0.7 (B) Aseguradora: prima de la garantía básica incluida, momento de pago (venta o certificación) y si Motoria puede ser tomador de una póliza colectiva.

## 1. Backend
- [x] 1.1 Migración: esquema `coverage` (aliados, convenios, reglas, solicitudes, cotizaciones, emisiones, averías, conciliación).
- [x] 1.2 Solicitudes con código, consentimiento, deduplicación y ventana de atribución.
- [x] 1.3 Máquinas de estado de seguro y garantía; enlace con la solicitud de crédito existente.
- [x] 1.4 Puertos `InsurancePartnerPort` y `WarrantyProviderPort` con adaptador manual del piloto.
- [x] 1.5 Averías con número de caso y revisión de rechazos.
- [x] 1.6 Reglas de remuneración, liquidación con descuento de anticipos y conciliación mensual.
- [x] 1.7 Bitácora de envíos al aliado (Ley 8968).
- [ ] 1.8 `OperationsDeskPort` con adaptador OmniaBrain (webhooks firmados, idempotencia, reintentos) y adaptador manual hasta tener la documentación. (Hecho: el puerto, `ManualOperationsDesk`, `OmniaBrainOperationsDesk` y `OperationsDeskRouter` detrás de `motoria.omniabrain.enabled`, en `add-integracion-omniabrain`; falta mapear eventos y estados reales, que espera la puerta 0.6.)
- [x] 1.9 Garantía incluida en la certificación: póliza colectiva, activación con la venta, prima por pagar y oferta de ampliación.

## 2. Frontend
- [x] 2.1 Informe y ficha: «Cotizar seguro» y «Ver garantía» con consentimiento.
- [x] 2.2 «Mis respaldos» y «Reportar una avería».
- [x] 2.3 Accesos desde «Verificar otro carro».
- [x] 2.4 Backoffice de Motoria: aliados, convenios, bandeja de solicitudes, carga manual del piloto y conciliación. Las averías se operan en OmniaBrain; Motoria muestra el caso, su línea de tiempo y las alertas de integración. (Piloto: la bandeja de averías con plazos vencidos se opera en el backoffice de Motoria hasta conectar OmniaBrain.)

## 3. Pruebas y demo
- [x] 3.1 Pruebas de estados, atribución, liquidación y consentimiento.
- [x] 3.2 Demo con una aseguradora y un proveedor de garantías ficticios, rotulados como tales.
