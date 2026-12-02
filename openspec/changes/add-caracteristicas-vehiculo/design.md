# Design

## D1. Catálogo cerrado en el backend

`VehicleFeature` (paquete `listing.domain`) es un enum con su `VehicleFeatureCategory`. Los códigos van en inglés y en mayúsculas, como `Fuel`, `Transmission` y `Province`. El orden de declaración es el orden estable de la respuesta y del portal; cada categoría es un bloque contiguo (lo comprueba `VehicleFeatureCatalogTest`).

129 códigos en 10 categorías (eran 92 en 9 hasta D25, que agregó `ACCESSORIES` con 33 códigos nuevos y 4 movidos desde `EXTERIOR`; eran 125 hasta `add-busqueda-dinamica`, que agregó desempañador trasero, computadora de viaje, control de descenso y tarjeta de pesos y dimensiones al día; ver su design D7):

| Categoría | Códigos |
| --- | --- |
| `COMFORT` | 23: aire acondicionado, climatizador automático y bizona, vidrios, espejos y espejos abatibles eléctricos, cierre central, entrada sin llave, arranque por botón y remoto, control crucero, volante multifunción y ajustable, asientos eléctricos, con calefacción, ventilados y con memoria, cuero, techo solar, techo panorámico, compuerta eléctrica, cortinas parasol, desempañador trasero |
| `TECHNOLOGY` | 14: radio, pantalla táctil, Apple CarPlay, Android Auto, Bluetooth, USB, GPS, sonido premium, cargador inalámbrico, tablero digital, head-up display, wifi, pantallas traseras, computadora de viaje |
| `SAFETY` | 12: bolsas frontales, laterales y de cortina, ABS, control de estabilidad y de tracción, arranque en pendiente, control de descenso, alarma, inmovilizador, ISOFIX, presión de llantas |
| `DRIVER_ASSISTANCE` | 14: cámara de retroceso y 360, sensores traseros y delanteros, punto ciego, alerta y asistente de carril, frenado autónomo, tráfico cruzado, estacionamiento automático, crucero adaptativo, luces altas automáticas, sensor de lluvia, luces automáticas |
| `EXTERIOR` | 8: aros de lujo, LED, xenón, neblineros, polarizado, rieles de techo, spoiler, llanta de repuesto (estribos, tiro, protector y tapa de cajón pasaron a `ACCESSORIES`, D25) |
| `MECHANICAL` | 6: bloqueo de diferencial, modos de manejo, cambios al volante, suspensión deportiva, turbo, dirección asistida |
| `COMMERCIAL` | 5: equipo de frío funcionando, rampa o plataforma hidráulica, tacógrafo, lona, pintura lista para rotular |
| `ELECTRIC` | 3: carga rápida DC, cargador doméstico incluido, batería con garantía |
| `ACCESSORIES` | 37: extras y accesorios instalados (todoterreno, sonido, estética y desempeño, seguridad y otros); detalle en D25 |
| `HISTORY` | 7: único dueño, mantenimiento en agencia, garantía de fábrica, dos llaves, manuales, factura de compra, tarjeta de pesos y dimensiones al día (solo con el bloque comercial, como los accesorios del cajón) |

Lo que no está en el catálogo va en **Otros extras** (antes «Extras») (`featuresExtra`, texto libre de hasta 500 caracteres, saneado como el resto del texto del anuncio).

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
- **Marchamo y RTV**: tarjetas grandes con ícono, interruptor (`role="switch"`), color de éxito al activar, rojo si se declara «no al día», borde punteado y «sin declarar» cuando es `null`, y «Quitar declaración» para volver a `null`. *Reemplazado por D20: selector de tres opciones.*
- **Ficha técnica** antes del catálogo: chips grandes con silueta para carrocería, esquema de chasis para tracción, ícono para uso, cajón (refrigerado con copo y caja, volteo inclinado, plataforma, cisterna) y cabina; steppers de 44 px para puertas, asientos, ejes y cilindros; campos con unidad para cc, kg y km; colores como muestras con nombre. Pulsar la opción elegida la quita.
- **Bloques comercial y eléctrico** con transición suave (`Reveal`), solo cuando aplican.
- **Catálogo**: navegación por categorías con ícono y conteo, buscador instantáneo que filtra en todas las categorías (sin tildes ni mayúsculas) y baldosas con ícono grande, etiqueta y check. Al activarla se rellena con el color de marca y el ícono rebota (`m-pop`). `aria-pressed`, foco visible del sistema. *La navegación por categorías pasa a pestañas y la búsqueda agrupa por categoría (D19).*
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
- el equipamiento por categoría en `<details>` (colapsable sin JavaScript; las tres primeras abiertas) y los extras. *Apertura por ancho de pantalla en D24.*

## D15. Layout responsivo

Un solo componente (`EquipmentStep`) y el layout por CSS (`m-equip*` en `styles.css`), sin duplicar lógica:

- **Celular (menos de 640 px)**: una columna, baldosas en 3 columnas, navegación de categorías como chips desplazables y **barra inferior fija** (`position: sticky; bottom: 0`) con el contador y «Guardar y continuar». *Reemplazado por D17 a D19: sin barra inferior; pestañas desplazables.*
- **De 640 a 1023 px**: una columna, 4 columnas de baldosas, marchamo y RTV lado a lado.
- **Desde 1024 px**: dos columnas. A la izquierda, un panel de 320 a 340 px con `position: sticky; top: 16px` (nunca `100vh`) con el contador, la barra, el nivel, las tarjetas de marchamo y RTV, la navegación vertical de categorías (la activa resaltada con `aria-current`) y los botones. A la derecha, la ficha técnica y el catálogo con buscador arriba, baldosas de 5 columnas (6 desde 1280 px), al menos 120 px de alto e ícono de 40 px, y los extras al final. La barra inferior se oculta. Todo dentro de `--m-max-width`. *Desde D18 el panel solo tiene el avance, marchamo, RTV y la aclaración legal; las categorías van en pestañas sobre las baldosas.*
- **Teclado**: todo es botón nativo (Tab, Espacio y Enter). En la grilla de baldosas las flechas recorren (izquierda y derecha), saltan una fila (arriba y abajo) y van al inicio o al fin (`TileGrid`, que mide las columnas en pantalla).
- **Mouse**: elevación sutil al pasar (`@media (hover: hover)`), y `title` nativo en las etiquetas largas.
- **Detalle**: «Lo más destacado» en 2, 3 y 6 columnas; ficha técnica en 2, 3 y 4; equipamiento por categoría en 1, 2 y 3.

## D16. Migración V11

`V11__listing_vehicle_features.sql`, en el rango de F1 (V1 a V19). V10 es la última de `master` (`add-captura-guiada-fotos`); F2 usa V20 a V39. Revisado el 2026-11-27: ninguna rama remota ni worktree de `D:/motor.ai` tiene V11. `D:/build/oci-envio/ramas.conf` solo registra ramas de OMNIA y NEXUS, así que no se agregó esta rama ahí.

---

Pulido de UX pedido por el dueño el 2026-11-28 (segundo commit de la rama). D17 a D24 son solo frontend: no cambian el contrato, el backend ni la migración. El mismo commit lleva D25 (catálogo de extras), que sí toca el backend (`VehicleFeature`, `VehicleFeatureCategory`, `ListingEquipmentPolicy`, `EquipmentLabels`) y el orden de `features` en la respuesta, sin migración. Donde estas decisiones contradicen D11, D14 o D15, mandan estas.

## D17. Indicador de pasos clicable y único

- El `Stepper` de `@motoria/ui` es **el único indicador de progreso** del asistente y la navegación del paso «Equipamiento»: `nav` con `aria-label` («Pasos para vender su vehículo»), lista ordenada y, con `onSelect`, cada paso es un botón nativo (Tab y Enter) con `aria-current="step"` en el actual. El medidor del panel de equipamiento (D18) no es de pasos: es el avance de la ficha.
- **Reglas** (`stepBlock` en `wizard.ts`): se puede abrir cualquier paso ya visitado y el siguiente del actual, si cumple sus requisitos (vehículo creado por la placa para todo menos «Placa»; borrador del anuncio para «Equipamiento», «Fotos», «Registro Nacional» y «Enviar», las mismas condiciones de `resolveStep`). Los demás quedan **enfocables** con `aria-disabled="true"`, la razón en `title` (tooltip) y en un texto oculto unido por `aria-describedby` (`sell.stepper.blocked.needsVehicle`, `needsDraft` y `notReached`).
- **Pasos visitados**: el más avanzado del flujo se guarda en `sessionStorage` (`motoria.sell.furthest.` más el `listingId` o el `vehicleId`) dentro de `try/catch`, con copia en memoria si el navegador no deja. No es estado de negocio: solo decide qué pasos se abren.
- **Guarda de salida** (`LeaveGuard`, registrada con `WizardProps.registerLeaveGuard`): el paso actual puede registrar una función que corre antes de cambiar de paso por el indicador. «Equipamiento» la usa para validar con zod y hacer el mismo `PUT /listings/{id}` con el bloque `equipment` que hacía «Guardar y continuar». Si la validación o el guardado fallan, **no se navega**: arriba del paso aparece el error del backend (`ErrorAlert`) o «Revise los campos marcados antes de cambiar de paso». Mientras guarda, el indicador queda `aria-busy` y no responde, y un `role="status"` oculto anuncia «Guardando antes de cambiar de paso…». Si el anuncio no se puede editar o le faltan datos, no hay nada que guardar y se sale sin más. Los enlaces «Cambiar en Datos del anuncio» del paso pasan por la misma guarda.
- **Los demás pasos no cambian**: conservan sus botones; reciben `registerLeaveGuard` y no lo usan.
- **Celular**: la lista se desplaza en horizontal (`overflow-x: auto`, `scroll-snap`), cada paso mide al menos 44 × 44 px, solo el actual muestra su nombre (los otros lo tienen oculto a la vista pero no a los lectores de pantalla, para que cada botón tenga nombre accesible) y el actual se lleva a la vista con `scrollIntoView` si existe.
- **Número de pasos**: el asistente tiene 9 pasos (`SELL_STEPS`: placa, datos, equipamiento, fotos, Registro Nacional, informe registral, revisión del informe, ficha del vehículo y enviar); el pedido hablaba de «paso 4 de 6». No se cambió el orden ni la cantidad de pasos: si se agrupan los de contingencia del registro lo decide el dueño.

## D18. Paso «Equipamiento» sin botones propios y panel lateral mínimo

- Se quitan «Guardar y continuar», «Guardar borrador» y «Volver» del panel, la barra inferior fija del celular (`m-equip__bar`) y el aviso «Equipamiento guardado». No se agregan botones al pie. Enter en un campo no envía el formulario.
- El panel lateral deja solo: (1) la tarjeta del avance («X características declaradas», barra y nivel), (2) las tarjetas de marchamo y RTV y (3) una única aclaración legal (`sell.equipment.legalNote`), que reemplaza la nota repetida en cada tarjeta. Se retiran `declaredStatus.declaredByYou`, `declaredStatus.clear`, `sell.equipment.saveDraft`, `saveAndContinue`, `saved`, `categoriesNav` y `allCategories`.
- La navegación de categorías sale del panel (D19).

## D19. Pestañas de categorías y búsqueda global

- Las categorías van en **pestañas horizontales** (`CategoryTabs` de `@motoria/ui`) justo encima de las baldosas, con ícono y contador de seleccionadas (visible, y como texto accesible «3 seleccionadas»). Patrón ARIA `tablist`, `tab` con `aria-selected` y `aria-controls`, y `tabpanel` con `aria-labelledby`; activación automática con las flechas izquierda y derecha, Inicio y Fin, y un solo Tab para entrar. Se desplazan en horizontal en el celular y se envuelven en filas desde 1024 px.
- Solo aparecen las categorías que aplican (Comercial y Eléctrico con las reglas de D10); si la pestaña activa deja de aplicar, se muestra la primera. Ya no hay pestaña «Todas».
- **Búsqueda global**: con texto, se ocultan las pestañas y se muestran los resultados de **todas** las categorías que aplican, agrupados con el título de su categoría y el total («5 resultados en todas las categorías»), sin mirar la pestaña activa; al borrar el texto (o con «Limpiar la búsqueda») se vuelve a la pestaña que estaba activa. Sigue sin tildes ni mayúsculas (`foldText`).

## D20. Un solo estilo de selección y selector de tres opciones para marchamo y RTV

- Tokens `--m-selected-bg`, `--m-selected-border` y `--m-selected-text` (marca sobre texto de marca: 6.6:1 en claro y 7.6:1 en oscuro). Los usan baldosas, chips, muestras de color (antes solo borde), pestañas, el paso actual del indicador y los números declarados de los steppers (borde de marca).
- Marchamo y RTV pasan del interruptor más «Quitar declaración» a un **selector de tres opciones** («Al día», «No al día», «Sin declarar») con patrón ARIA `radiogroup` y `radio`, flechas, Inicio y Fin. La opción activa tiene contraste evidente: **verde** para «Al día» (blanco sobre `#067647`, 5.6:1; en oscuro, texto oscuro sobre `#47cd89`) y **neutro oscuro** para «No al día» y «Sin declarar» (fondo del color de texto y texto del color de superficie, más de 12:1 en ambos temas). «No al día» deja de usar rojo. La semántica de datos no cambia (`true`, `false`, `null`).

## D21. «Equipo de frío funcionando» como interruptor

`REFRIGERATION_UNIT_WORKING` se muestra con `FeatureSwitch` (`role="switch"`, `aria-checked`, estado visible «Sí» o «No», fondo verde suave cuando está encendido) en lugar de baldosa, en su pestaña y en la búsqueda. Misma semántica: encendido = el código está en `features`; sigue apareciendo solo si el uso es comercial y el cajón es refrigerado (D10). El interruptor apagado pasa de gris claro (`--m-color-border`, bajo contraste) a `--m-color-muted` (5.9:1 sobre blanco).

## D22. Extras: campo controlado y siempre texto

- **Diagnóstico de `[object Object]`**: leyendo el código no aparece una ruta que meta un objeto en el campo: el backend lo manda como `String` (`ListingEquipmentResponse.featuresExtra`), `toFormValues` usaba `?? ''` y `TextAreaField` reenvía la ref. Lo único distinto es que era el único campo de la ficha que dependía de `register` (no controlado: react-hook-form escribe el valor en el DOM al registrar y en cada `reset`), mientras los demás usan `setValue`. Se elimina esa diferencia: el campo pasa a ser controlado (`value` y `onChange` con `set('featuresExtra', ...)`) y todo valor que no sea texto se normaliza a `''` (`asText`) al cargar, al contar caracteres y al enviar. Hay que confirmarlo en el navegador con el anuncio que mostró el error (tarea 0.6).
- Placeholder «Escriba aquí cualquier extra adicional…» / «Write any additional extra here…» (`sell.equipment.extraPlaceholder`), de usted como el resto del paso. *Texto reemplazado por D25: el campo pasa a «Otros extras» con «Escriba aquí los extras que no encuentre en la lista…» / «Write any extras you can’t find in the list here…».*

## D23. Color exterior «Otro» y trato de usted

- `EXTERIOR_COLORS` ya trae 15 colores, el último `OTHER`, y el paso los muestra todos (8 por fila desde 1024 px, así que «Otro» queda en la segunda fila); al elegirlo se envía `OTHER`. El backend (`VehicleColor.OTHER`) ya lo acepta: no se tocó.
- Los textos del paso y de las secciones del detalle ya estaban de usted (revisados `sell.equipment.*`, `declaredStatus.*` y `listing.equipment.*`); las insignias del detalle dicen «Declarado por el vendedor». Los textos nuevos siguen esa regla.

## D24. Detalle del anuncio

- **Encabezado**: línea de metadatos bajo el título con carrocería, transmisión, combustible, provincia y kilometraje (`listing.mileageValue` con `useFormat(...).number`, que usa `Intl.NumberFormat`: «45 000 km» en `es-CR`, «45,000 km» en `en-US`). Lista con `aria-label` «Resumen del vehículo»; los separadores son puntos dibujados por CSS, no texto.
- **Equipamiento completo**: grilla con `align-items: stretch` y tarjetas de categoría con `height: 100%`, así las de una fila tienen el mismo alto.
- **Chips**: la lista interna pasa a 2 columnas (`minmax(0, 1fr)`) con `min-width: 0`, `overflow-wrap: anywhere` y `word-break: break-word`, letra de 0.8125 rem e ícono de 18 px; «Lo más destacado» también corta palabras largas.
- **Acordeones**: abiertos todos desde 640 px y solo el primero por debajo (`useMediaQuery('(min-width: 640px)')`, el corte en el que `m-equip-cats` pasa a dos columnas). El valor inicial se lee de `matchMedia` al montar, así no parpadea; sin `window` (pruebas; el portal no usa SSR) solo se abre el primero. Lo que el comprador abre o cierra a mano se respeta hasta que cambia el ancho.
- **Taxonomía**: las categorías del detalle usan las mismas claves `featureCategories.*` que las pestañas del paso.

## D25. Catálogo de extras y accesorios

Pedido del dueño (2026-11-28): «Extras» no debe ser solo texto libre; los accesorios instalados (snorkel, planta, subwoofer…) van en un catálogo con ícono.

- **Categoría nueva** `ACCESSORIES` («Extras y accesorios» / «Extras and accessories»), con ícono de caja de herramientas. Va **antes de `HISTORY`**: las pestañas siguen el orden físico del vehículo (equipo de fábrica, bloques comercial y eléctrico, lo instalado después) y terminan con la de papeles («Historial y documentos»), que no es equipo. Así las pestañas quedan: Confort, Tecnología, Seguridad, Asistencia, Exterior, Mecánica, (Comercial), (Eléctrico), Extras y accesorios, Historial y documentos.
- **33 códigos nuevos**, cada uno con glifo SVG propio (`FEATURE_GLYPHS`) y etiqueta en es y en:
  - Todoterreno: `SNORKEL`, `WINCH` (winche), `LIFT_KIT`, `ALL_TERRAIN_TIRES` (AT o MT), `REINFORCED_BUMPER`, `BULL_BAR` (tumbaburros), `SKID_PLATES` (protector de cárter y bajos), `ROOF_RACK` (rack o canasta), `LED_LIGHT_BAR`, `AUXILIARY_LIGHTS`, `ONBOARD_AIR_COMPRESSOR`, `AUXILIARY_FUEL_TANK`, `SIDE_AWNING`, `ROOFTOP_TENT`, `ROLL_BAR`, `FENDER_FLARES`, `BIKE_RACK`.
  - Sonido: `AMPLIFIER` («Planta (amplificador)»: en Costa Rica la planta es el amplificador), `SUBWOOFER`, `SPEAKER_BOX` (cajón acústico), `UPGRADED_SPEAKERS`, `SOUND_PROCESSOR` (DSP).
  - Estética y desempeño: `PERFORMANCE_EXHAUST`, `COLD_AIR_INTAKE`, `ECU_TUNE` (reprogramación o chip), `BODY_KIT`, `PAINT_PROTECTION_FILM` (PPF), `CERAMIC_COATING`, `SECURITY_FILM` (película de seguridad en vidrios, distinta del polarizado).
  - Seguridad y otros: `DASHCAM`, `GPS_TRACKER`, `SEAT_COVERS`, `RUBBER_FLOOR_MATS`.
- **Movidos desde `EXTERIOR`**, con el mismo código (los anuncios guardados no cambian): `SIDE_STEPS` (estribos), `TOW_HITCH` (tiro), `BEDLINER` (protector de cajón) y `BED_COVER` (tapa de cajón, ahora «Tapa de cajón (tonneau)»). Son accesorios típicos de posventa; dejarlos en «Exterior» los duplicaría en la práctica con la categoría nueva. Cambia su posición en el orden del catálogo (el orden de la respuesta), no su código.
- **No se duplicó** lo que ya existía: aros (`ALLOY_WHEELS`, «Aros de lujo»), luces LED y xenón (`LED_LIGHTS`, `XENON_HEADLIGHTS`), neblineros (`FOG_LIGHTS`), polarizado (`TINTED_WINDOWS`), alerón (`SPOILER`), suspensión deportiva o coilovers (`SPORT_SUSPENSION`), alarma (`ALARM`), sensores de retroceso (`REAR_PARKING_SENSORS`), radio y pantalla (`RADIO`, `TOUCHSCREEN`), sonido premium (`PREMIUM_SOUND`), rieles de techo (`ROOF_RAILS`; el rack o canasta sí es nuevo). Esos siguen en su categoría: el vendedor los marca ahí aunque sean de posventa.
- **Aplicación**: los accesorios del cajón (`CARGO_BED_FEATURES`: `BEDLINER` y `BED_COVER`) solo aplican con el bloque comercial, que abre una pickup (como en D10); antes aplicaban siempre. El resto se muestra siempre (un SUV o un sedán pueden llevar snorkel, planta o dashcam). Mismas reglas en `ListingEquipmentPolicy.applies` y en `featureApplies`; fuera de lugar, el backend responde 400 `LISTING_FEATURE_NOT_APPLICABLE` y el portal los limpia al enviar (`toRequest`). Esa limpieza es la pérdida que D10 quiere evitar, y aquí se acepta: los códigos de F1 que migra V11 no incluyen `BEDLINER` ni `BED_COVER`, y la versión que los permitía sin bloque comercial (35d0056) solo existe en esta rama, sin desplegar; el caso solo aparecería si esa rama se hubiera desplegado con datos.
- **Selección rápida**: nunca sugiere accesorios (son de cada vehículo, no «lo típico» de una carrocería). La pickup deja de sugerir estribos, tiro y protector de cajón, y `EquipmentStep` descarta cualquier accesorio al aplicar.
- **Destacados**: `SNORKEL`, `WINCH`, `LIFT_KIT` y `AMPLIFIER` entran en `FEATURE_HIGHLIGHT_PRIORITY` después del bloqueo de diferencial; los demás accesorios quedan con el orden de catálogo.
- **IA de redacción**: recibe las etiquetas en inglés como el resto (`EquipmentLabels`, con nombres fijos para AT/MT, barra LED, planta como «sound amplifier», DSP, ECU, PPF y rastreador GPS).
- **Texto libre**: se conserva para lo que no está en el catálogo, renombrado «Otros extras» / «Other extras» (`sell.equipment.extraLabel`, `fields.featuresExtra`, `listing.equipment.extraTitle`), con placeholder y ayuda de usted que remiten a «Extras y accesorios».
- **Búsqueda y detalle**: no necesitan código nuevo. La búsqueda global (D19) cubre la categoría nueva y encuentra «snorkel», «planta» y «sub» sin tildes ni mayúsculas; el detalle agrupa por `VEHICLE_FEATURE_CATEGORIES`, con la misma clave `featureCategories.ACCESSORIES` que la pestaña.
- **Base de datos**: V11 no restringe los códigos de `vehicle_features` (solo comprueba que sea un arreglo JSON, `listing_vehicle_features_array_ck`), así que no hace falta una migración nueva ni se tocó V11.
