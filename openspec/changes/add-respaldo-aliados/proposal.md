# Respaldo con aliados: seguro, garantía mecánica y financiamiento en la misma experiencia

## Why

Ramón definió la propuesta de valor (2026-12-20): **«Motoria. Compre su carro verificado, asegurado y con garantía.»** (El 2026-12-21 el Plan maestro cambió el titular de la portada a «Conozca el carro antes de comprarlo.»; la propuesta queda como línea secundaria: ver add-sello-trust-verified D9.) Pide que la plataforma permita verificar, asegurar y contratar una garantía sobre el mismo vehículo en una sola experiencia digital, y que esas integraciones se contemplen desde el diseño inicial, porque ahí estarían la ventaja competitiva y los ingresos recurrentes. Los documentos *Seguros y Garantías* y *Modelo Actualizado* (2026-12-19) fijan las reglas: la aseguradora y el proveedor de garantías emiten y responden; Motoria no emite pólizas, no cobra primas ni asume reparaciones; cada estado se muestra por separado y una cotización pendiente no activa cobertura; cada solicitud lleva código, consentimiento específico y atribución de 30 días; los ingresos sin convenio se presupuestan en cero.

La plataforma ya tiene la verificación (registro, IA, taller aliado, sello) y el financiamiento (`add-estudio-crediticio`: bancos, condiciones, simulador y solicitudes). Falta el seguro, la garantía, la atención de averías y un registro común de solicitudes a aliados que sirva para atribuir y conciliar la remuneración de cada producto.

## What Changes

- **Solicitudes a aliados** (`partner_request`): una por comprador, vehículo y producto (seguro, garantía, financiamiento), con código `MOT-XXXXX`, origen (anuncio de Motoria u otro portal), informe de verificación vigente asociado, consentimiento específico por producto y aliado, y estados propios de cada producto.
- **Seguro de auto** (Motoria Insurance): cotización por cobertura (responsabilidad civil, daños propios, robo) con prima, deducible y vigencia; aceptación del comprador; emisión confirmada por el canal autorizado con número de póliza, fecha de inicio y canal de reclamos.
- **Garantía mecánica** (Motoria Warranty): planes de 3, 6 y 12 meses (24 en una segunda etapa) para motor y transmisión, con precio total, piezas y mano de obra, topes, exclusiones, talleres y responsable; elegibilidad confirmada por el proveedor; una falla registrada (por ejemplo, una fuga) exige una decisión escrita antes de ofrecerla.
- **Atención de averías**: «Reportar una avería» con número de caso y seguimiento (diagnóstico, autorización previa, pago al taller, rechazo y su revisión).
- **Financiamiento** (Motoria Finance): reutiliza `add-estudio-crediticio`; la solicitud de precalificación queda registrada también como solicitud a aliado para atribuir el desembolso.
- **Convenios y remuneración por aliado y producto**: modalidades por contacto (básico, calificado, con Trust Verified), por cierre (porcentaje de la prima neta cobrada, del plan o del desembolso, con mínimo y máximo) y por renovación. Cada modalidad se activa solo con convenio firmado y, para seguros, con la validación de cumplimiento.
- **Conciliación mensual**: solicitudes aceptadas, pólizas cobradas, garantías activas, desembolsos y anulaciones por aliado; deduplicación y exclusión de clientes previos documentados.
- **Integración en dos etapas**: piloto con enlaces al aliado (WhatsApp o su portal) y carga manual de estados desde el backoffice; segunda etapa con adaptadores por API (puertos `InsurancePartnerPort`, `WarrantyProviderPort`, el de financiamiento existente) sin cambiar el modelo.
- **Experiencia del comprador**: en el informe y la ficha, «Cotizar seguro», «Ver garantía» y «Reportar una avería»; «Mis respaldos» con el estado de cada producto; mismos accesos desde «Verificar otro carro».
- **Backoffice**: aliados y convenios, bandeja de solicitudes por estado, carga de cotizaciones y emisiones del piloto, casos de avería y reporte de conciliación.

## Actualización (Plan maestro, 2026-12-21)

- **Garantía opcional.** La garantía ya no se incluye en la certificación (D11 reemplazado por D12: el margen cae de USD 38,20 a 2,20 a medida que más carros certificados se venden). Es un producto que el comprador elige, con planes de 3, 6 y 12 meses desde USD 99, 199 y 349 (configurables) y condiciones visibles antes de pedir.
- **Seguros por medio de un corredor.** «Solicitar contacto de GSI» (nombre configurable) con consentimiento, origen y registro en «Mis respaldos»; Motoria no registra ingresos por seguros; la póliza solo se muestra vigente con número, fechas verificadas y documento (D13). Migración `V77__garantia_opcional_corredor_seguros.sql`.
- **Cotización de seguro en línea (D14).** Reemplaza el contacto como camino principal: «Cotizar seguro en línea» con pasos (vehículo, conductor, coberturas, resultado) y opciones por aseguradora con prima anual y mensual. La cotización viaja a Broker Nexus (broker de OmniaBrain); GSI asesora y formaliza; la aseguradora emite. El contacto queda como «Prefiero que me contacten». Migración `V81__cotizacion_seguro_en_linea.sql`.

## Impact

- Specs: nueva capacidad `respaldo-aliados`.
- Código: módulo `coverage` (dominio, repositorios, servicios, REST, puertos y adaptador manual), avisos nuevos, migración nueva, portal (botones en informe y ficha, «Mis respaldos», avería), backoffice (aliados, convenios, bandeja, conciliación).
- Regulación: Ley 8653 (art. 19, intermediación de seguros) y normativa de SUGESE; Ley 7472 (garantía legal del vendedor); Ley 8968 (datos personales y consentimiento). Ver puertas 0.x en `tasks.md`.
- Sin cambios en los ingresos comprometidos del piloto: cero hasta tener convenio y validación.
