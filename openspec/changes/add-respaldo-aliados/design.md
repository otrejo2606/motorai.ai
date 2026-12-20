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

## D4. Averías

`coverage.claim_case`: número de caso, garantía activa asociada, descripción, fotos, taller, y estados `REPORTED → DIAGNOSIS → AUTHORIZED | REJECTED → REPAIRED → PAID`. Un rechazo guarda el motivo escrito del proveedor y permite pedir revisión una vez.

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

## Riesgos

- Clasificación regulatoria de la garantía: si SUGESE la considera seguro, solo puede ofrecerla un canal autorizado. Puerta 0.3.
- Conflicto de interés entre verificar y vender cobertura: el informe no cambia según el producto contratado; lo revisa un tercero (puerta 0.2).
- Dependencia del aliado para cargar estados en el piloto: se mide el tiempo de respuesta por aliado.
