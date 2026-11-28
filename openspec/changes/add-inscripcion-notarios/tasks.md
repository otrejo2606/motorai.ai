# Tasks

Marcas: (A) agente, (B) puerta del dueño. Una marca [x] significa «escrito», nunca «compilado ni probado»; eso lo confirma el CI. Migración: **V12**, dentro del rango de F1 (V1 a V19). Rama: `feat/caracteristicas-vehiculo` (encima de `add-caracteristicas-vehiculo`).

Rutas de evidencia relativas a `backend/src/main/java/ai/motoria/` (código), `backend/src/main/resources/` (migraciones y configuración), `backend/src/test/java/ai/motoria/` (pruebas) y `frontend/` (web).

## 0. Puertas

- [ ] 0.1 (B) Confirmar con la DNN, el Colegio de Abogados y Abogadas y el BCCR (Soporte Firma Digital): URL exactas de sus consultas públicas (`VITE_DNN_LOOKUP_URL`, `VITE_BAR_LOOKUP_URL`, `VITE_SIGNATURE_LOOKUP_URL`; la de firma digital verifica el certificado sin documento adjunto, design D3), formato del código de inscripción del notario ante la DNN (hoy letras, dígitos y guiones, design D7) y vigencia habitual de la constancia de estar al día. También si un DIMEX puede ejercer el notariado (el Código Notarial pide requisitos de nacionalidad; por verificar).
- [ ] 0.2 (B) Textos legales: consentimiento de tratamiento de datos (Ley 8968, PRODHAB) y términos para notarios aliados, con su versión (`motoria.notary.data-consent-version`, `motoria.notary.terms-version`). Hoy los textos del portal son provisionales.
- [ ] 0.3 (B) Decidir si se exige la garantía de fidelidad o el fondo de garantía notarial aparte de la póliza de responsabilidad civil (design D9). Hoy queda cubierta por la habilitación vigente de la DNN.
- [ ] 0.4 (B) Monto mínimo de cobertura de la póliza, si lo hay, y revisión de la lista de aseguradoras sugeridas contra el registro de la SUGESE (design D9).
- [ ] 0.5 (B) Asignar a mano el rol `NOTARY` en Keycloak a cada notario aprobado, o encargar el consumidor de `notary.approved` con cliente de administración de Keycloak (design D11).

## 1. Backend

- [x] 1.1 (A) Migración V12 con esquema propio `notary`, auditoría de columnas, CHECK de estados y unicidad parcial de carné y código de la DNN. Evidencia: `db/migration/V12__notary.sql`.
- [x] 1.2 (A) Dominio: estados, certificaciones, documentos, reglas de vigencia y asignabilidad (design D2, D3, D6). Evidencia: `notary/domain/NotaryApplication.java` (`isAssignable`, `lapsedCredentials`, `expiryAlert`, `refreshLapse`, `approve`, `reject`, `requestChanges`, `suspend`, `reinstate`), `NotaryDocument.java`, `NotaryStatusChange.java`, `NotaryStatus.java`, `NotaryCredential.java`, `NotaryDocumentType.java`, `NotaryDetails.java`, `OfficeHours.java`, `ProtectedIdNumber.java`, `NotaryIdType.java`, `Province.java`, `ServiceModality.java`, `PolicyCurrency.java`, `DocumentReviewStatus.java`, `ExpiryAlert.java`, `AlertFilter.java`.
- [x] 1.3 (A) Validaciones con códigos estables (design D7). Evidencia: `notary/domain/NotaryRules.java`, `notary/exception/NotaryErrorCodes.java`.
- [x] 1.4 (A) Póliza de responsabilidad civil: columnas, validaciones `NOTARY_POLICY_*`, documento obligatorio y verificación (design D9). Evidencia: `db/migration/V12__notary.sql` (`policy_*`), `notary/domain/NotaryRules.java`, `notary/domain/NotaryDocumentType.java` (`LIABILITY_POLICY`), `notary/domain/NotaryCredential.java` (`LIABILITY_POLICY`).
- [x] 1.5 (A) Repositorios con consultas de fragmentos fijos y parámetros. Evidencia: `notary/repository/NotaryApplicationRepository.java`, `NotaryDocumentRepository.java`, `NotaryStatusChangeRepository.java`.
- [x] 1.6 (A) Servicio del solicitante: borrador, envío y documentos (design D4, D5, D10). Evidencia: `notary/service/NotaryApplicationService.java`, `NotaryRequestNormalizer.java`, `NotarySettings.java`.
- [x] 1.7 (A) Servicio del backoffice: cola con filtros, detalle, verificación, revisión de documentos, vista de páginas y decisiones (design D3). Evidencia: `notary/service/NotaryReviewService.java`.
- [x] 1.8 (A) Job diario de vencimientos y puerto de asignación (design D6). Evidencia: `notary/service/NotaryExpiryJob.java`, `notary/service/NotaryAssignmentAdapter.java`, `common/port/NotaryAssignmentPort.java`.
- [x] 1.9 (A) DTO, mapper y REST: `/notary/application` (autenticado) y `/admin/notaries` (ADMIN). Evidencia: `notary/dto/*.java`, `notary/mapper/NotaryMapper.java`, `notary/rest/NotaryApplicationResource.java`, `notary/rest/AdminNotaryResource.java`.
- [x] 1.10 (A) Eventos por el outbox (design D8). Evidencia: `common/event/EventType.java` (`NOTARY_*`), `notary/event/NotaryEventProducer.java`, `NotaryStatusPayload.java`, `NotaryLapsedPayload.java`.
- [x] 1.11 (A) Cifrado de la identificación sin depender de `user` (design D10). Evidencia: `common/security/PersonalDataCipher.java`.
- [x] 1.12 (A) Media: clase `NOTARY_DOCUMENT` y páginas de PDF para el analista (design D5). Evidencia: `media/domain/MediaKind.java`, `media/service/MediaPolicy.java`, `media/service/MediaUploadService.java` (`assertKindAllowedForCaller`), `media/service/MediaPortAdapter.java` (`ensurePdfPageImages`), `common/port/MediaSnapshot.java`.
- [x] 1.13 (A) Revocación de consentimientos con constancia (fecha, versión y usuario), no asignable sin ellos y aprobación bloqueada (design D13). Evidencia: `db/migration/V12__notary.sql` (`*_revoked_*`, `notary_application_consent_revoked_ck`), `notary/domain/NotaryConsent.java`, `notary/domain/NotaryApplication.java` (`withdrawConsent`, `hasConsents`, `isAssignable`, `approvalProblems`), `notary/service/NotaryApplicationService.java` (`withdrawConsent`), `notary/rest/NotaryApplicationResource.java` (`POST /consents/{consent}/withdraw`), `notary/dto/NotaryApplicationResponse.java` y `AdminNotarySummaryResponse.java` (`consentsInForce`), `notary/exception/NotaryErrorCodes.java` (`NOTARY_CONSENT_WITHDRAWN`).
- [x] 1.14 (A) Historial desde el primer guardado: fila (ninguno) a `DRAFT` (design D2). Evidencia: `notary/domain/NotaryApplication.java` (`creationChange`), `notary/service/NotaryApplicationService.java` (`saveMine`).
- [x] 1.15 (A) Aviso de PDF recortado: `maxPages` y `pageLimitReached` en la vista del documento (design D5). Evidencia: `notary/dto/NotaryDocumentViewResponse.java`, `notary/service/NotaryReviewService.java` (`viewDocument`).
- [x] 1.16 (A) Configuración. Evidencia: `application.properties` (`motoria.notary.*`, `motoria.media.max-size.notary-document`); `backend/src/test/resources/application.properties` (`motoria.notary.expiry-job.enabled=false`).

## 2. Frontend

- [x] 2.1 (A) Tipos y llamadas en `@motoria/api`, con carga de documentos con progreso. Evidencia: `packages/api/src/notary.ts`, `packages/api/src/index.ts`, `packages/api/src/types.ts` (`NOTARY_DOCUMENT` en `MEDIA_KINDS`), `packages/api/src/upload.ts` (`ALLOWED_TYPES`, `acceptFor`, `maxBytesFor`).
- [x] 2.2 (A) Portal: asistente «Trabaje con Motoria como notario», estados visibles, documentos con progreso, errores por código, ruta y menú (design D12). Evidencia: `apps/portal-cliente/src/pages/notary/NotaryApplicationPage.tsx`, `NotaryDocumentsStep.tsx`, `NotaryErrorAlert.tsx`, `notaryForm.ts`, `insurers.ts`, `notary.css`; `apps/portal-cliente/src/App.tsx`.
- [x] 2.3 (A) Backoffice: cola «Notarios» con filtros y alertas, y detalle con verificación por certificación y por documento y decisiones (design D3). Evidencia: `apps/backoffice/src/pages/NotariesPage.tsx`, `NotaryDetailPage.tsx`, `apps/backoffice/src/components/NotaryErrorAlert.tsx`, `apps/backoffice/src/App.tsx`, `apps/backoffice/src/config.ts` (`notaryLookups`), `apps/backoffice/src/vite-env.d.ts`, `apps/backoffice/.env.example`.
- [x] 2.4 (A) Textos en español (trato de usted) e inglés con paridad exacta de claves, plurales con `{{count}}`. Evidencia: `packages/i18n/src/locales/es.ts` y `en.ts` (bloque `notary`; `renewalHint_one/_other`, `expiryAlertBody_one/_other`, `pageLimit_one/_other`, `historyCreated`, `consent`). Van en el commit anterior de la rama (UX), no en el de este cambio.
- [x] 2.5 (A) Consentimientos en la página del notario (no en `/consents`) con advertencia antes de retirarlos, y alerta en el backoffice (design D13). Evidencia: `apps/portal-cliente/src/pages/notary/NotaryConsentPanel.tsx`, `NotaryApplicationPage.tsx`, `notaryForm.ts` (`toRequest`), `packages/api/src/notary.ts` (`useWithdrawNotaryConsent`, `NOTARY_CONSENTS`), `apps/backoffice/src/pages/NotariesPage.tsx` y `NotaryDetailPage.tsx` (`consentsInForce`, `revokedOn`).
- [x] 2.6 (A) Verificación de la firma digital por consulta pública y aviso de páginas recortadas (design D3 y D5). Evidencia: `apps/backoffice/src/config.ts` (`notaryLookups.digitalSignature`), `vite-env.d.ts`, `.env.example` (`VITE_SIGNATURE_LOOKUP_URL`), `apps/backoffice/src/pages/NotaryDetailPage.tsx` (`lookupSignature`, `pageLimit`, `historyCreated`).

## 3. Pruebas (escritas, no ejecutadas)

- [x] 3.1 (A) Dominio: transiciones, verificación con quién y cuándo, borrado de la verificación al cambiar una sección o reemplazar un documento, bloqueo de identidad, vigencias, alerta de 30 días, póliza vencida, suspensión y reactivación, revocación de consentimientos (`withdrawingAConsentIsRecordedInAnyStatusAndMakesTheNotaryNotAssignable`, `consentCanBeWithdrawnWhilePending`) y fila de creación (`creationChangeStartsTheHistoryAtDraft`). Evidencia: `notary/domain/NotaryApplicationTest.java`.
- [x] 3.2 (A) Reglas: cédula, DIMEX, carné, fechas, póliza, escritura digital, teléfonos y completitud del envío. Evidencia: `notary/domain/NotaryRulesTest.java`, datos de `notary/NotaryFixtures.java`.
- [x] 3.3 (A) Servicio del solicitante: cifrado, formatos, carné tomado, envío incompleto y completo, documentos, fila de historial del primer guardado y retiro de consentimiento. Evidencia: `notary/service/NotaryApplicationServiceTest.java`.
- [x] 3.4 (A) Servicio del backoffice: revisión propia, borradores ocultos, aprobación incompleta y completa, aprobación sin consentimiento, motivo de rechazo de documento, páginas de PDF con aviso de límite y cotejo de identidad. Evidencia: `notary/service/NotaryReviewServiceTest.java`.
- [x] 3.5 (A) Roles y validación de los endpoints. Evidencia: `notary/rest/NotaryResourcesTest.java`.
- [x] 3.6 (A) Convención de migraciones: V12 obligatoria, esquema propio, auditoría, CHECK de estados y columnas de revocación de consentimientos. Evidencia: `common/persistence/MigrationVersionsTest.java` (`v12ShouldCreateTheNotaryTablesWithAuditAndStatusChecks`).
- [ ] 3.7 (A) Prueba de integración contra PostgreSQL de V12 (índices parciales, jsonb y consultas de la cola): pendiente; el proyecto aún no tiene pruebas con base de datos.

## 4. Fuera de este cambio

- Asignación de notarios a citas y expedientes (usará `NotaryAssignmentPort`), listado público de notarios (solo nombre, notaría y provincia) y avisos por correo de los eventos `notary.*` (hoy `notary.credentials.lapsed` no tiene consumidor: la alerta es solo la cola del backoffice).
- Verificación automática contra la DNN o el Colegio (no hay servicio conocido; por verificar).
