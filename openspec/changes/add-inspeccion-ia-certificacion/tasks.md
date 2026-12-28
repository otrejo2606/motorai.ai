# Tasks

Fase F2. Marcas: (A) agente, (B) puerta del dueño, (C) calendario no acelerable. Una marca [x] significa "escrito", nunca "compilado ni probado"; eso lo confirma el CI. Migraciones reservadas: **V20 a V39** (usadas V20 a V25). Base: `origin/master` `b1d915e` (rama `feat/inspeccion-certificacion`, design D13). Este change se archiva solo después de la tarea 0.7 (archivar) de `define-plataforma-motoria`, porque sus deltas modifican las specs base.

Rutas de evidencia relativas a `backend/src/main/java/ai/motoria/` (código), `backend/src/main/resources/` (migraciones y configuración), `backend/src/test/java/ai/motoria/` (pruebas) y `frontend/` (portales).

## 0. Puertas del dueño

- [ ] 0.1 (B)(C) Contratos con 3 a 5 aliados piloto (base 2.1): datos legales, ubicación exacta, horario, capacidad y servicios; capacitación en el protocolo antes de aprobarlos.
- [ ] 0.2 (B)(C) Conjunto dorado de fotos etiquetadas (daños por panel, odómetros, VIN y placas) para medir el peritaje (base 2.2). Mientras no se mida, `motoria.inspection.manual-review-default=true`.
- [ ] 0.3 (B) Servicio de visión local (sin proveedor externo): desplegar en la VM de IA un servicio que cumpla el contrato `inspection-vision-http-v1` del design D4, con el mismo patrón que `ml/photo-classifier`, y configurar `MOTORIA_INSPECTION_VISION_PROVIDER=http`, `MOTORIA_INSPECTION_VISION_URL` y, si se usa, `MOTORIA_INSPECTION_VISION_TOKEN` en el gestor de secretos. Decidir si ese servicio lee el odómetro y el VIN (OCR): mientras no lo haga, esos campos llegan nulos y el analista corrige las lecturas. Hasta entonces queda `provider=stub` y todo va a revisión manual.
- [ ] 0.4 (B) Umbrales (`motoria.inspection.*`), tabla de costos por severidad, tarifas de certificación (`MOTORIA_INSPECTION_FEE_REMOTE`, `MOTORIA_INSPECTION_FEE_PARTNER`), vigencia del certificado y umbral de calidad del aliado.
- [ ] 0.5 (B) Keycloak: asignar el rol de realm `PARTNER` a los operadores de los aliados aprobados.
- [ ] 0.6 (B) RabbitMQ: crear las colas nuevas y sus DLQ (`inspection.photos-submitted`, `certification.inspection-completed`, `listing.certification-completed`, `notification.inspection-events`) y retirar `certification.listing-certification-requested`.
- [ ] 0.7 (B) Apache APISIX: rutas de `/inspections`, `/partners`, `/partner-portal`, `/certifications`, `/admin/partners`, `/admin/inspection-checklist`, `/backoffice/inspections` y `/backoffice/certifications`.
- [ ] 0.8 (B) Consulta al operador de RTV sobre el kilometraje por convenio (base 2.3; F7).
- [ ] 0.9 (B) Decidir si se hace el análisis forense avanzado de manipulación (niveles de error, ruido, C2PA) y en qué fase: está fuera del roadmap D6 (design D11). Hasta entonces la sospecha de edición solo se señala al analista.
- [ ] 0.10 (B) Decidir si se crea un módulo de reclamos para usarlos como métrica de calidad del aliado: fuera del roadmap D6 (design D11).
- [ ] 0.11 (B) Archivar `define-plataforma-motoria` (su tarea 0.7) antes de archivar este change.

## 1. Plataforma (`common`, configuración)

- [x] 1.1 (A) Eventos nuevos en `EventType` con canal, reintento por outbox y DLQ, sin chocar con los de notarios y citas de master. Evidencia: `common/event/EventType.java:39` (`INSPECTION_PHOTOS_SUBMITTED` a `PARTNER_QUALITY_ALERT`); canales `inspection-photos-submitted-in`, `certification-inspection-completed-in`, `listing-certification-completed-in`, `notification-inspection-events-in` en `application.properties`; deshabilitados en `backend/src/test/resources/application.properties`.
- [x] 1.2 (A) Puertos entre módulos en `common.port` (design D10). Evidencia: `common/port/ListingInspectionPort.java`, `InspectionVisionPort.java`, `PartnerSchedulingPort.java`, `CertificationStatusPort.java`; ampliados `MediaPort.java:38` y `:43` (huella y fotos parecidas, junto a `checkPhotoAngle` de master), `VehicleRegistryPort.java` (diferencia observada) y `MediaSnapshot.java:9` (`exifPresent`; llamadores de master en `notary/service/NotaryApplicationServiceTest.java` y `NotaryReviewServiceTest.java` pasan `null`).
- [x] 1.6 (A) Cita de inspección separada de la cita de master (design D3 y D13). Evidencia: `common/port/PartnerAppointmentSnapshot.java:13` (antes `AppointmentSnapshot` de F2), `partner/service/PartnerSchedulingPortAdapter.java:65` y `:105`, `partner/domain/Appointment.java:23` (`@Entity(name = "PartnerAppointment")`), `db/migration/V22__partner.sql:96` (`ux_partner_appointment_active_inspection`); frontend `PartnerAppointmentStatus` en `frontend/packages/api/src/types.ts`, `useBookPartnerAppointment` y `useCancelPartnerAppointment` en `frontend/packages/api/src/inspectionHooks.ts`, textos `partnerAppointmentStatus` en `es.ts` y `en.ts`.
- [x] 1.3 (A) Consumidor heredado reemplazado (design D10). Evidencia: reescritos `certification/event/CertificationEventConsumer.java` (ahora escucha `inspection.completed`) y `certification/service/CertificationService.java` (verificación, revocación y vencimiento); borrados `certification/dto/CertificationRequestedCommand.java` y `backend/src/test/java/ai/motoria/certification/event/CertificationEventConsumerTest.java`; canal `listing-certification-requested-in` retirado de `application.properties`.
- [x] 1.4 (A) Configuración F2 con valores por defecto en código. Evidencia: bloque "F2" de `application.properties:296` (visión local en `:304` a `:310`, después de los bloques de notarios y citas de master); `inspection/service/InspectionSettings.java`, `partner/service/PartnerSettings.java`.
- [x] 1.5 (A) Errores en JSON también en el endpoint del PDF. Evidencia: `common/exception/GlobalExceptionMapper.java:25` (`type(MediaType.APPLICATION_JSON_TYPE)` en las tres respuestas).

## 2. `ai`

- [x] 2.1 (A) Caso `INSPECTION_VISION` con modelo de visión local (sin LLM ni proveedor externo), imágenes JPEG reducidas y registro en `ai_inference` con la versión del modelo y del contrato. Evidencia: `ai/domain/AiUseCase.java:6`, `ai/service/InspectionVisionService.java:49` (`inspection-vision-http-v1`) y `:77`, `ai/integration/VisionImageEncoder.java`, `ai/integration/InspectionVisionModelPort.java`, `ai/integration/InspectionVisionModelPortProducer.java:17`. `ai/integration/HttpLlmAdapter.java`, `LlmRequest.java`, `StubLlmAdapter.java` y `ai/service/AiPrompts.java` quedan idénticos a master.
- [x] 2.2 (A) Validación del esquema y descarte contado. Evidencia: `ai/service/InspectionVisionValidator.java:51`; llamado en `ai/service/InspectionVisionService.java:115`.
- [x] 2.3 (A) Adaptador `stub` (por defecto) con resultado vacío y confianza 0. Evidencia: `ai/integration/StubInspectionVisionModelAdapter.java:31`.
- [x] 2.5 (A) Cliente HTTP del servicio local con el contrato y los códigos del design D4. Evidencia: `ai/integration/HttpInspectionVisionModelAdapter.java:96` (cuerpo) y `:114` (estados y respuesta), `ai/integration/InspectionVisionModelUnavailableException.java`.
- [ ] 2.4 (A) Medir precisión por panel, odómetro y VIN con el conjunto dorado y decidir la aprobación automática (depende de 0.2 y 0.3).
- [ ] 2.6 (A) Servicio de inferencia de visión en Python (fuera de este change, como `ml/photo-classifier`; depende de 0.3).

## 3. `media`

- [x] 3.1 (A) V20: huella perceptual y bandas indexadas. Evidencia: `db/migration/V20__media_huella.sql`, `media/domain/MediaObject.java` (`assignPerceptualHash`).
- [x] 3.2 (A) dHash en Java puro y cálculo al confirmar cada foto de vehículo, también las de la captura guiada de master. Evidencia: `media/service/PerceptualHash.java:24`, `media/domain/MediaKind.java:20` (`isVehiclePhoto`), `media/service/MediaUploadService.java:144` y `:152`.
- [x] 3.3 (A) Búsqueda de fotos parecidas por bandas y distancia exacta. Evidencia: `media/repository/MediaObjectRepository.java:31`, `media/service/PerceptualHashService.java`, `media/service/MediaPortAdapter.java:156` y `:161` (junto a `checkPhotoAngle`, `:151`).
- [x] 3.4 (A) Cálculo por lotes de la huella de las fotos anteriores a F2. Evidencia: `media/service/PerceptualHashBackfillJob.java:31`.
- [x] 3.5 (A) Tipo `INSPECTION_PHOTO` solo para el rol `PARTNER`, con copia pública sin metadatos, junto a `NOTARY_DOCUMENT` de master. Evidencia: `media/domain/MediaKind.java`, `media/service/MediaPolicy.java:44` y `:54`, `media/service/MediaUploadService.java:148` y `:176`.

## 4. `vehicle`

- [x] 4.1 (A) V21 y diferencia observada con fuente `PHOTO_OBSERVED` (cubre la parte de la tarea 6.2 de F1 que dependía del VIN y el color de las fotos). Evidencia: `db/migration/V21__vehicle_diferencia_fuente.sql:8` (`source` con `DEFAULT` constante, sin `UPDATE`) y `:12` a `:13` (quita el `DEFAULT` y agrega `registry_discrepancy_source_ck`), `vehicle/domain/RegistryDiscrepancy.java:66` y `:77` (siempre asigna `source`), `vehicle/domain/DiscrepancySource.java`, `vehicle/service/VehicleRegistryPortAdapter.java:57`.

## 5. `partner`

- [x] 5.1 (A) V22: aliados, operadores y citas con índice único parcial de cita activa, sin tocar el esquema `appointment` de V14. Evidencia: `db/migration/V22__partner.sql:65` y `:96`, `partner/domain/Partner.java`, `PartnerOperator.java`, `Appointment.java:23`.
- [x] 5.2 (A) Registro `PENDING` y aprobación del `ADMIN` solo con documentos y capacitación; suspensión y reactivación; operadores. Evidencia: `partner/service/PartnerRegistrationService.java`, `partner/service/PartnerAdminService.java:83`, `partner/rest/PartnerResource.java`, `partner/rest/PartnerAdminResource.java`.
- [x] 5.3 (A) Agenda con franjas, sesiones simultáneas y capacidad diaria; reserva con bloqueo de la fila del aliado. Evidencia: `partner/domain/AvailabilityCalculator.java:44`, `partner/repository/PartnerRepository.java:25`, `partner/service/PartnerSchedulingPortAdapter.java:65`, `partner/service/PartnerDirectoryService.java`.
- [x] 5.4 (A) Métricas de calidad y `partner.quality.alert`. Evidencia: `partner/domain/PartnerQualityPolicy.java:28`, `partner/service/PartnerQualityService.java:39`, `partner/event/PartnerEventProducer.java`.
- [x] 5.5 (A) Portal del operador (sus aliados y citas del día). Evidencia: `partner/service/PartnerPortalService.java`, `partner/rest/PartnerPortalResource.java`.
- [ ] 5.6 (A) Liquidación del aliado (depende del cobro, F5; design D11).

## 6. `inspection`

- [x] 6.1 (A) V23 con la semilla de la lista mecánica de CR. Evidencia: `db/migration/V23__inspection.sql`, entidades de `inspection/domain/`.
- [x] 6.2 (A) Solicitud con opciones, tarifa, fotos obligatorias y una inspección activa por anuncio. Evidencia: `inspection/service/InspectionRequestService.java:103` y `:120`; agenda `:200`.
- [x] 6.3 (A) Captura certificada con ubicación, lista mecánica, OBD y cierre. Evidencia: `inspection/service/InspectionCaptureService.java:94`, `:146`, `:191`, `:237`; `inspection/domain/CaptureLocationPolicy.java:25`.
- [x] 6.4 (A) Análisis asíncrono: integridad, visión y reglas. Evidencia: `inspection/event/InspectionAnalysisConsumer.java`, `inspection/service/InspectionAnalysisService.java`, `inspection/service/InspectionAnalysisTx.java:113` y `:148`, `inspection/domain/PhotoReusePolicy.java:24`.
- [x] 6.5 (A) Reglas de odómetro, consistencia y nivel. Evidencia: `inspection/domain/OdometerPolicy.java:50`, `inspection/domain/ConsistencyPolicy.java:45` y `:62`, `inspection/domain/CertificationLevelPolicy.java:48` y `:86`, `inspection/service/InspectionEvaluator.java:93`.
- [x] 6.6 (A) Bandeja y decisión del analista con registro de la decisión humana en la inferencia. Evidencia: `inspection/service/InspectionReviewService.java:128`, `:188`, `:213`, `:241`; `inspection/rest/BackofficeInspectionResource.java`.
- [x] 6.7 (A) Informe JSON y PDF en español e inglés. Evidencia: `inspection/service/InspectionReportService.java:92`, `inspection/integration/InspectionPdfRenderer.java:65` (fechas y números según el idioma: `localeOf`, `Formats`), `backend/src/main/resources/inspection/report-labels.json`.
- [x] 6.8 (A) Lista mecánica configurable por el `ADMIN`. Evidencia: `inspection/service/ChecklistService.java`, `inspection/rest/ChecklistAdminResource.java`.
- [x] 6.9 (A) Eventos con su significado (design D1). Evidencia: `inspection/event/InspectionEventProducer.java`.

## 7. `certification` y `listing`

- [x] 7.1 (A) V24 y emisión idempotente con reemplazo del certificado anterior. Evidencia: `db/migration/V24__certification.sql`, `certification/service/CertificationIssuer.java:37`, `certification/event/CertificationEventConsumer.java`.
- [x] 7.2 (A) Vencimiento, revocación y verificación pública. Evidencia: `certification/service/CertificationExpiryJob.java:24`, `certification/service/CertificationService.java:40`, `certification/rest/CertificationResource.java`, `BackofficeCertificationResource.java`, `certification/service/CertificationStatusPortAdapter.java`.
- [x] 7.3 (A) V25 y nivel vigente en el anuncio. Evidencia: `db/migration/V25__listing_certificacion.sql:7` a `:16`, `listing/domain/Listing.java:304`, `:327` y `:344`, `listing/service/ListingCertificationService.java:41`, `listing/event/ListingCertificationConsumer.java`, `listing/mapper/ListingMapper.java:104` (`toCertification`) y `:213`, `listing/dto/ListingSummaryResponse.java`, `ListingResponse.java`.
- [x] 7.6 (A) Filtro de nivel mínimo y faceta en la búsqueda dinámica de master, con SQL de fragmento fijo y parámetros con nombre, faceta contada sin su propio filtro y relevancia por nivel con su índice (design D2 y D9). Evidencia: `listing/dto/ListingSearchRequest.java:131`, `listing/service/ListingSearchParser.java:138`, `listing/domain/ListingFilter.java:62`, `listing/domain/ListingFacetGroup.java:38`, `listing/repository/ListingSearchSql.java:62` (condición), `:94` (`RELEVANCE`), `:176` (faceta) y `:334`, `listing/service/ListingFacetService.java:50`, `listing/dto/ListingFacetsResponse.java:42`, `db/migration/V25__listing_certificacion.sql:21` y `:30` (índices; el de certificación es parcial solo por `status = 'PUBLISHED'`, design D2). `ListingRepository.java` y `ListingSearchService.java` quedan como en master.
- [x] 7.4 (A) Puerto del anuncio para la inspección. Evidencia: `listing/service/ListingInspectionPortAdapter.java`.
- [x] 7.5 (A) Notificaciones de los eventos F2 (solo registro, como F1). Evidencia: `notification/event/NotificationEventConsumer.java:99`, `notification/service/NotificationService.java:40`.

## 8. Frontend

- [x] 8.1 (A) Tipos y hooks del contrato D9. Evidencia: `frontend/packages/api/src/types.ts` (sección F2, `MEDIA_KINDS`, `ListingSearchParams.certification`, `ListingSummary.certificationLevel`, `ListingFacets.certificationLevels`, `PARTNER_APPOINTMENT_STATUSES`), `frontend/packages/api/src/inspectionHooks.ts`, `frontend/packages/api/src/index.ts:19`, `frontend/packages/api/src/client.ts` (`blob`), `frontend/packages/api/src/upload.ts:25` y `:31` (`INSPECTION_PHOTO` junto a `NOTARY_DOCUMENT`).
- [x] 8.2 (A) Portal: certificación y agenda, informe con PDF, nivel en anuncio, registro de aliado, captura del operador. Evidencia: `frontend/apps/portal-cliente/src/pages/certify/CertificationPage.tsx`, `PartnerPicker.tsx` (hora de Costa Rica con `useFormat().crTime`), `InspectionReportPage.tsx`, `pages/partner/PartnerApplyPage.tsx`, `PartnerAppointmentsPage.tsx`, `PartnerCapturePage.tsx`, `ListingDetailPage.tsx`, `MyListingsPage.tsx`, `App.tsx:43`, `:47`, `:53` a `:87`, `config.ts:40` (`PARTNER_ROLES`).
- [x] 8.6 (A) Filtro y sello de certificación en la búsqueda de master (`HomePage.tsx` ya no existe). Evidencia: `frontend/apps/portal-cliente/src/pages/search/searchState.ts:76`, `:254`, `:304`, `:356` y `:395`; `SearchFilters.tsx:437` (grupo con conteo) y `:701`; `SearchPage.tsx:86` (sello en la tarjeta) y `:218` (chip); textos `search.certification*` en `es.ts` y `en.ts`.
- [x] 8.3 (A) Backoffice: bandeja y revisión de inspecciones, aliados y lista mecánica. Evidencia: `frontend/apps/backoffice/src/pages/InspectionsPage.tsx`, `InspectionReviewPage.tsx`, `PartnersPage.tsx`, `PartnerDetailPage.tsx`, `ChecklistPage.tsx`, `reasons.ts`, `App.tsx:57`, `:67`, `:68` y `:110` a `:114`.
- [x] 8.4 (A) Sello de certificación en `ui`. Evidencia: `frontend/packages/ui/src/components/feedback.tsx` (`CertificationBadge`), `frontend/packages/ui/src/index.ts`.
- [x] 8.5 (A) Textos en español e inglés con las mismas claves (catálogos, errores de los códigos nuevos y pantallas). Evidencia: `frontend/packages/i18n/src/locales/es.ts` y `en.ts` (`en` tipado con `LocaleShape<typeof es>`); guardas de tipo de los 14 catálogos F2 contra sus tipos de `@motoria/api` en `frontend/packages/ui/src/i18nCoverage.ts:75` a `:88`; atajo de la bandera `certified` renombrado a «Registro verificado» y `listing.certificationTitle` «Inspección certificada» (design D9); el rótulo también se actualizó en el OpenSpec de la búsqueda: `openspec/changes/add-busqueda-dinamica/design.md:81` y `openspec/changes/add-busqueda-dinamica/specs/publicacion-anuncios/spec.md:6` a `:8`.

## 9. Pruebas (las ejecuta el CI)

- [x] 9.1 (A) Unitarias de reglas de nivel, odómetro, consistencia, ubicación y reutilización. Evidencia (escritas, no ejecutadas): `inspection/domain/CertificationLevelPolicyTest.java`, `OdometerPolicyTest.java`, `ConsistencyPolicyTest.java`.
- [x] 9.2 (A) Huella perceptual y bandas. Evidencia (escrita, no ejecutada): `media/service/PerceptualHashTest.java`; aserción de huella en `media/service/MediaUploadServiceTest.java`.
- [x] 9.3 (A) Agenda y calidad del aliado. Evidencia (escrita, no ejecutada): `partner/domain/AvailabilityCalculatorTest.java`.
- [x] 9.4 (A) Validación de la salida de visión y contrato del servicio local. Evidencia (escritas, no ejecutadas): `ai/service/InspectionVisionValidatorTest.java`, `ai/integration/HttpInspectionVisionModelAdapterTest.java` (estados, cuerpo, URL vacía y `stub`).
- [x] 9.5 (A) Roles REST y códigos estables. Evidencia (escrita, no ejecutada): `inspection/rest/InspectionResourceTest.java`; ajustadas al contrato nuevo `listing/rest/ListingResourceTest.java:302` (filtro) y `:377` (faceta) y `listing/service/ListingServiceTest.java`.
- [x] 9.7 (A) Filtro, faceta y relevancia de certificación en el SQL y el parser. Evidencia (escritas, no ejecutadas): `listing/repository/ListingSearchSqlTest.java:186`, `:202` y `:219`; `listing/service/ListingSearchParserTest.java:206`.
- [x] 9.8 (A) Convenciones de V20 a V25 (ASCII, auditoría, V22 separada de V14, V21 y V25 sin `UPDATE`, V21 con `DEFAULT` quitado y `CHECK`, V25 con el índice de relevancia reemplazado y el de certificación sin predicado sobre el rango). Evidencia (escritas, no ejecutadas): `common/persistence/MigrationVersionsTest.java:57`, `:87`, `:95` y `:113`.
- [ ] 9.6 (A) Pruebas de integración con base de datos de las migraciones V20 a V25 y del flujo completo (no hay perfil de prueba con base en el proyecto; queda para cuando exista). Avance 2026-12-12: V20 a V25 aplicada por el Flyway real y sus CHECK e índices con nombre verificados en `common/persistence/PostgresIntegrationTest.java` (Flyway real sobre PostgreSQL 16; corre cuando existe `MOTORIA_IT_DB_URL` hacia una base `*_it`); faltan las pruebas de repositorios y flujos, que necesitan un perfil de prueba con Hibernate.
