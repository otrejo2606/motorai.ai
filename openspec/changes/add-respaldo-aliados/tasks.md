# Tasks · add-respaldo-aliados

Base: `feat/catalogo-vehiculos`. Migraciones `V74__respaldo_aliados.sql`, `V77__garantia_opcional_corredor_seguros.sql` y `V81__cotizacion_seguro_en_linea.sql`.

## 0. Puertas del dueño
- [ ] 0.1 (B) Aseguradora o canal autorizado: dos propuestas para el mismo vehículo usado (responsabilidad civil, daños propios y robo), deducibles, criterios de aceptación y si acepta el informe de Motoria como insumo de suscripción.
- [ ] 0.2 (B) Cumplimiento: actividades permitidas a Motoria según la Ley 8653 (art. 19), quién puede recibir cada pago, conflicto de interés y texto de los consentimientos.
- [ ] 0.3 (B) Proveedor de garantías: planes de 3, 6 y 12 meses, kilometraje, antigüedad, topes, exclusiones, talleres; naturaleza jurídica de la garantía frente a SUGESE y la garantía legal del vendedor (Ley 7472).
- [ ] 0.4 (B) Bancos: si reportan el desembolso y si aceptan una póliza externa.
- [ ] 0.5 (B) Convenios firmados con montos, ventana de atribución, plazos de rechazo y devoluciones.
- [ ] 0.6 (B) Documentación de integración de OmniaBrain (webhooks entrantes y salientes, firma, tipificación y estados del ticket).
- [ ] ~~0.7 (B) Aseguradora: prima de la garantía básica incluida, momento de pago y póliza colectiva.~~ Ya no aplica: D11 reemplazado por D12.
- [ ] 0.8 (B) Corredor de seguros (GSI): licencia vigente ante SUGESE confirmada por el dueño (2026-12-21; guardar la constancia de SUGESE con fecha en el expediente del convenio). Falta: convenio firmado, alcance del canal digital y el texto del consentimiento para compartir nombre, teléfono y vehículo.
- [ ] 0.11 (B) Canal de cotización: las solicitudes de seguro viajan a Broker Nexus, el broker de OmniaBrain, por la bandeja de salida firmada. GSI sigue siendo el asesor que ve el cliente. Mapear eventos y estados (cotizada, póliza emitida, renovación) cuando llegue la documentación de Broker Nexus.
- [ ] 0.12 (B) Broker Nexus: documentación del cotizador (campos de entrada, aseguradoras, coberturas, formato de opciones, vigencia, errores y estados de póliza) y texto del consentimiento revisado por GSI y cumplimiento.
- [ ] 0.9 (B) Conflicto de interés: revisión de un tercero de que el informe y el sello no cambian según se pida o no contacto con el corredor; Motoria sin remuneración por seguros mientras no haya decisión de cumplimiento.
- [ ] 0.10 (B) Proveedor de garantías: confirmar precios de los planes 3/6/12 meses, deducible, tope, talleres y si ofrece el de 24 meses y la zona habitable de casas rodantes.

## 1. Backend
- [x] 1.1 Migración: esquema `coverage` (aliados, convenios, reglas, solicitudes, cotizaciones, emisiones, averías, conciliación).
- [x] 1.2 Solicitudes con código, consentimiento, deduplicación y ventana de atribución.
- [x] 1.3 Máquinas de estado de seguro y garantía; enlace con la solicitud de crédito existente.
- [x] 1.4 Puertos `InsurancePartnerPort` y `WarrantyProviderPort` con adaptador manual del piloto.
- [x] 1.5 Averías con número de caso y revisión de rechazos.
- [x] 1.6 Reglas de remuneración, liquidación con descuento de anticipos y conciliación mensual.
- [x] 1.7 Bitácora de envíos al aliado (Ley 8968).
- [ ] 1.8 `OperationsDeskPort` con adaptador OmniaBrain (webhooks firmados, idempotencia, reintentos) y adaptador manual hasta tener la documentación. (Hecho: el puerto, `ManualOperationsDesk`, `OmniaBrainOperationsDesk` y `OperationsDeskRouter` detrás de `motoria.omniabrain.enabled`, en `add-integracion-omniabrain`; falta mapear eventos y estados reales, que espera la puerta 0.6.)
- [x] 1.9 ~~Garantía incluida en la certificación~~ — reemplazada por D12: apagada por `motoria.coverage.included.enabled=false`, sin borrar datos.
- [x] 1.10 Garantía opcional (D12): planes configurables 3/6/12 (24 reservado), catálogo de condiciones en la configuración pública, plan y precio de partida en la solicitud, alcance de casa rodante, distintivo solo con garantía vigente.
- [x] 1.12 Cotización en línea (D14): `InsuranceQuotePort` con adaptadores `simulator`, `brokernexus` (esqueleto) y `manual`; estados, consentimiento con versión, vencimiento, «Elegir esta opción» con solicitud al corredor y eventos `insurance.quote.*` por la bandeja de salida.
- [ ] 1.13 Mapear `BrokerNexusInsuranceQuoteAdapter`, `OmniaBrainService.requestInsuranceQuote` y el procesamiento de `insurance.quote.ready` (`InboundEventProcessor`, `OmniaBrainInsuranceQuoteAdapter`) con la documentación de Broker Nexus (puerta 0.12); prueba de contrato y luego `MOTORIA_COVERAGE_INSURANCE_QUOTE_ADAPTER=brokernexus`.
- [ ] 1.14 Estados de póliza emitida y renovación desde Broker Nexus (hoy la emisión se registra en el backoffice con la evidencia de D13).
- [x] 1.11 Corredor de seguros (D13): tipo `INSURANCE_BROKER` con licencia, `POST /me/coverage/insurance-contact` con consentimiento y origen, remuneración de seguros en 0 por defecto, conteos y embudo en `GET /backoffice/coverage/requests/counts`, póliza vigente solo con número, fechas verificadas y documento.

## 2. Frontend
- [x] 2.1 Informe y ficha: «Cotizar seguro» y «Ver garantía» con consentimiento.
- [x] 2.2 «Mis respaldos» y «Reportar una avería».
- [x] 2.3 Accesos desde «Verificar otro carro».
- [x] 2.4 Backoffice de Motoria: aliados, convenios, bandeja de solicitudes, carga manual del piloto y conciliación. Las averías se operan en OmniaBrain; Motoria muestra el caso, su línea de tiempo y las alertas de integración. (Piloto: la bandeja de averías con plazos vencidos se opera en el backoffice de Motoria hasta conectar OmniaBrain.)
- [x] 2.5 Pago de la certificación sin la opción de garantía incluida; condiciones de la garantía y elección de plan antes de pedir; «Solicitar contacto de {corredor}» en ficha, informe compartido e informe de certificación; «Mis respaldos» con asesor, licencia, origen y plan.
- [x] 2.7 «Cotizar seguro en línea» en ficha, informes y Mi Garaje (pasos vehículo → conductor → coberturas → resultado, consulta periódica y «le avisamos»); «Prefiero que me contacten» como alternativa; cotizaciones en «Mis respaldos» y en cada carro de Mi Garaje.
- [x] 2.8 Backoffice: bandeja y detalle de cotizaciones, carga manual de opciones, marcar fallida y embudo en la conciliación.
- [x] 2.6 Backoffice: licencia del corredor, conteos por estado, embudo de seguros en bandeja y conciliación, documento y fechas verificadas al emitir una póliza.

## 3. Pruebas y demo
- [x] 3.1 Pruebas de estados, atribución, liquidación y consentimiento.
- [x] 3.2 Demo con una aseguradora y un proveedor de garantías ficticios, rotulados como tales.
- [x] 3.3 Pruebas de garantía opcional, corredor, evidencia de póliza y remuneración cero; demo con «Corredora Demo (ficticia)».
- [x] 3.4 Pruebas del simulador determinista, estados, consentimiento, vencimiento y eventos de la bandeja de salida; demo con `MOTORIA_COVERAGE_INSURANCE_QUOTE_ADAPTER=simulator`.
