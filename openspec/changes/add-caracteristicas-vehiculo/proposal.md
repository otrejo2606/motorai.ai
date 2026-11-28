# Equipamiento, ficha técnica, marchamo y RTV declarados por el vendedor

## Why

En F1 el vendedor marca el «equipo» con 12 casillas de texto libre (`declaredEquipment`, sin íconos) y no hay dónde decir si el marchamo y la RTV están al día, ni datos básicos de la ficha (carrocería, tracción, puertas, color…). El comprador ve una lista corta de textos y no puede comparar anuncios.

El dueño pidió (2026-11-27):

- que el vendedor declare **todas las características posibles**, cada una con **un ícono visible** y como interruptor;
- dos interruptores de estado: **marchamo al día** y **RTV al día**, declarados por el vendedor;
- una **ficha técnica** de opción única y numérica (carrocería, tracción, uso, bloque comercial, puertas, asientos, colores, cilindrada, cilindros, origen, autonomía eléctrica), sin duplicar combustible ni transmisión;
- una categoría **Historial y documentos** (sin «sin choques»);
- una sola fuente de equipamiento: lo nuevo reemplaza a `declaredEquipment`;
- un diseño «wow», móvil primero y con diseño propio de escritorio, en español e inglés.

Implementa el requirement «Prellenado y datos declarados» de `publicacion-anuncios` (define-plataforma-motoria) en lo que toca a «equipo» y «estado declarado».

## What Changes

- **Catálogo cerrado** `VehicleFeature` (92 códigos) en 9 categorías (`VehicleFeatureCategory`): Confort, Tecnología, Seguridad, Asistencia a la conducción, Exterior, Mecánica, Comercial, Eléctrico, Historial y documentos. Más **Extras** en texto libre (máx. 500).
- **Estado declarado**: `taxPaid` (marchamo) e `inspectionCurrent` (RTV), `null` = no declarado. Siempre se rotulan «declarado por el vendedor»; Motoria no los verifica.
- **Ficha técnica** (`TechnicalSpecs`): `bodyType`, `drivetrain`, `usage`, bloque comercial (`cargoBodyType`, `cargoCapacityKg`, `axles`, `cabType`), `doors`, `seats`, `exteriorColor`, `interiorColor`, `engineDisplacementCc`, `cylinders`, `origin` y, para eléctricos e híbridos enchufables, `electricRangeKm`. Los toggles de 4x4, AWD y reductora salen del catálogo: la tracción es de opción única.
- **API**: bloque anidado `equipment` en `POST /listings` y `PUT /listings/{id}` (ausente = se conserva; presente = reemplaza todo) y en `ListingDetail`. Errores 400 con código estable: `LISTING_FEATURE_UNKNOWN`, `LISTING_FEATURE_DUPLICATED`, `LISTING_FEATURE_NOT_APPLICABLE`, `LISTING_FEATURES_EXTRA_TOO_LONG`, `LISTING_SPEC_VALUE_UNKNOWN`, `LISTING_SPEC_OUT_OF_RANGE`, `LISTING_SPEC_NOT_APPLICABLE`, además de `VALIDATION_ERROR` de los límites de bean validation.
- **`declaredEquipment` se retira** de la API, de la entidad y del puerto de la IA de redacción; V11 copia sus 12 códigos al catálogo nuevo y deja la columna como histórico.
- **IA de redacción** (`ListingCopyRequest`): recibe las etiquetas legibles del equipamiento y la ficha técnica; no recibe los extras, el marchamo ni la RTV.
- **Migración V11** (`V11__listing_vehicle_features.sql`), en el rango de F1.
- **Portal**: paso nuevo «Equipamiento» después de «Datos del anuncio» (contador animado y barra, tarjetas de marchamo y RTV con tres estados, ficha técnica con chips de ícono, steppers y muestras de color, bloques comercial y eléctrico que aparecen solo cuando aplican, catálogo en baldosas con búsqueda, navegación por categorías y selección rápida por carrocería) y secciones nuevas en el detalle del anuncio («Lo más destacado», ficha técnica, equipamiento por categoría e insignias de marchamo y RTV).
- **`@motoria/ui`**: íconos SVG propios (`FeatureIcon`, `FeatureCategoryIcon`, `DeclaredStatusIcon`, `BodyTypeIcon`, `DrivetrainIcon`, `UsageIcon`, `CargoBodyIcon`, `CabTypeIcon`, `SpecFieldIcon`) y componentes (`FeatureTile`, `TileGrid`, `StatusToggleCard`, `ChoiceChips`, `NumberStepper`, `ColorSwatches`, `AnimatedCount`, `Meter`, `Reveal`), sin dependencias nuevas.
- **Fuera de este cambio**: filtros de búsqueda por característica, verificación del marchamo y de la RTV con fuentes oficiales, características sugeridas por IA, la afirmación «sin choques», el prellenado desde el registro y el backoffice (no tiene vista de detalle del anuncio).

## Impact

- Specs: delta de `publicacion-anuncios`.
- Backend: `listing/domain` (enums nuevos, `TechnicalSpecs`, `DeclaredEquipment`, `VehicleFeatureCatalog`, `ListingEquipmentPolicy`, `EquipmentLabels`, `Listing`), `listing/dto` (`ListingEquipmentRequest`, `ListingEquipmentResponse`, `CreateListingRequest`, `UpdateListingRequest`, `ListingResponse`), `listing/mapper/ListingMapper`, `listing/service` (`ListingService`, `ListingPersistenceService`, `ListingEquipmentResolver`, `ListingCopyAssistService`), `listing/exception/ListingErrorCodes`, `common/exception/InvalidRequestException` (constructor con detalles), `common/port/ListingCopyRequest` y `ai/service/ListingCopyService`.
- **Contrato que cambia**: `declaredEquipment` desaparece de las solicitudes y de la respuesta; aparece `equipment`. El único cliente es el portal, que se actualiza en la misma rama.
- Frontend: `@motoria/api` (`equipment.ts`, `types.ts`), `@motoria/ui` (íconos, componentes, estilos, `useDetailLabel`), `@motoria/i18n` (es y en) y el portal (`EquipmentStep`, `equipmentPresets`, `wizard`, `SellPage`, `DeclaredDataStep`, `PhotosStep`, `ListingDetailPage`, `listing/ListingEquipmentSections`).
- Sin variables de entorno nuevas, sin cambios en RabbitMQ ni en el backoffice.
