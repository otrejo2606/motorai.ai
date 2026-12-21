## ADDED Requirements

### Requirement: Solicitud a aliado con código y consentimiento
El sistema DEBE (SHALL) registrar cada pedido de seguro, garantía o financiamiento como una solicitud con código único `MOT-XXXXX`, comprador, copia del vehículo, origen (anuncio de Motoria u otro portal), aliado, convenio y consentimiento específico por producto y aliado, y NO DEBE (MUST NOT) enviar datos al aliado sin ese consentimiento.

#### Scenario: Comprador pide seguro sin consentimiento
- **WHEN** un comprador pide cotizar un seguro sin aceptar el consentimiento de envío a la aseguradora
- **THEN** la solicitud no se crea y se le muestra el texto del consentimiento

#### Scenario: Solicitud duplicada
- **WHEN** el comprador ya tiene una solicitud de seguro abierta para el mismo vehículo
- **THEN** el sistema no crea otra y le muestra el código de la existente

### Requirement: Estados separados y sin cobertura implícita
El sistema DEBE (SHALL) mostrar el estado de cada producto por separado y NO DEBE (MUST NOT) presentar un vehículo como asegurado o con garantía mientras la póliza no esté emitida o la garantía no esté activa con número, fecha de inicio y canal de reclamos.

#### Scenario: Cotización pendiente
- **WHEN** la aseguradora envió una cotización y el comprador aún no la acepta
- **THEN** la ficha muestra «Cotización recibida» en ámbar y no muestra «Asegurado»

### Requirement: Garantía con elegibilidad del proveedor
El sistema DEBE (SHALL) ofrecer una garantía solo después de que el proveedor confirme la elegibilidad del vehículo, y DEBE exigir una decisión escrita del proveedor cuando el informe registre una falla mecánica.

#### Scenario: Fuga registrada
- **WHEN** el informe mecánico registra una fuga y el proveedor no ha dado una decisión escrita
- **THEN** la garantía queda en revisión de elegibilidad y no se ofrece

### Requirement: Atención de averías con número de caso
El sistema DEBE (SHALL) permitir reportar una avería solo sobre una garantía activa, asignarle un número de caso y mostrar su seguimiento hasta el pago al taller o el rechazo con motivo escrito.

#### Scenario: Avería rechazada
- **WHEN** el proveedor rechaza una avería
- **THEN** el comprador ve el motivo escrito y puede pedir una revisión una vez

#### Scenario: Falla preexistente en el informe
- **WHEN** el comprador reporta una avería de un componente que el informe de la venta ya registraba con falla
- **THEN** el caso se marca como preexistente y solo sigue si el proveedor lo autoriza por escrito

#### Scenario: Plazo vencido
- **WHEN** un caso supera el plazo objetivo de su estado
- **THEN** se escala al responsable y el comprador ve que su caso está demorado

### Requirement: Operación de averías en OmniaBrain
El sistema DEBE (SHALL) abrir un ticket en OmniaBrain por cada caso de avería, con la referencia `MOT-A-XXXXX` y datos mínimos, y aceptar solo cambios de estado firmados que respeten la máquina de estados del caso.

#### Scenario: Cambio de estado desde OmniaBrain
- **WHEN** llega un webhook firmado que pasa el caso de `DIAGNOSIS` a `QUOTED`
- **THEN** Motoria actualiza la línea de tiempo del comprador y registra el evento una sola vez aunque el webhook se repita

#### Scenario: Firma inválida o salto de estado
- **WHEN** llega un webhook sin firma válida o que pasa de `REPORTED` a `PAID`
- **THEN** Motoria lo rechaza sin cambiar el caso y lo registra en la bitácora

#### Scenario: OmniaBrain no disponible
- **WHEN** el envío del ticket falla
- **THEN** Motoria reintenta con espera creciente y, si sigue fallando, alerta en el backoffice sin perder el caso

### Requirement: Remuneración solo con convenio
El sistema DEBE (SHALL) calcular la remuneración esperada solo con reglas de un convenio vigente, y NO DEBE (MUST NOT) activar reglas de remuneración por seguros sin la aprobación de cumplimiento registrada.

#### Scenario: Pago por contacto y por cierre
- **WHEN** un convenio paga USD 20 por contacto calificado y 1 % del desembolso, y el crédito se desembolsa
- **THEN** la liquidación del cierre descuenta los USD 20 ya reconocidos

### Requirement: Atribución y conciliación mensual
El sistema DEBE (SHALL) atribuir un cierre a Motoria solo dentro de la ventana del convenio (30 días por defecto), sin duplicados ni clientes previos documentados, y generar cada mes la conciliación por aliado para que el aliado confirme o dispute cada línea.

#### Scenario: Cierre fuera de la ventana
- **WHEN** la póliza se emite 40 días después de la solicitud con una ventana de 30 días
- **THEN** la conciliación la muestra como no atribuible

### Requirement: Garantía mecánica opcional elegida por el comprador
El sistema DEBE (SHALL) ofrecer la garantía mecánica como un producto opcional que el comprador elige y que se cotiza aparte del sello, con planes de 3, 6 y 12 meses y precios de partida configurables (USD 99, 199 y 349 por defecto; el plan de 24 meses queda reservado y apagado). Antes de la solicitud DEBE mostrar qué cubre (motor y transmisión primero), exclusiones, deducible, tope, período de espera, talleres y tiempos, y aclarar que no reemplaza la garantía legal del vendedor y que el sello por sí solo no cubre averías. NO DEBE (MUST NOT) incluir la garantía en el pago de la certificación: esa opción (D11) queda reemplazada y apagada por configuración, sin borrar datos.

#### Scenario: El vendedor paga la certificación
- **WHEN** un vendedor paga la certificación con la configuración por defecto
- **THEN** no se le ofrece la «certificación con garantía incluida» y el anuncio no muestra «Se vende con garantía»

#### Scenario: Comprador elige un plan
- **WHEN** el comprador pide la garantía del plan de 6 meses después de ver sus condiciones
- **THEN** la solicitud guarda el plan y su precio de partida (USD 199) y el comprador la ve en «Mis respaldos»

#### Scenario: Plan no ofrecido
- **WHEN** el comprador pide el plan de 24 meses mientras está reservado
- **THEN** la solicitud se rechaza con `COVERAGE_PLAN_NOT_AVAILABLE` y la lista de planes ofrecidos

#### Scenario: Sin convenio con el proveedor
- **WHEN** no hay convenio vigente con un proveedor de garantías
- **THEN** la solicitud queda «En cotización con el aliado» y no se muestra activa sin número, fecha de inicio y canal de reclamos

#### Scenario: Distintivo del anuncio
- **WHEN** un anuncio no tiene una garantía vigente con contrato
- **THEN** el anuncio no muestra el distintivo «Garantía activa»

### Requirement: Alcance de la garantía en casas rodantes
El sistema DEBE (SHALL) pedir, en la solicitud de garantía de una casa rodante, si cubre solo chasis y motor o también la zona habitable.

#### Scenario: Casa rodante sin alcance
- **WHEN** el comprador pide la garantía de una casa rodante sin indicar el alcance
- **THEN** la solicitud se rechaza con `COVERAGE_RV_SCOPE_REQUIRED`

### Requirement: Contacto con el corredor de seguros
El sistema DEBE (SHALL) ofrecer «Solicitar contacto de {corredor}» en la ficha del anuncio y en los informes compartibles de verificación y certificación, con el nombre y la licencia del corredor tomados de la configuración, y aclarar que la cobertura la respalda la aseguradora que el corredor elija y que el comprador puede seguir sin seguro. DEBE pedir autorización explícita para compartir solo nombre, teléfono y vehículo, y registrar la solicitud con código, fecha, consentimiento, origen (anuncio, informe o Mi Garaje) y estado. NO DEBE (MUST NOT) sembrar el nombre de un corredor real en los datos del demo.

#### Scenario: Comprador pide contacto desde el informe compartido
- **WHEN** el comprador acepta compartir sus datos desde un informe compartido vigente
- **THEN** se crea una solicitud de seguro con origen `SHARED_REPORT`, se registra el envío al corredor y el comprador la ve en «Mis respaldos» con el asesor y su licencia

#### Scenario: Sin teléfono
- **WHEN** el comprador no tiene teléfono en su perfil
- **THEN** la solicitud no se crea y se le pide completarlo (`COVERAGE_CONTACT_PHONE_REQUIRED`)

#### Scenario: Entrada desde Mi Garaje
- **WHEN** el futuro «Mi Garaje» pide el contacto con un vehículo propio
- **THEN** el mismo servicio crea la solicitud con origen `MI_GARAJE`

### Requirement: Motoria sin ingresos por seguros y con medición separada
El sistema NO DEBE (MUST NOT) registrar ingresos por seguros mientras la remuneración de seguros esté apagada (por defecto), y DEBE (SHALL) medir por separado solicitudes, cotizaciones, pólizas y renovaciones.

#### Scenario: Póliza emitida por medio del corredor
- **WHEN** se emite una póliza atribuida con un convenio que tiene reglas de pago
- **THEN** se registra el evento de atribución con remuneración esperada 0

#### Scenario: Conteos en el backoffice
- **WHEN** el operador abre la bandeja o la conciliación
- **THEN** ve los conteos por estado y el embudo de seguros: solicitudes, cotizaciones, pólizas vigentes y renovaciones

### Requirement: Póliza vigente solo con evidencia
El sistema DEBE (SHALL) mostrar una póliza como vigente solo con número, fechas verificadas y documento.

#### Scenario: Emisión sin documento
- **WHEN** el operador registra una póliza sin enlace al documento o sin confirmar las fechas
- **THEN** la emisión se rechaza con `COVERAGE_POLICY_EVIDENCE_REQUIRED`

### Requirement: Cotización de seguro en línea
El sistema DEBE (SHALL) ofrecer «Cotizar seguro en línea» como camino principal en la ficha, los informes y Mi Garaje, con datos del vehículo, del titular y de las coberturas, y mostrar opciones por aseguradora con prima anual y mensual, coberturas, deducibles, vigencia y condiciones. DEBE pedir consentimiento explícito con versión para compartir los datos con el cotizador (Broker Nexus) y el corredor, y aclarar que una cotización no es una póliza. El contacto con el corredor DEBE quedar como alternativa. NO DEBE (MUST NOT) mostrar una póliza vigente solo por haber elegido una opción.

#### Scenario: Cotización con el simulador del demo
- **WHEN** el comprador completa los pasos y acepta el consentimiento vigente con el adaptador `simulator`
- **THEN** la cotización pasa a `QUOTED` con opciones de aseguradoras ficticias y primas deterministas, y ningún dato sale de Motoria

#### Scenario: Cotización por Broker Nexus
- **WHEN** el adaptador es `brokernexus`
- **THEN** la cotización queda en `QUOTING`, se encola `insurance.quote.requested` en la bandeja de salida y pasa a `QUOTED` al recibir `insurance.quote.ready` firmado

#### Scenario: Sin consentimiento vigente
- **WHEN** la solicitud no trae la versión vigente del consentimiento
- **THEN** se rechaza con `COVERAGE_CONSENT_REQUIRED`

#### Scenario: Elegir una opción
- **WHEN** el comprador elige una opción de una cotización vigente
- **THEN** la cotización pasa a `CHOSEN`, se abre la solicitud de seguro al corredor para que formalice y se encola `insurance.quote.chosen`

#### Scenario: Cotización vencida
- **WHEN** pasa la vigencia de las opciones o el plazo sin respuesta del cotizador
- **THEN** la cotización pasa a `EXPIRED`, no se puede elegir (`COVERAGE_QUOTE_EXPIRED`) y se reducen los datos personales guardados
