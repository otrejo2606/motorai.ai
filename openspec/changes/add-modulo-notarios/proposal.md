# Módulo de notarios: expediente notarial del traspaso

## Por qué
Hoy el traspaso con notario aliado (add-citas-y-compraventa) solo cambia de estado. Para que la notaría trabaje dentro de Motoria hace falta un **expediente** con verificaciones, documentos, borrador de la escritura, aceptación del borrador por las partes, cobro de los gastos, firma y seguimiento en el Registro Nacional, con evidencia y bitácora.

## Qué cambia
- **Expediente notarial** sobre `notary.transfer_request` con número `TR-AAAA-NNNN` y ocho etapas: Expediente → Documentos → Borrador → Aceptación → Pago de gastos → Firma → Presentación al Registro → Inscrito. Nuevos estados `DRAFTING`, `PARTIES_REVIEW`, `FEES_PENDING`, `PRESENTED`, `DEFECTIVE` (compatibles con los de add-citas-y-compraventa).
- **Verificaciones** automáticas (identidad, gravámenes y VIN del Registro) y manuales con evidencia (marchamo, multas, TIVE, pago del precio) cuando no hay fuente de datos.
- **Documentos** privados y cifrados, con lista requerida configurable, revisión (aprobar/rechazar con motivo) y enlaces firmados de vida corta.
- **Plantillas de escritura** con variables y **borrador** en Markdown restringido, con versiones inmutables, diferencias entre versiones y PDF con la marca «BORRADOR – no es la escritura» y su SHA-256.
- **Aceptación del borrador** por cada parte con un código de 6 dígitos (SMS/WhatsApp/correo). **No es una firma** (Ley 8454): solo deja constancia con huella, versión, fecha, canal, número enmascarado, IP y dispositivo. Una versión nueva invalida las aceptaciones anteriores.
- **Gastos**: honorarios por el arancel de referencia del Colegio de Abogados con la tarifa versionada de financing (una sola fórmula, `TransferCostPort`), ajuste por expediente con motivo visible, cobro en línea (`NOTARY_FEES`) o registro de pago fuera de Motoria y número de factura.
- **Firma** presencial en cita agendada (por defecto) y registro de la escritura (número, tomo/folio, fecha). Firma digital GAUDI Móvil (BCCR) **preparada pero deshabilitada** tras un puerto.
- **Registro Nacional**: presentación, defectos y corrección, inscripción; aviso a las partes en cada cambio.
- **Bitácora inalterable**, accesos estrictos (404 a quien no es parte, notario asignado o backoffice), retención configurable (Ley 8968).
- **Backoffice**: detalle del expediente con bitácora, reasignación de notario (existente) y plantillas globales.
- **Demo**: notaría ficticia `notario@motoria.demo` y expediente TR-2026-0142 del Outlander DEMO001 en aceptación, con borrador v3 y una aceptación.

## Impacto
- Backend: `notary` (dominio, servicios, REST), `common/port` (`TransferCostPort`, `NotarialIdentityPort`, `OneTimeCodePort`), adaptadores en `financing`, `user` y `notification`; migración V99.
- Frontend: `@motoria/api` (`notaryCase.ts`), portal (`/notary/cases`, `/notary/cases/:id`, `/notary/templates`, `/transfers/:id/review`), backoffice (`/transfers/:id/case`, `/notary-settings`), i18n es/en.
