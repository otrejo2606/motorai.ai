# Tasks

Marcas: (A) agente, (B) puerta del dueño. Una marca [x] significa «escrito», nunca «compilado ni probado»; eso lo confirma el CI. Migración: **V11**, dentro del rango de F1 (V1 a V19).

Rutas de evidencia relativas a `backend/src/main/java/ai/motoria/` (código), `backend/src/main/resources/` (migraciones), `backend/src/test/java/ai/motoria/` (pruebas) y `frontend/` (web).

## 0. Puertas del dueño

- [ ] 0.1 (B) CI completo de la rama (`mvn verify`, typecheck y build de los workspaces, Semgrep, gitleaks, trivy).
- [ ] 0.2 (B) Aplicar V11 en una copia de la base de producción y revisar que los anuncios con `declared_equipment` queden con sus códigos en `vehicle_features` (design D2).
- [ ] 0.3 (B) Prueba en dispositivo: celular (3 columnas, barra inferior fija, teclado numérico de los steppers), tableta (4 columnas) y escritorio de 1024 y 1440 px (panel lateral fijo, 5 y 6 columnas), con modo oscuro, `prefers-reduced-motion` y solo teclado.
- [ ] 0.4 (B) Revisión de los íconos por diseño (que cada uno se reconozca a 24 y a 40 px).
- [ ] 0.5 (B) Revisión de los textos en español e inglés (tono de usted, nombres locales: marchamo, RTV, aros, tiro, cajón).

## 1. Backend: dominio

- [x] 1.1 (A) Catálogo cerrado de 92 características en 9 categorías (design D1, D9 y D12). Evidencia: `listing/domain/VehicleFeature.java`, `listing/domain/VehicleFeatureCategory.java`.
- [x] 1.2 (A) Resolución en orden de catálogo, códigos desconocidos y repetidos, lectura tolerante y límite de extras (design D1 y D4). Evidencia: `listing/domain/VehicleFeatureCatalog.java` (`resolve`, `fromStored`, `checkExtra`, `EXTRA_MAX_LENGTH`).
- [x] 1.3 (A) Ficha técnica y sus catálogos (design D9). Evidencia: `listing/domain/BodyType.java` (`opensCommercialBlock`), `Drivetrain.java`, `VehicleUsage.java` (`isCommercial`), `CargoBodyType.java`, `CabType.java`, `VehicleColor.java`, `InteriorColor.java`, `VehicleOrigin.java`, `TechnicalSpecs.java` (`EMPTY`, `commercialApplies`, `electricApplies`).
- [x] 1.4 (A) Rangos y coherencia (design D10). Evidencia: `listing/domain/ListingEquipmentPolicy.java` (`check`, `applies`, constantes de límites).
- [x] 1.5 (A) Bloque declarado y entidad, sin `declaredEquipment` (design D2 a D5). Evidencia: `listing/domain/DeclaredEquipment.java`, `listing/domain/Listing.java` (columnas nuevas, `updateEquipment`, `getFeatures`, `getTechnicalSpecs`, `updateDeclaredData` sin equipo).
- [x] 1.6 (A) Etiquetas legibles para la IA de redacción (design D8). Evidencia: `listing/domain/EquipmentLabels.java`.

## 2. Backend: API, servicios y migración

- [x] 2.1 (A) Migración V11 con columnas, `CHECK` de catálogos y rangos, copia de los códigos de F1 y valor por defecto de `declared_equipment` (design D2, D3 y D16). Evidencia: `db/migration/V11__listing_vehicle_features.sql`.
- [x] 2.2 (A) Bloque `equipment` en las solicitudes y la respuesta (design D4). Evidencia: `listing/dto/ListingEquipmentRequest.java`, `listing/dto/ListingEquipmentResponse.java`, `listing/dto/CreateListingRequest.java`, `listing/dto/UpdateListingRequest.java`, `listing/dto/ListingResponse.java`, `listing/mapper/ListingMapper.java` (`toEquipmentResponse`).
- [x] 2.3 (A) Resolución y validación antes de tocar la entidad; ausente conserva, presente reemplaza (design D4 y D10). Evidencia: `listing/service/ListingEquipmentResolver.java`, `listing/service/ListingPersistenceService.java` (`resolveEquipment`, `persistListing`, `applyUpdate`).
- [x] 2.4 (A) Saneamiento del texto de extras y nuevo control de largo tras sanear (design D1). Evidencia: `listing/service/ListingService.java` (`sanitize(ListingEquipmentRequest)`).
- [x] 2.5 (A) Códigos de error 400 con detalles (design D4 y D10). Evidencia: `listing/exception/ListingErrorCodes.java` (`LISTING_FEATURE_*`, `LISTING_FEATURES_EXTRA_TOO_LONG`, `LISTING_SPEC_*`) y `common/exception/InvalidRequestException.java` (constructor con `details`).
- [x] 2.6 (A) IA de redacción con etiquetas legibles y ficha técnica, sin extras, marchamo ni RTV (design D8). Evidencia: `common/port/ListingCopyRequest.java` (`features`, `technicalSpecs`), `listing/service/ListingCopyAssistService.java`, `ai/service/ListingCopyService.java` (`userContent`: `equipment` y `technicalSpecs`).

## 3. Frontend

- [x] 3.1 (A) Catálogos, tipos, reglas de aplicación y prioridad de destacados (design D6, D10 y D14). Evidencia: `packages/api/src/equipment.ts` (`VEHICLE_FEATURE_CATALOG`, `VEHICLE_FEATURES`, catálogos de la ficha, `EQUIPMENT_LIMITS`, `FEATURES_EXTRA_MAX_LENGTH`, `ListingEquipment`, `ListingEquipmentRequest`, `commercialApplies`, `electricApplies`, `featureApplies`, `FEATURE_HIGHLIGHT_PRIORITY`, `featureHighlights`), `packages/api/src/types.ts` (`ListingDetail.equipment`, `ListingUpsertRequest.equipment`, sin `EQUIPMENT_CODES` ni `declaredEquipment`) y `packages/api/src/index.ts`.
- [x] 3.2 (A) Íconos SVG propios con `Record` tipados (design D7). Evidencia: `packages/ui/src/icons/Glyph.tsx`, `packages/ui/src/icons/FeatureIcon.tsx` (`FeatureIcon`, `FeatureCategoryIcon`, `DeclaredStatusIcon`), `packages/ui/src/icons/SpecIcon.tsx` (`BodyTypeIcon`, `DrivetrainIcon`, `UsageIcon`, `CargoBodyIcon`, `CabTypeIcon`, `SpecFieldIcon`).
- [x] 3.3 (A) Componentes del paso (design D11 y D15). Evidencia: `packages/ui/src/components/equipment.tsx` (`AnimatedCount`, `Meter`, `FeatureTile`, `TileGrid`, `StatusToggleCard`, `ChoiceChips`, `NumberStepper`, `ColorSwatches`, `EXTERIOR_COLOR_SWATCHES`, `INTERIOR_COLOR_SWATCHES`, `Reveal`) y `packages/ui/src/index.ts`.
- [x] 3.4 (A) Estilos móvil primero, tableta y escritorio, hover, modo oscuro y movimiento reducido (design D11 y D15). Evidencia: `packages/ui/src/styles.css` (bloque «Equipamiento y ficha técnica»: `m-equip*`, `m-tile*`, `m-status-card*`, `m-switch*`, `m-chip*`, `m-stepper-input*`, `m-swatch*`, `m-reveal*`, `m-highlight*`, `m-spec*`, `m-equip-cat*`, `m-status-badge*`).
- [x] 3.5 (A) Paso «Equipamiento» del asistente con react-hook-form y zod, selección rápida y limpieza de lo que no aplica (design D4, D10, D11, D13 y D15). Evidencia: `apps/portal-cliente/src/pages/sell/EquipmentStep.tsx` (`equipmentSchema`, `toRequest`, `sheetScore`, `sheetLevel`), `apps/portal-cliente/src/pages/sell/equipmentPresets.ts` (`QUICK_PICKS`, `foldText`, `bodyTypeFromRegistry`), `apps/portal-cliente/src/pages/sell/wizard.ts` (`SELL_STEPS` con `equipment`), `apps/portal-cliente/src/pages/sell/SellPage.tsx` (`resolveStep`, `EquipmentStep`).
- [x] 3.6 (A) «Datos del anuncio» sin las casillas de equipo y sin mandar `equipment`; «Fotos» vuelve a «Equipamiento» (design D2 y D4). Evidencia: `apps/portal-cliente/src/pages/sell/DeclaredDataStep.tsx`, `apps/portal-cliente/src/pages/sell/PhotosStep.tsx`.
- [x] 3.7 (A) Detalle del anuncio: insignias de marchamo y RTV, «Lo más destacado», ficha técnica y equipamiento por categoría (design D14 y D15). Evidencia: `apps/portal-cliente/src/pages/listing/ListingEquipmentSections.tsx` (`DeclaredStatusBadges`, `EquipmentHighlights`, `TechnicalSheet`, `EquipmentByCategory`) y `apps/portal-cliente/src/pages/ListingDetailPage.tsx`.
- [x] 3.8 (A) Textos en español e inglés con la misma estructura. Evidencia: `packages/i18n/src/locales/es.ts` y `en.ts`: `features.*`, `featureCategories.*`, `specs.*`, `declaredStatus.*`, `sell.steps.equipment`, `sell.equipment.*`, `sell.data.maintenanceTitle`, `sell.data.equipmentNext`, `listing.equipment.*`, `fields.*` de la ficha, `validation.outOfRange` y `errors.LISTING_FEATURE_*`, `errors.LISTING_FEATURES_EXTRA_TOO_LONG`, `errors.LISTING_SPEC_*`; se quitaron `equipment.*`, `fields.declaredEquipment`, `sell.data.equipmentTitle` y `sell.data.equipmentLegend`.
- [x] 3.9 (A) Detalles de error traducidos por código de característica o nombre de campo. Evidencia: `packages/ui/src/components/feedback.tsx` (`useDetailLabel`).
- [x] 3.10 (A) Candado de tipos de i18n por catálogo (design D6): características, categorías, catálogos de la ficha, `declaredStatus.short` contra `DeclaredStatusKind`, `sell.equipment.level` contra `SheetLevel` y `SpecField` como subconjunto de `fields`. Evidencia: `packages/ui/src/i18nCoverage.ts` (`I18N_CATALOG_COVERAGE`).
- [x] 3.11 (A) Backoffice revisado: solo lista resúmenes (`ListingsQueuePage`), no muestra el detalle; sin cambios (design D12).
- [x] 3.12 (A) Kilometraje en la ficha técnica sin campo nuevo (design D9): de solo lectura en el paso, con ícono de odómetro, formato numérico, «No declarado» y enlace «Cambiar en Datos del anuncio»; primer dato de la ficha en el detalle. Evidencia: `packages/ui/src/icons/SpecIcon.tsx` (`SpecField` con `mileage` y su glifo), `apps/portal-cliente/src/pages/sell/EquipmentStep.tsx` (bloque `m-equip__fixed-specs`), `apps/portal-cliente/src/pages/listing/ListingEquipmentSections.tsx` (`TechnicalSheet` con `mileage`), `apps/portal-cliente/src/pages/ListingDetailPage.tsx` y las claves `sell.equipment.changeInData` y `sell.equipment.notDeclared` en es y en.
- [x] 3.13 (A) Correcciones del revisor de i18n:
  - comillas tipográficas en en.ts, textos de la selección rápida y «Toque»;
  - números del rango con `useFormat(...).number` y puntuación por clave (`declaredStatus.badge`);
  - sin claves sin uso (`fuelTransmissionTitle`, `colorsTitle`, `transmissionFromData`, `specs.value.number`);
  - `MECHANICAL` y `OWNER_MANUALS` corregidos en inglés;
  - `SHEET_LEVELS` y `SheetLevel` movidos a `packages/api/src/equipment.ts`.
  Evidencia: `packages/i18n/src/locales/es.ts`, `en.ts`, `EquipmentStep.tsx`, `ListingEquipmentSections.tsx`, `packages/api/src/equipment.ts`.

## 4. Pruebas (escritas, no ejecutadas)

- [x] 4.1 (A) Catálogo: orden, vacío, desconocidos, toggles de tracción retirados, repetidos, lectura tolerante, extras, categorías completas y contiguas, sin «sin choques». Evidencia: `listing/domain/VehicleFeatureCatalogTest.java`.
- [x] 4.2 (A) Reglas comerciales y eléctricas, rangos inclusivos, datos y toggles que no aplican, equipo de frío. Evidencia: `listing/domain/ListingEquipmentPolicyTest.java`.
- [x] 4.3 (A) Sincronía con el portal: códigos, orden, categorías, catálogos de la ficha, límites y largo de extras. Evidencia: `listing/domain/FrontendEquipmentCatalogSyncTest.java`.
- [x] 4.4 (A) Etiquetas legibles. Evidencia: `listing/domain/EquipmentLabelsTest.java`.
- [x] 4.5 (A) Entidad: nada declarado al crear, orden de catálogo, `null` como no declarado, reemplazo completo. Evidencia: `listing/domain/ListingTest.java` (`newListingShouldHaveNothingDeclaredInTheEquipmentBlock`, `updateEquipmentShouldStoreFeaturesInCatalogOrderAndKeepNullAsNotDeclared`, `updateEquipmentShouldReplaceTheWholeBlock`).
- [x] 4.6 (A) Resolución de la solicitud: todos los catálogos, vacíos, valores y códigos desconocidos, cajón en sedán, autonomía de híbrido enchufable. Evidencia: `listing/service/ListingEquipmentResolverTest.java`.
- [x] 4.7 (A) Actualización: bloque ausente conserva, presente reemplaza, inválido no toca el anuncio. Evidencia: `listing/service/ListingPersistenceServiceEquipmentTest.java`.
- [x] 4.8 (A) Saneamiento: extras saneados, largo tras sanear, bloque ausente. Evidencia: `listing/service/ListingServiceTest.java` (`createShouldSanitizeInputAndDelegateToPersistenceService`, `createShouldRejectExtraTextLongerThanTheLimitAfterSanitizing`, `updateShouldKeepAnAbsentEquipmentBlockAsNull`).
- [x] 4.9 (A) Respuesta: orden de catálogo, ficha, `commercialApplies` y `electricApplies`. Evidencia: `listing/mapper/ListingMapperEquipmentTest.java`.
- [x] 4.10 (A) REST: extras de más de 500 y números fuera de rango (400 `VALIDATION_ERROR` con el campo), código desconocido (400 `LISTING_FEATURE_UNKNOWN` con detalles), respuesta con `equipment`. Evidencia: `listing/rest/ListingResourceTest.java` (`createShouldRejectExtraEquipmentTextLongerThan500`, `createShouldRejectTechnicalSheetNumbersOutOfRange`, `updateShouldReturnBadRequestForUnknownFeatureCode`, `getByIdShouldReturnTheDeclaredEquipment`).
- [x] 4.11 (A) Convención de migraciones: versiones únicas, V11 con sus columnas, sin borrar columnas ni tocar la auditoría. Evidencia: `common/persistence/MigrationVersionsTest.java`.
- [ ] 4.12 (A) Prueba de integración de V11 contra PostgreSQL (copia de `declared_equipment` y `CHECK`): pendiente; el proyecto aún no tiene pruebas con base de datos (las pruebas desactivan Hibernate y Flyway).
- [ ] 4.13 (A) Pruebas de componentes del portal (baldosas, teclado, tarjetas de estado): pendiente; el frontend aún no tiene pruebas. La cobertura de íconos y textos la da el typecheck (3.2 y 3.10).

## 5. Fuera de este cambio

- Filtros de búsqueda por característica o ficha técnica.
- Verificación del marchamo y la RTV con fuentes oficiales.
- Sugerencias de equipamiento por IA.
- «Sin choques» como afirmación del vendedor.
- Prellenado de la ficha desde el registro.
- Vista de detalle del anuncio en el backoffice.
