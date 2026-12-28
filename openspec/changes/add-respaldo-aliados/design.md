# Diseño · add-respaldo-aliados

## Contexto

Fuente: documentos de Ramón *Seguros y Garantías* y *Modelo Actualizado* (2026-12-19) y su mensaje del 2026-12-20. La verificación (`add-inspeccion-ia-certificacion`, `add-consulta-credid-vehiculos`) y el financiamiento (`add-estudio-crediticio`) ya existen. Este cambio agrega el seguro, la garantía y las averías, y un registro común de solicitudes a aliados.

## D1. Motoria orquesta; el aliado emite y responde

Motoria no emite pólizas, no cobra primas, no vende garantías por cuenta propia ni asume reparaciones. Cada producto tiene un aliado responsable (aseguradora o canal autorizado por SUGESE, proveedor de garantías, banco). Motoria guarda la solicitud, el consentimiento, los estados y los documentos que el aliado entrega. Los textos de la interfaz lo dicen en cada pantalla.

## D2. Un registro común: `coverage.partner_request`

| Campo | Contenido |
|---|---|
| `code` | `MOT-` + 5 caracteres sin ambigüedad (sin 0/O, 1/I). Se comparte con el aliado y por WhatsApp |
| `product` | `INSURANCE`, `WARRANTY`, `FINANCING` |
| `buyer_id` | Usuario de Keycloak; nunca se comparte con el aliado sin consentimiento |
| `vehicle_snapshot` | Placa, VIN parcial, marca, modelo, año, kilometraje y fecha; copia congelada |
| `listing_id` / `external_url` | Anuncio de Motoria o enlace de otro portal |
| `verification_report_id` | Informe vigente; el seguro «con Trust Verified» lo exige |
| `partner_id`, `agreement_id` | Aliado y convenio vigente al crear la solicitud |
| `consent_id` | Consentimiento específico por producto y aliado (texto versionado) |
| `status` | Máquina de estados del producto (D3) |
| `attribution_until` | Creación + 30 días (configurable por convenio) |

Una solicitud por comprador, vehículo y producto abierta a la vez (índice único parcial). Las duplicadas se rechazan con el código de la existente.

## D3. Estados separados por producto

- Seguro: `REQUESTED → SENT → QUOTED → ACCEPTED → ISSUED`, con salidas `DECLINED_BY_PARTNER`, `DECLINED_BY_BUYER`, `EXPIRED`, `CANCELLED`. Solo `ISSUED` con número de póliza, fecha de inicio y canal de reclamos se muestra como «Asegurado».
- Garantía: `REQUESTED → ELIGIBILITY_CHECK → OFFERED → ACCEPTED → ACTIVE`, con las mismas salidas. Una falla registrada en el informe exige `partner_decision_note` antes de `OFFERED`.
- Financiamiento: espejo de la solicitud de `add-estudio-crediticio`, más `DISBURSED` con el monto reportado por el banco.
- Una cotización pendiente nunca activa cobertura. La ficha y «Mis respaldos» muestran cada producto con su propio estado, color y texto (ámbar en curso, jade solo activo).

## D4. Averías: quién responde y cómo se garantiza el reclamo

**Quién paga.** Paga el respaldo del plan: la aseguradora o el proveedor de garantías, con su capital o su reaseguro. Motoria no paga reparaciones con su caja. Si Motoria asumiera el riesgo con fondos propios, la garantía se parecería a un seguro: haría falta la opinión de SUGESE (puerta 0.3) y una reserva técnica. Esta opción queda fuera del piloto.

**Qué garantiza Motoria.** Motoria garantiza el servicio, no el pago:
- recibir todo reporte;
- validar la cobertura en el momento;
- llevar el caso al taller y al proveedor;
- medir los plazos y escalar si no se cumplen;
- mostrar el estado al comprador hasta el cierre.

Los plazos (SLA) quedan escritos en el convenio con el proveedor y con cada taller aliado.

**Evidencia base.** El informe de inspección de la venta fija el estado del vehículo al entregarse. Lo que ya estaba registrado (por ejemplo, una fuga) es preexistente: no se cubre, salvo decisión escrita del proveedor. A esto se suma un periodo de carencia (por ejemplo, 30 días o 1.000 km, según el plan). Así el proveedor puede asumir el riesgo y bajar el precio del plan.

**Estados del caso.** El caso en Motoria (`coverage.claim_case`) tiene número `MOT-A-XXXXX`, la garantía activa, la descripción, las fotos y el kilometraje. Sus estados:

| Estado | Qué ocurre | Plazo objetivo |
|---|---|---|
| `REPORTED` | Validación automática de cobertura: plan activo, carencia cumplida, componente cubierto, km dentro del límite | Acuse inmediato |
| `IN_REVIEW` | Revisión humana | 4 h hábiles |
| `DIAGNOSIS` | Taller asignado | 48 h |
| `QUOTED` | Presupuesto del taller | — |
| `AUTHORIZED`, `PARTIALLY_AUTHORIZED` o `REJECTED` | Decisión del proveedor | 24 h desde el presupuesto |
| `IN_REPAIR` | Reparación en curso | — |
| `REPAIRED` | Comprador confirma la entrega | — |
| `PAID` | El proveedor paga al taller; el comprador paga solo el deducible | — |
| `CLOSED` | Cierre con encuesta | — |

**Rechazos.** Todo rechazo lleva el motivo escrito del proveedor y la cláusula aplicada. El comprador puede pedir una revisión, una sola vez.

## D5. Convenios y remuneración

`coverage.partner_agreement` por aliado y producto, con vigencia y una lista de reglas `remuneration_rule`:

| Evento | Modalidad | Objetivo de negociación (Modelo Actualizado) |
|---|---|---|
| Contacto básico | Monto fijo | Financiamiento USD 8; seguro USD 4 |
| Contacto calificado | Monto fijo | Financiamiento USD 20; seguro USD 10 |
| Contacto con Trust Verified | Monto fijo | Seguro USD 15 |
| Solicitud completa | Monto fijo | Financiamiento USD 40 |
| Cierre | Porcentaje con mínimo y máximo | Desembolso 1 % (100–500); prima neta 12,5 %; plan de garantía 20 % |
| Renovación | Porcentaje | Seguro 7,5 % |

Si el convenio paga por contacto y por cierre, el anticipo se descuenta de la liquidación final. Una regla de seguros solo se activa con `compliance_approved_at` registrado (puerta 0.2). Los montos son configuración, no código.

## D6. Atribución y conciliación

Un cierre se atribuye a Motoria si ocurre dentro de `attribution_until`, el comprador no figura como cliente previo documentado del aliado y la solicitud no es duplicada. Cada mes se genera `coverage.reconciliation` por aliado: solicitudes aceptadas, cierres reportados, anulaciones y monto esperado. El aliado confirma o disputa cada línea; el backoffice registra la respuesta.

## D7. Integración en dos etapas

- **Piloto**: adaptador `ManualPartnerAdapter`. El botón abre WhatsApp o el portal del aliado con el código; el operador de Motoria carga la cotización y la emisión en el backoffice con los documentos del aliado. Encaja en el presupuesto de USD 5.000 (enlaces, sin integración automática).
- **Segunda etapa**: adaptadores por API detrás de `InsurancePartnerPort` (`quote`, `accept`, `status`), `WarrantyProviderPort` (`eligibility`, `offer`, `activate`, `claim`) y el puerto de financiamiento existente. Webhooks firmados del aliado actualizan estados; nunca se confía en un estado sin firma.

## D8. Datos mínimos al aliado

Con el consentimiento específico, se envía solo lo necesario: vehículo, informe vigente (enlace con vencimiento), nombre y teléfono del comprador. Nunca el número de identificación completo ni documentos del titular registral. El envío queda en la bitácora con fecha y destinatario. Ley 8968.

## D9. Experiencia

- Informe y ficha: «Cotizar seguro», «Ver garantía» (y «Simular crédito», ya existente).
- «Verificar otro carro»: al entregar el informe, se ofrecen los mismos accesos.
- «Mis respaldos»: tarjetas por producto con estado, aliado, documentos y fecha; «Reportar una avería» solo con garantía activa.
- WhatsApp: el asistente responde con datos del expediente; si falta evidencia, dice que está pendiente; deriva a una persona ante dudas.

## D10. OmniaBrain como backoffice de operación

> Ampliado en `add-integracion-omniabrain`: los contratos (convenios), la liquidación, la facturación electrónica, el cobro y la conciliación también se operan en OmniaBrain. Motoria envía los eventos atribuibles (D6).

El seguimiento de averías y de solicitudes a aliados es trabajo de mesa de servicio: colas, SLA, asignación, talleres, WhatsApp, encuestas, pagos a talleres y conciliación. Por eso no se construye en el backoffice de Motoria: se opera en **OmniaBrain**. Sus módulos cubren ese trabajo:
- mesa de servicio: tickets, tipificación, SLT/SLA, grupos de soporte, canal WhatsApp, órdenes de servicio, cierre y encuesta;
- integraciones: webhooks entrantes y salientes, aliados;
- CRM;
- cuentas por cobrar y contabilidad.

Reparto:
- **Motoria** es el frente del comprador y el registro de lo contractual: garantía activa, solicitud, caso con su línea de tiempo visible en «Mis respaldos», consentimientos y bitácora de envíos (Ley 8968).
- **OmniaBrain** es el sistema de trabajo:
  - el ticket del caso, con tipificación «Garantía mecánica / componente» y SLA por estado;
  - la asignación al ajustador y al taller aliado (orden de servicio);
  - las conversaciones por WhatsApp;
  - los adjuntos del taller;
  - la aprobación del proveedor;
  - el pago al taller;
  - la encuesta;
  - los reportes de cumplimiento de SLA por taller y proveedor.
- **Integración**: un puerto `OperationsDeskPort` en Motoria.
  - **Salida**: al crear o actualizar un caso, Motoria envía un webhook firmado (HMAC, con clave de idempotencia) con `MOT-A-XXXXX` como referencia externa y datos mínimos (D8).
  - **Entrada**: cada cambio de estado del ticket vuelve por un webhook firmado. Motoria lo valida contra la máquina de estados de D4 y actualiza la línea de tiempo; si el estado no es válido, lo rechaza y lo registra.
  - **Reintentos**: con espera creciente. Si OmniaBrain no responde, el caso queda en `REPORTED` con alerta en el backoffice de Motoria.
- **Adaptador**: el formato exacto lo define la documentación de integración de OmniaBrain (pendiente). Hasta tenerla, el adaptador del piloto es manual: el operador abre el ticket y actualiza el estado en Motoria.
- Las solicitudes de seguro y garantía (D2) pueden usar la misma vía después, como oportunidades en el CRM de OmniaBrain; el primer alcance son las averías.

## D11. Garantía incluida en la certificación — REEMPLAZADO por D12 (Plan maestro, 2026-12-21)

> **Reemplazado.** La garantía ya no se incluye en la certificación. El margen de la opción cae a medida que se venden más carros certificados: el vendedor paga USD 70 extra; cada activación cuesta USD 60 de prima; la operación cuesta USD 5 y la pasarela 4 % de los USD 70 (USD 2,80).
>
> | Carros vendidos dentro de la vigencia (activaciones) | 40 % | 60 % | 80 % | 100 % |
> |---|---|---|---|---|
> | Margen por certificación (USD) | 38,20 | 26,20 | 14,20 | 2,20 |
>
> Es decir, cuanto mejor funciona el mercado, menos gana Motoria y más riesgo de precio asume; además, Motoria quedaría como tomador de una póliza colectiva. La opción «certificación con garantía incluida» (USD 173) se retira del pago del vendedor y se apaga por configuración (`motoria.coverage.included.enabled=false`, por defecto). No se borran datos ni tablas: los registros existentes conservan su ciclo de vida y la opción puede reactivarse solo con una decisión nueva. El texto siguiente queda como historia.


El vendedor que paga la certificación puede vender su carro «con garantía». Una porción del pago es la **prima de la cobertura de garantía** que Motoria contrata con la aseguradora.

- **Póliza colectiva.** Motoria es el tomador; cada carro certificado y vendido se agrega a la póliza, con el comprador como asegurado. El riesgo y los reclamos son de la aseguradora. Motoria no forma un fondo propio para pagar reparaciones ni recauda primas por cuenta de terceros: compra la cobertura y la incluye en su precio (validar en la puerta 0.2).
- **Activación con la venta.** La cobertura pasa al comprador en la fecha de la venta. La prima se paga a la aseguradora en ese momento (opción preferida) o al certificar, con crédito o devolución si no hay venta, según el convenio.
- **Cobertura incluida básica.** Por ejemplo, 3 meses solo para motor y transmisión, con tope bajo y las exclusiones del informe. Al activarse, se ofrece al comprador ampliarla a 6 o 12 meses con cobertura completa. La ampliación la paga el comprador y se remunera según D5.
- **Precio.** `costo de inspección + margen + prima básica × tasa de venta dentro de la vigencia`. La prima es la primera cifra a pedir a la aseguradora.
- **Información.** El anuncio muestra «Se vende con garantía», la vigencia y un enlace a las condiciones. También aclara que no reemplaza la garantía legal del vendedor (Ley 7472).
- **Variante.** La misma cobertura puede ser una cobertura opcional, «Garantía de compra usado», dentro de la póliza de autos que la aseguradora ya vende, para el comprador que contrata ese seguro.

## D12. Garantía mecánica opcional, elegida por el comprador

- **Producto aparte.** La garantía mecánica es un producto opcional que el comprador elige y que se cotiza por separado del sello. El sello por sí solo no cubre averías y la garantía no reemplaza la garantía legal del vendedor (Ley 7472).
- **Planes.** 3, 6 y 12 meses desde USD 99, 199 y 349 (precios «desde», configurables: `motoria.coverage.warranty.plan-prices`, `…enabled-months`, `…currency`). El plan de 24 meses (USD 599) queda reservado y apagado hasta que el proveedor lo confirme. Una solicitud de garantía nombra un plan ofrecido y guarda el precio de partida (`requested_plan_months`, `requested_price`, `requested_currency`); un plan apagado o sin precio se rechaza con `COVERAGE_PLAN_NOT_AVAILABLE`.
- **Condiciones antes de pedir.** Antes de la solicitud se muestra el catálogo (`GET /coverage/settings` → `warranty`): qué cubre (motor y transmisión primero), exclusiones, deducible, tope, período de espera (30 días o 1.000 km por defecto), talleres y tiempos de revisión, diagnóstico y decisión. Lo que no esté confirmado por convenio se muestra «por confirmar con el aliado».
- **Riesgo.** La aseguradora o su administradora asume el riesgo; Motoria no financia reparaciones.
- **Sin convenio.** Sin convenio vigente con un proveedor de garantías, la solicitud queda «En cotización con el aliado» y nunca se muestra activa sin número, fecha de inicio y canal de reclamos.
- **Distintivo.** `ListingWarrantyBadge` («Garantía activa») solo aparece con una garantía realmente vigente (`GET /coverage/listings/{id}/warranty`). Desaparece todo rastro de «Se vende con garantía».
- **Casas rodantes.** Para un vehículo de categoría `RV`, la solicitud exige indicar si pide solo chasis y motor (`CHASSIS_ENGINE`) o también la zona habitable (`CHASSIS_ENGINE_AND_LIVING_AREA`) (`rv_scope`, `COVERAGE_RV_SCOPE_REQUIRED`).

## D13. Seguros por medio de un corredor (GSI) configurable

- **Aliado corredor.** Tipo de aliado nuevo `INSURANCE_BROKER` con nombre y licencia. El corredor real (GSI) entra solo por configuración (`motoria.coverage.insurance-broker.enabled`, `.name`, `.license`, `.partner-id`); el demo usa «Corredora Demo (ficticia)» y GSI nunca aparece en datos sembrados.
- **Botón «Solicitar contacto de {corredor}».** En la ficha del anuncio y en los informes compartibles de verificación y de certificación. Muestra quién asesora (corredor y licencia) y quién respalda la cobertura (la aseguradora que el corredor elija). Pide autorización explícita para compartir datos mínimos (nombre, teléfono y vehículo) y aclara que el comprador puede seguir sin seguro.
- **Registro.** Reutiliza las solicitudes con código `MOT-XXXXX` y «Mis respaldos»: guarda fecha, versión del consentimiento, origen (`LISTING`, `VERIFICATION_REPORT`, `SHARED_REPORT`, `CERTIFICATION_REPORT`, `MI_GARAJE`) y estado, y anota en la bitácora el envío de datos al corredor.
- **Entrada para Mi Garaje.** Servicio público `POST /me/coverage/insurance-contact` (origen `MI_GARAJE` con anuncio, verificación o vehículo manual) y el componente `InsuranceContactButton`/`InsuranceContactTarget` del portal, listos para el futuro «Mi Garaje».
- **Sin ingresos por seguros.** Motoria no registra ingresos por seguros: la remuneración esperada de `INSURANCE` es 0 por defecto (`motoria.coverage.insurance.remuneration-enabled=false`); los eventos de atribución se siguen registrando para medir.
- **Medición separada.** La bandeja y la conciliación muestran conteos por estado y el embudo de seguros por separado: solicitudes, cotizaciones, pólizas y renovaciones (`GET /backoffice/coverage/requests/counts`).
- **Póliza vigente con evidencia.** Una póliza solo se muestra vigente con número, fechas verificadas y documento (`contract.document_url`, `contract.dates_verified_at`); sin ellos la emisión se rechaza (`COVERAGE_POLICY_EVIDENCE_REQUIRED`).

## D14. Cotización de seguro en línea como camino principal (decisión del dueño, 2026-12-21)

Reemplaza a «Solicitar contacto de {corredor}» (D13) como el camino principal: el comprador cotiza en línea y ve opciones con prima antes de hablar con nadie. El contacto queda solo como alternativa («Prefiero que me contacten»), con el mismo registro de D13.

- **Quién hace qué.** La cotización viaja a **Broker Nexus**, el broker de OmniaBrain, por la bandeja de salida firmada (`add-integracion-omniabrain` D9). **GSI** (correduría registrada en SUGESE, nombre configurable) asesora y formaliza la contratación; la aseguradora emite la póliza. El resultado lo dice textualmente: «Una cotización no es una póliza. {corredor}, correduría registrada en SUGESE, le asesora y formaliza la contratación; la aseguradora emite la póliza.»
- **Puerto `InsuranceQuotePort` y adaptadores**, elegidos por `motoria.coverage.insurance-quote.adapter`:
  - `simulator` (demo): 2 o 3 aseguradoras ficticias («Aseguradora Demo A/B/C (ficticia)») con prima anual y mensual determinista según valor, antigüedad, tipo, uso, edad del conductor, provincia, coberturas y deducible. Ningún dato sale de Motoria. El backend se niega a arrancar con él en producción sin el perfil `demo`.
  - `brokernexus`: esqueleto. Encola `insurance.quote.requested` en la bandeja de salida de OmniaBrain y recibe `insurance.quote.ready` / `insurance.quote.failed` por el webhook firmado. Requiere `motoria.omniabrain.enabled=true`. El mapeo de campos espera la documentación de Broker Nexus (marcado `TODO(Broker Nexus)` en el código).
  - `manual` (por defecto en producción): el equipo carga las opciones de las aseguradoras desde el backoffice.
  - `off`: sin cotización en línea; solo queda el contacto.
- **Estados.** `QUOTING` → `QUOTED` → `CHOSEN`; `QUOTING` o `QUOTED` → `EXPIRED` (vencida la vigencia, o sin respuesta tras `quoting-timeout`, 72 h por defecto); `QUOTING` → `FAILED` (el cotizador falla o el operador la marca). Una sola cotización en curso por cliente y vehículo (`COVERAGE_QUOTE_IN_PROGRESS`). El portal consulta cada 2 s durante 20 s y luego muestra «le avisamos»; la cotización queda en «Mis respaldos».
- **Datos (Costa Rica).** Vehículo: placa, marca, modelo, año, valor asegurado (CRC o USD), uso (particular, comercial o plataforma) y tipo (carro, moto o casa rodante). Titular: nombre, cédula o DIMEX (validados), fecha de nacimiento (mayor de edad), provincia, teléfono y correo. Coberturas: responsabilidad civil, daños propios, robo y asistencia; preferencia de deducible. Se precargan del anuncio, del informe o de Mi Garaje y del perfil.
- **Consentimiento y datos mínimos.** Autorización explícita con versión (`motoria.coverage.insurance-quote.consent-version`) para compartir los datos con Broker Nexus y el corredor; sin la versión vigente se rechaza (`COVERAGE_CONSENT_REQUIRED`). Cada envío se anota en la bitácora de la cotización (Ley 8968). Las vistas muestran la identificación enmascarada; al vencer o fallar, se enmascara la identificación guardada y se borra la fecha de nacimiento.
- **Resultado.** Opciones por aseguradora con prima anual y mensual, coberturas, deducibles, vigencia y condiciones resumidas. «Elegir esta opción» pasa a `CHOSEN`, abre (o reutiliza) la solicitud de seguro `MOT-XXXXX` al corredor para que formalice y encola `insurance.quote.chosen`. La póliza solo se muestra vigente con la regla de D13 (número, fechas verificadas y documento).
- **Dónde.** «Cotizar seguro en línea» en la ficha, los informes y Mi Garaje (mismo componente, con origen); «Mis respaldos» y cada carro de Mi Garaje muestran sus cotizaciones con estado, opciones y vencimiento.
- **Backoffice.** Bandeja de cotizaciones por estado, detalle con bitácora, carga manual de opciones, «marcar fallida» y embudo (cotizaciones, cotizadas, elegidas, pólizas) también en la conciliación.
- **Registro.** Tablas `coverage.insurance_quote` y `coverage.insurance_quote_option`, código `MOT-C-XXXXX`; migración `V81__cotizacion_seguro_en_linea.sql`.

## Riesgos

- Clasificación regulatoria de la garantía: si SUGESE la considera seguro, solo puede ofrecerla un canal autorizado. Puerta 0.3.
- Conflicto de interés entre verificar y referir al corredor o vender cobertura: el informe no cambia según el producto contratado; lo revisa un tercero (puerta 0.2).
- Dependencia del aliado para cargar estados en el piloto: se mide el tiempo de respuesta por aliado.
