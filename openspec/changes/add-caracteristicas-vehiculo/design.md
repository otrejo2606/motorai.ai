# Design

## D1. Catálogo cerrado en el backend

`VehicleFeature` (paquete `listing.domain`) es un enum con su `VehicleFeatureCategory`. Los códigos van en inglés y en mayúsculas, como `Fuel`, `Transmission` y `Province`. El orden de declaración es el orden estable de la respuesta y del portal; cada categoría es un bloque contiguo (lo comprueba `VehicleFeatureCatalogTest`).

92 códigos en 9 categorías:

| Categoría | Códigos |
| --- | --- |
| `COMFORT` | 22: aire acondicionado, climatizador automático y bizona, vidrios, espejos y espejos abatibles eléctricos, cierre central, entrada sin llave, arranque por botón y remoto, control crucero, volante multifunción y ajustable, asientos eléctricos, con calefacción, ventilados y con memoria, cuero, techo solar, techo panorámico, compuerta eléctrica, cortinas parasol |
| `TECHNOLOGY` | 13: radio, pantalla táctil, Apple CarPlay, Android Auto, Bluetooth, USB, GPS, sonido premium, cargador inalámbrico, tablero digital, head-up display, wifi, pantallas traseras |
| `SAFETY` | 11: bolsas frontales, laterales y de cortina, ABS, control de estabilidad y de tracción, arranque en pendiente, alarma, inmovilizador, ISOFIX, presión de llantas |
| `DRIVER_ASSISTANCE` | 14: cámara de retroceso y 360, sensores traseros y delanteros, punto ciego, alerta y asistente de carril, frenado autónomo, tráfico cruzado, estacionamiento automático, crucero adaptativo, luces altas automáticas, sensor de lluvia, luces automáticas |
| `EXTERIOR` | 12: aros de lujo, LED, xenón, neblineros, polarizado, rieles de techo, estribos, tiro, protector y tapa de cajón, spoiler, llanta de repuesto |
| `MECHANICAL` | 6: bloqueo de diferencial, modos de manejo, cambios al volante, suspensión deportiva, turbo, dirección asistida |
| `COMMERCIAL` | 5: equipo de frío funcionando, rampa o plataforma hidráulica, tacógrafo, lona, pintura lista para rotular |
| `ELECTRIC` | 3: carga rápida DC, cargador doméstico incluido, batería con garantía |
| `HISTORY` | 6: único dueño, mantenimiento en agencia, garantía de fábrica, dos llaves, manuales, factura de compra |

Lo que no está en el catálogo va en **Extras** (`featuresExtra`, texto libre de hasta 500 caracteres, saneado como el resto del texto del anuncio).

Retirar un código no rompe anuncios viejos: `VehicleFeatureCatalog.fromStored` ignora al leer los códigos que ya no existen.

## D2. Una sola fuente de equipamiento: `declaredEquipment` se retira

F1 guardaba `declared_equipment` (jsonb, V6) como lista de textos libres; el portal solo ofrecía 12 códigos fijos (`EQUIPMENT_CODES`). Mantener las dos fuentes obligaría a decidir cuál manda en el detalle, en la IA de redacción y en futuras búsquedas. Se decidió **reemplazarla**:

- V11 copia a `vehicle_features` los 12 códigos de F1 que tienen equivalente (`ABS` pasa a `ABS_BRAKES`, `AIRBAGS` a `FRONT_AIRBAGS`, `BACKUP_CAMERA` a `REAR_CAMERA`, `LEATHER_SEATS` a `LEATHER_UPHOLSTERY`, `NAVIGATION` a `GPS_NAVIGATION`; los demás conservan el código). Los textos que no son códigos del portal no se copian (el portal nunca los generó).
- `Listing` deja de mapear `declared_equipment`; la columna queda en la tabla como histórico, con valor por defecto `'[]'` para que los INSERT de Hibernate no la necesiten. No se borra (V11 no destruye datos).
- `declaredEquipment` desaparece de `CreateListingRequest`, `UpdateListingRequest`, `ListingResponse`, `ListingCopyRequest` y de los tipos del portal; `EQUIPMENT_CODES` y las claves `equipment.*` del portal se eliminan.
- Jackson ignora propiedades desconocidas por defecto en Quarkus, así que un cliente viejo que aún mande `declaredEquipment` no falla; el valor simplemente no se guarda.

## D3. Almacenamiento en el propio anuncio

Las columnas viven en `listing.listing` y no en una tabla hija: son datos 1 a 1 del anuncio, se leen siempre con él, siguen sus reglas de edición y `listing.listing` ya tiene `created_at`, `created_by`, `updated_at` y `updated_by`. El repositorio no usa RLS ni `COMMENT ON` (V1 a V10); se siguen sus convenciones: comentarios SQL, `CHECK` para catálogos y rangos (como V10) y nombres explícitos.

- `vehicle_features jsonb NOT NULL DEFAULT '[]'` con `CHECK (jsonb_typeof(...) = 'array')`. **Desvío del encargo** (pedía `text[]` como ejemplo): se usa `jsonb` como `declared_equipment` de V6, con el mismo mapeo `@JdbcTypeCode(SqlTypes.JSON)` que ya funciona en el repositorio; `text[]` necesitaría un mapeo de arreglo que el proyecto no tiene probado.
- Los códigos no se validan en la base (el catálogo vive en el código; agregar un código no exige migración). Sí se validan los catálogos de opción única y los rangos numéricos.
- `vehicle_usage` y `vehicle_origin` llevan prefijo para no usar `USAGE` ni `ORIGIN` como nombre de columna.
- La coherencia entre columnas (bloque comercial, bloque eléctrico, toggles dependientes) es regla de la aplicación (D10), no de la base.

## D4. Contrato: bloque `equipment` anidado y completo

**Desvío del encargo** (pedía campos planos `features`, `featuresExtra`, `taxPaid`, `inspectionCurrent`): con la ficha técnica son 19 campos que viajan juntos, y el paso «Datos del anuncio» guarda con el mismo `PUT` sin conocerlos. Por eso:

- `CreateListingRequest` y `UpdateListingRequest` llevan `equipment` (`ListingEquipmentRequest`, `@Valid`).
- **Ausente** (`null`): se conserva lo guardado. «Datos del anuncio» no lo manda y no borra el equipamiento.
- **Presente**: reemplaza el bloque entero. Dentro, `null` es «no declarado».
- `ListingResponse.equipment` (`ListingEquipmentResponse`) devuelve el bloque, las características en orden de catálogo y `commercialApplies` y `electricApplies` para el portal. Es público.
- Los códigos y valores de opción única llegan como `String` y se resuelven en `ListingEquipmentResolver`: un valor desconocido da un 400 con código estable y los campos o códigos en `details`, en lugar del error genérico de Jackson.
- El bloque se resuelve y valida **antes** de modificar la entidad: un bloque inválido deja el anuncio intacto.
- Se edita solo en `DRAFT`, como el resto (`Listing.isEditable`).

## D5. `null` = no declarado; marchamo y RTV declarados, no verificados

`taxPaid` e `inspectionCurrent` son `Boolean` anulables. El portal los muestra con tres estados (al día, no al día, no declarado) y con la leyenda «declarado por usted» (venta) o «declarado por el vendedor» (detalle). Motoria no los verifica: la consulta del marchamo o de la RTV en fuentes oficiales queda fuera (D12).

El encargo pedía la nota «declarado por ti»; el portal trata al usuario de usted en todos sus textos, así que se usó «Declarado por usted».

## D6. Sincronía entre el backend y el portal

El portal tiene su copia de los catálogos en `frontend/packages/api/src/equipment.ts` (`VEHICLE_FEATURE_CATALOG`, `VEHICLE_FEATURE_CATEGORIES`, `BODY_TYPES`, `DRIVETRAINS`, `VEHICLE_USAGES`, `CARGO_BODY_TYPES`, `CAB_TYPES`, `EXTERIOR_COLORS`, `INTERIOR_COLORS`, `VEHICLE_ORIGINS`, `EQUIPMENT_LIMITS`, `FEATURES_EXTRA_MAX_LENGTH`). Tres candados:

1. **Backend contra portal**: `FrontendEquipmentCatalogSyncTest` lee `equipment.ts` desde el repositorio y compara códigos, orden, categorías y límites con los enums y con `ListingEquipmentPolicy`. Se salta solo si el frontend no está en el árbol.
2. **Íconos**: `Record<VehicleFeature, ReactNode>` (y los de categorías, carrocería, tracción, uso, cajón y cabina). Un código sin ícono no pasa el typecheck.
3. **Textos**: `packages/ui/src/i18nCoverage.ts` exige que las claves `features.*`, `featureCategories.*` y `specs.*.*` de `es.ts` sean exactamente los códigos; `en.ts` ya está atado a `es.ts` por `Messages`.

## D7. Íconos SVG propios, sin dependencias

`Glyph` (24x24, trazo `currentColor`, `aria-hidden`, `focusable="false"`) y un glifo distinto por característica, por categoría, por valor de carrocería, tracción, uso, cajón y cabina, por dato de la ficha y para marchamo y RTV. Las variantes cercanas comparten base pero se distinguen (sensores delanteros y traseros por la dirección de las ondas; bolsas frontales, laterales y de cortina por su posición; tracción con las ruedas motrices rellenas). El texto visible al lado nombra siempre la característica. Los `d` de los paths no llevan escapes.

## D8. IA de redacción

`ListingCopyRequest` cambia `declaredEquipment` por `features` (etiquetas legibles) y `technicalSpecs` (pares legibles). `EquipmentLabels` arma la etiqueta en inglés a partir del código (minúsculas, sin guiones bajos, con nombres fijos para siglas como «ABS brakes» o «4x4 with low range»): el modelo recibe un nombre legible y escribe en el idioma pedido, sin duplicar en Java los textos del portal. Los extras (texto libre), el marchamo y la RTV no se envían: no son verificables y el texto libre aumenta el riesgo de inyección. La versión del prompt (`listing-copy-v1`) no cambia: el prompt ya trata `seller` como datos.

## D9. Ficha técnica

`TechnicalSpecs` (record) agrupa los 15 datos; `Listing.getTechnicalSpecs()` lo arma desde columnas propias. Combustible (`Listing.fuel`, del registro), transmisión y kilometraje (`Listing.transmission` y `Listing.mileage`, de «Datos del anuncio») **no se duplican**: no hay campo nuevo ni cambio en V11 ni en el contrato (`ListingDetail.mileage` ya existe). El paso de equipamiento los muestra en la misma sección como datos de solo lectura, con ícono propio (odómetro para el kilometraje, `SpecFieldIcon field="mileage"`), el valor formateado con `useFormat(...).number` y la unidad desde i18n (`specs.value.km`), «No declarado» si falta, y para transmisión y kilometraje el enlace «Cambiar en Datos del anuncio». El detalle del anuncio pone el kilometraje primero en la grilla de la ficha técnica.

Los toggles `FOUR_WHEEL_DRIVE`, `ALL_WHEEL_DRIVE` y `LOW_RANGE` se quitaron del catálogo: la tracción es `Drivetrain` (`FWD`, `RWD`, `AWD`, `FOUR_WD`, `FOUR_WD_NO_LOW`). `DIFFERENTIAL_LOCK` sigue como toggle.

Las cifras del registro (puertas, cilindrada, color) siguen en «Datos verificados»; la ficha declarada no se prellena desde ellas (D12).

## D10. Validación y coherencia

`ListingEquipmentPolicy` (límites inclusivos, los mismos de bean validation y del portal):

| Dato | Rango |
| --- | --- |
| `cargoCapacityKg` | 1 a 60000 |
| `axles` | 2 a 5 |
| `doors` | 2 a 5 |
| `seats` | 1 a 60 |
| `engineDisplacementCc` | 50 a 16000 |
| `cylinders` | 1 a 16 |
| `electricRangeKm` | 1 a 1500 |

Coherencia:

- El **bloque comercial** aplica si `usage` es comercial (todo menos `PRIVATE`) o `bodyType` es `PICKUP`, `TRUCK`, `VAN` o `MICROBUS`.
- El **bloque eléctrico** aplica si `fuel` es `ELECTRIC` o `PLUG_IN_HYBRID`. El combustible viene del registro; si no se conoce, no aplica.
- `REFRIGERATION_UNIT_WORKING` exige además `cargoBodyType = REFRIGERATED`.

Lo que no aplica se **rechaza con 400** (`LISTING_SPEC_NOT_APPLICABLE` con los campos, `LISTING_FEATURE_NOT_APPLICABLE` con los códigos). No se limpia en silencio porque el vendedor perdería datos sin saberlo. El portal oculta esos campos y los limpia al enviar (`toRequest` de `EquipmentStep`), así que en el uso normal el 400 no aparece.

## D11. Experiencia del paso de equipamiento

- **Encabezado** con contador vivo y animado («18 características declaradas»), barra suave y nivel de la ficha (por empezar, básica, buena, muy completa, excelente). El puntaje suma características, datos de la ficha y estado declarado, con tope en 40.
- **Marchamo y RTV**: tarjetas grandes con ícono, interruptor (`role="switch"`), color de éxito al activar, rojo si se declara «no al día», borde punteado y «sin declarar» cuando es `null`, y «Quitar declaración» para volver a `null`.
- **Ficha técnica** antes del catálogo: chips grandes con silueta para carrocería, esquema de chasis para tracción, ícono para uso, cajón (refrigerado con copo y caja, volteo inclinado, plataforma, cisterna) y cabina; steppers de 44 px para puertas, asientos, ejes y cilindros; campos con unidad para cc, kg y km; colores como muestras con nombre. Pulsar la opción elegida la quita.
- **Bloques comercial y eléctrico** con transición suave (`Reveal`), solo cuando aplican.
- **Catálogo**: navegación por categorías con ícono y conteo, buscador instantáneo que filtra en todas las categorías (sin tildes ni mayúsculas) y baldosas con ícono grande, etiqueta y check. Al activarla se rellena con el color de marca y el ícono rebota (`m-pop`). `aria-pressed`, foco visible del sistema.
- **Extras** con contador de caracteres (aviso al 90 %).
- `prefers-reduced-motion` apaga animaciones y transiciones; el modo oscuro llega por los tokens de `styles.css` (los nuevos se derivan de ellos con `color-mix`). Los colores de las muestras son datos (el color del vehículo), no tokens.

## D12. Fuera de alcance

- Filtros de búsqueda por característica o por ficha técnica.
- Verificación del marchamo y de la RTV con fuentes oficiales (Credid, RTV, INS).
- Características o ficha sugeridas por IA (la selección rápida de D13 no usa IA).
- La afirmación «sin choques»: es riesgosa como declaración y no se ofrece (lo comprueba `VehicleFeatureCatalogTest`).
- Prellenar la ficha con los atributos del registro (`DOORS`, `DISPLACEMENT_CC`, `COLOR`).
- Backoffice: hoy solo lista resúmenes de anuncios, no muestra el detalle; cuando lo haga, puede reutilizar `ListingEquipmentSections`.

## D13. Selección rápida por carrocería

`QUICK_PICKS` (portal, `equipmentPresets.ts`) tiene lo típico de 12 carrocerías. Se ofrece si el vendedor ya eligió `bodyType` o, si no, si el estilo del registro (`STYLE`) permite deducirla (`bodyTypeFromRegistry`, solo para el atajo; nunca se guarda). Al aplicarla se marcan las que aplican y no estaban, con borde punteado y la etiqueta «Sugerida»; el vendedor confirma todas, quita todas o toca una para quitarla. Sin carrocería conocida (o moto, u «otra») no aparece. No usa IA.

## D14. «Lo más destacado» y detalle del anuncio

`FEATURE_HIGHLIGHT_PRIORITY` (en `equipment.ts`) es un orden fijo de lo que más pesa en la compra (historial y garantía, asistencias avanzadas, confort premium, conectividad…). `featureHighlights` toma las 6 primeras declaradas en ese orden y completa con el resto en orden de catálogo. El detalle muestra:

- insignias de marchamo y RTV («al día», «no al día», «no declarado») con la leyenda «Declarado por el vendedor»;
- «Lo más destacado» en baldosas grandes;
- la ficha técnica en grilla de datos clave con ícono, etiqueta y valor, incluidos combustible y transmisión, y el bloque comercial si aplica;
- el equipamiento por categoría en `<details>` (colapsable sin JavaScript; las tres primeras abiertas) y los extras.

## D15. Layout responsivo

Un solo componente (`EquipmentStep`) y el layout por CSS (`m-equip*` en `styles.css`), sin duplicar lógica:

- **Celular (menos de 640 px)**: una columna, baldosas en 3 columnas, navegación de categorías como chips desplazables y **barra inferior fija** (`position: sticky; bottom: 0`) con el contador y «Guardar y continuar».
- **De 640 a 1023 px**: una columna, 4 columnas de baldosas, marchamo y RTV lado a lado.
- **Desde 1024 px**: dos columnas. A la izquierda, un panel de 320 a 340 px con `position: sticky; top: 16px` (nunca `100vh`) con el contador, la barra, el nivel, las tarjetas de marchamo y RTV, la navegación vertical de categorías (la activa resaltada con `aria-current`) y los botones. A la derecha, la ficha técnica y el catálogo con buscador arriba, baldosas de 5 columnas (6 desde 1280 px), al menos 120 px de alto e ícono de 40 px, y los extras al final. La barra inferior se oculta. Todo dentro de `--m-max-width`.
- **Teclado**: todo es botón nativo (Tab, Espacio y Enter). En la grilla de baldosas las flechas recorren (izquierda y derecha), saltan una fila (arriba y abajo) y van al inicio o al fin (`TileGrid`, que mide las columnas en pantalla).
- **Mouse**: elevación sutil al pasar (`@media (hover: hover)`), y `title` nativo en las etiquetas largas.
- **Detalle**: «Lo más destacado» en 2, 3 y 6 columnas; ficha técnica en 2, 3 y 4; equipamiento por categoría en 1, 2 y 3.

## D16. Migración V11

`V11__listing_vehicle_features.sql`, en el rango de F1 (V1 a V19). V10 es la última de `master` (`add-captura-guiada-fotos`); F2 usa V20 a V39. Revisado el 2026-11-27: ninguna rama remota ni worktree de `D:/motor.ai` tiene V11. `D:/build/oci-envio/ramas.conf` solo registra ramas de OMNIA y NEXUS, así que no se agregó esta rama ahí.
