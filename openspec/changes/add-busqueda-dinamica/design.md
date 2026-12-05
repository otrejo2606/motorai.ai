# Design

## D1. Filtros multivalor y semántica de marca y modelo

- `GET /listings` y `GET /listings/facets` reciben los mismos filtros por `@BeanParam ListingSearchRequest`. Las listas son parámetros repetidos (`?brand=Toyota&brand=Nissan`): `brand`, `model`, `province`, `fuel`, `transmission`, `drivetrain`, `bodyType`, `usage`, `cargoBodyType`, `exteriorColor`, `condition`, `plateLastDigit` y `feature`. Los números, las banderas y los textos llegan como texto y los valida `ListingSearchParser` (así un valor mal escrito da un código estable y no el 404 de JAX-RS).
- Dentro de un grupo las opciones se suman (OR); entre grupos se cruzan (AND). El equipamiento es la excepción: `feature` exige **todas** las elegidas (`vehicle_features @> [...]`).
- Marca y modelo forman un solo grupo jerárquico:
  - `brand=Toyota` sola: todos los Toyota.
  - `model=Toyota:Hilux` (par marca y modelo, separador `:`): solo ese modelo. Si una marca tiene modelos elegidos, la marca ya no vale sola: `brand=Toyota&model=Toyota:Hilux&brand=Nissan` son las Hilux y todos los Nissan.
  - `model=Hilux` sin marca: el modelo en cualquier marca. Es la forma de F1 (marca y modelo de un solo valor), que sigue funcionando.
  - Las comparaciones son en minúsculas (`lower(l.brand)`), así «TOYOTA» y «Toyota» son la misma marca.
- Banderas (`taxPaid`, `inspectionCurrent`, `singleOwner`, `acceptsTradeIn`, `negotiable`, `certified`): solo filtran con `true`; `false` o ausente no filtran (nadie busca «sin marchamo»). `singleOwner` es la característica `SINGLE_OWNER`. `certified` reutiliza el nivel de confianza: hoy solo existe `REGISTRY_VERIFIED` (`TrustLevel`); cuando exista la certificación de Motoria cambiará a ese nivel sin tocar el contrato.
- Rangos: `minPrice/maxPrice` (con `currency`, D5), `yearFrom/yearTo`, `minMileage/maxMileage`, `minDisplacement/maxDisplacement`; mínimos `minSeats` y `minCargoCapacityKg`. Texto libre `q` (D2). Orden `sort`: `RELEVANCE` (nivel de confianza y luego más recientes), `NEWEST`, `PRICE_ASC`, `PRICE_DESC`, `YEAR_DESC`, `YEAR_ASC`, `MILEAGE_ASC`, todos con `id` como desempate estable. `trustLevel` de F1 se conserva.

## D2. Consultas: SQL nativo de fragmentos fijos

- `ListingSearchSql` es una clase pura que arma el texto con fragmentos constantes (`" AND l.fuel IN (:fuels)"`) y un mapa de parámetros nombrados; los valores del pedido nunca entran en el texto (lo prueba `ListingSearchSqlTest` con una marca hostil). Los nombres de columna salen de un `switch` sobre `ListingFacetGroup`, nunca del pedido. `ListingRepository.nativeQuery` es el único punto que crea la consulta (con `nosemgrep` explicado).
- SQL nativo y no JPQL porque el equipamiento usa el operador jsonb `@>` (servido por el índice GIN de V13) y las facetas usan `count(*) FILTER (WHERE ...)`.
- Búsqueda en dos pasos sin N+1: los `id` de la página (`SELECT l.id ... ORDER BY ... LIMIT`) y luego las entidades con un `IN` que conserva el orden; el total con un `count(*)` que se omite si la primera página viene vacía.
- Texto libre `q`: hasta 80 caracteres, en minúsculas y sin tildes (descomposición canónica sin marcas combinantes), sin los comodines `%` y `_`, máximo 5 palabras; cada palabra es un fragmento fijo `translate(lower(marca || modelo || título), :accentFrom, :accentTo) LIKE :textN`. Las letras con tilde viajan como parámetro (sin literales en el SQL ni escapes en el código).

## D3. Facetas: regla clásica, rendimiento e índices

- Regla: el conteo de cada grupo se calcula con **todos los filtros menos los del propio grupo** (`ListingSearchSql.where(filter, excluded)`). Así, al elegir Toyota y Nissan siguen visibles los conteos de las demás marcas, y al elegir Diésel se ve cuántos habría con Gasolina además.
- Marcas: todas las que tienen anuncios publicados, la más publicada primero, con `count(*) FILTER (WHERE <otros filtros>)` para que una marca no desaparezca aunque sus anuncios queden en 0 con los demás filtros. Modelos: solo los de las marcas elegidas (solas o por un par), agrupados por marca, con la misma técnica; el filtro de modelo se excluye y queda el de marcas elegidas (`selectedBrands`).
- Catálogos (provincia, combustible, transmisión, tracción, carrocería, uso, cajón, color, estado, dígito de placa): un `GROUP BY` por grupo; solo vuelven los valores con anuncios y el portal muestra el resto con 0.
- Banderas: una sola fila con seis `count(*) FILTER`, cada uno sin su propia bandera. Precio: mínimo y máximo por moneda sin el filtro de precio. Año, kilometraje y cilindrada: una fila con mínimos y máximos, cada par sin su propio rango.
- Un pedido de facetas son unas 16 consultas agregadas, sin N+1. `ListingFacetService.facets` guarda el resultado en la caché `listing-facets` (Caffeine de `quarkus-cache`, ya en el proyecto) con `MOTORIA_LISTING_FACETS_CACHE_TTL` (30 s por defecto) y 2000 entradas; la clave es el `ListingFilter` normalizado (listas ordenadas y sin repetidos).
- Índices de V13, todos parciales `WHERE status = 'PUBLISHED'`: GIN `jsonb_path_ops` sobre `vehicle_features`, `(published_at DESC NULLS LAST, id)` para «más recientes», `(trust_level DESC, published_at DESC NULLS LAST, id)` para «relevancia», `(currency, price)`, `model_year`, `mileage`, `(lower(brand), lower(model))` y `province`. Los `NULLS LAST` coinciden con `ListingSearchSql.orderBy`. El de año no sirve el orden «año descendente» (`DESC NULLS LAST`); se acepta porque otro índice no compensa con pocos anuncios publicados.

## D4. Validación y códigos estables

- Listas con tope: 20 marcas, 40 modelos, 30 características y 20 valores por catálogo (los repetidos cuentan una vez). Más que eso: 400 `LISTING_SEARCH_TOO_MANY_VALUES` con el parámetro en `details`.
- Valor de catálogo, moneda, orden o dígito desconocido: 400 `LISTING_SEARCH_VALUE_UNKNOWN` con `parámetro=valor`. Número, bandera o texto mal formado (o demasiado largo): 400 `LISTING_SEARCH_VALUE_INVALID`. Rango invertido: 400 `LISTING_SEARCH_RANGE_INVALID` con los nombres (`price`, `year`, `mileage`, `displacement`). Página negativa: 0; tamaño entre 1 y 50.
- El portal lee la URL con tolerancia (ignora lo desconocido y corrige un rango invertido) para que un enlace viejo no termine en error.

## D5. Moneda del precio

- El proyecto no tiene tipo de cambio. El rango de precio aplica solo a los anuncios publicados en la moneda `currency` (CRC o USD; por defecto `motoria.listing.default-currency`). Sin rango de precio no se filtra por moneda.
- Las facetas devuelven mínimo, máximo y cantidad por moneda; el portal ofrece el selector CRC/USD y lo aclara bajo el rango («El rango aplica a los anuncios publicados en USD»). Con tipo de cambio en el futuro, el contrato no cambia: el backend podría convertir en vez de filtrar.

## D6. Último dígito de la placa

- La placa vive en el esquema `vehicle` y las migraciones no cruzan esquemas, así que V13 deja `plate_last_digit` en NULL.
- `PlateDigit.lastDigit` toma el último carácter que no sea espacio ni guion; si es un dígito lo devuelve, si no, NULL (placas que terminan en letra).
- Se rellena al crear y al actualizar el anuncio con `VehicleRegistryPort` (`ListingPersistenceService`). Para los anuncios que ya existían, `ListingPlateDigitBackfillJob` (`@Scheduled`, cada 24 h, 2 min después del arranque, lotes de 200 por `id`, cada lote en su transacción) rellena los anuncios activos (borrador, en revisión y publicados) que siguen en NULL con una actualización directa que no toca `updated_at` ni `updated_by` (no es un cambio del vendedor). Se apaga con `motoria.listing.plate-digit-backfill.enabled=false` (perfil de pruebas).
- La placa completa nunca se guarda en el anuncio ni sale en la búsqueda pública; el detalle muestra «Placa termina en 7».

## D7. Cuatro características nuevas (129 códigos)

| Código | Categoría | Aplica |
| --- | --- | --- |
| `REAR_DEFROSTER` | COMFORT (después de cortinas parasol) | siempre |
| `TRIP_COMPUTER` | TECHNOLOGY (después de pantallas traseras) | siempre |
| `HILL_DESCENT_CONTROL` | SAFETY (después del asistente de arranque en pendiente, por afinidad) | siempre |
| `WEIGHT_CARD_CURRENT` | HISTORY (al final) | solo con el bloque comercial (`ListingEquipmentPolicy.COMMERCIAL_DOCUMENT_FEATURES` y `COMMERCIAL_DOCUMENT_FEATURES` en `equipment.ts`) |

Cada una tiene glifo propio en `FeatureIcon`, textos es/en y etiqueta en inglés para la IA (`EquipmentLabels`). `FrontendEquipmentCatalogSyncTest` vigila que `equipment.ts` siga el orden y la categoría del enum.

## D8. Sinónimos de búsqueda

- `featureKeywords` en i18n (es y en, sin tildes): palabras extra por código para lo que la gente escribe y no está en el nombre. Es un mapa parcial (solo los códigos con sinónimos útiles); `I18N_CATALOG_COVERAGE` exige que sus claves existan en el catálogo. `drivetrainKeywords` hace lo mismo con la tracción («dual», «reductora», «baja» encuentran la 4x4 con reductora).
- `featureMatches` y `drivetrainMatches` (`equipmentPresets.ts`) comparan sin tildes ni mayúsculas el nombre, los sinónimos y el código. Leen el mapa tipado del idioma activo y no `t()`, para que un código sin sinónimos no devuelva la clave como texto.
- Los usa el buscador del paso «Equipamiento» del vendedor y el filtro de equipamiento de la búsqueda (que además ofrece la tracción como chip cuando el texto la encuentra).

## D9. Estado en la URL y página de búsqueda

- La página nueva `pages/search/SearchPage.tsx` reemplaza `HomePage` en `/`. Todo el estado vive en la URL con los mismos nombres de la API (listas repetidas): un enlace copiado reproduce la búsqueda y Atrás y Adelante del navegador funcionan. Se omiten los valores por defecto (orden por relevancia, página 0, moneda por defecto sin rango) para que el enlace sea corto.
- El usuario edita un borrador; 300 ms después del último cambio se escribe la URL y React Query consulta (`placeholderData` conserva los resultados previos, que se atenúan mientras llega la respuesta, sin saltos de diseño). La comparación es entre formas normalizadas, así cargar un enlace no escribe la URL de nuevo.
- Escritorio (desde 960 px): panel de filtros lateral fijo (`position: sticky`, se desplaza por dentro) y resultados. Celular: botón «Filtros (n)», atajos y resultados; la hoja inferior tiene los mismos filtros (D12).

## D10. Rango con doble control

- `RangeSlider` sin dependencias: dos `input type="range"` nativos superpuestos (teclado, lector de pantalla y tacto vienen del navegador), con `aria-label` y `aria-valuetext` formateado, y dos campos numéricos con separador de miles del idioma que aceptan cualquier separador al escribir. Un control en el extremo significa «sin límite» (null) y no filtra.
- Los extremos salen de las facetas (cada rango contado sin su propio filtro): precio por moneda, año, kilometraje desde 0 y cilindrada.

## D11. Conteos, atajos y grupos

- Cada opción muestra su conteo; las que darían 0 se atenúan y se deshabilitan, salvo si ya están elegidas (siempre se pueden quitar). El conteo se anuncia con texto oculto («12 vehículos»).
- Marcas: buscador interno, las 8 más publicadas y «Ver todas las marcas (n)». Modelos: aparecen al elegir marcas, agrupados por marca. Carrocería, tracción, uso y cajón como chips con sus íconos; combustible, transmisión, provincia, estado y dígito de placa como chips; colores con las muestras existentes.
- Atajos de un toque arriba de los resultados: 4x4 (tracción 4x4 con y sin reductora), Diésel, Automático (automática, CVT y doble embrague), Marchamo al día, RTV al día, Único dueño, Recibe vehículo, Precio negociable y Registro verificado (bandera `certified`; se llamaba «Certificado Motoria» hasta add-inspeccion-ia-certificacion, que reserva ese nombre para el nivel de inspección).
- «Más filtros» plegable (`details`): provincias, dígito de placa, colores, asientos mínimos, estado, equipamiento (buscador con sinónimos más las 12 características más buscadas), condiciones de venta, uso y el bloque comercial (tipo de cajón y carga mínima), que aparece cuando la carrocería o el uso lo justifican.
- Filtros activos como chips con × y «Limpiar filtros»; el texto libre, la moneda y el orden se conservan al limpiar.

## D12. Hoja inferior y accesibilidad

- La hoja inferior es un diálogo modal (`role="dialog"`, `aria-modal`, título enlazado): el foco entra al abrir, queda atrapado con Tab y Mayúscula+Tab, Escape cierra y el foco vuelve al botón «Filtros (n)». El fondo no se desplaza mientras está abierta. Al pie, fijos, «Limpiar» y «Ver N vehículos» con el conteo en vivo de las facetas.
- Grupos con `fieldset` y `legend`; el total de resultados con `aria-live="polite"`; objetivos táctiles de 44 px; colores de los tokens (modo oscuro automático); `prefers-reduced-motion` apaga la animación de la hoja y la transición de los resultados.

## D13. Condiciones de venta en el anuncio

- `acceptsTradeIn` (Boolean, null = no declarado) y `condition` (`VehicleCondition`: `EXCELLENT`, `VERY_GOOD`, `GOOD`, `FAIR`, `FOR_REPAIR`) en `CreateListingRequest` y `UpdateListingRequest`. Un estado desconocido da 400 `LISTING_CONDITION_UNKNOWN` y el anuncio no cambia. Como el resto de los datos declarados, el PUT los reemplaza: el paso «Equipamiento» reenvía los guardados.
- En el paso «Datos del anuncio» son dos selectores con «No declarado». En el detalle: insignias de precio negociable, recibe vehículo y «Placa termina en N», y filas en «Datos declarados por el vendedor» (el estado rotulado «Declarado por el vendedor»).
- La tarjeta de resultado muestra año, kilometraje, combustible, transmisión, provincia e insignias (confianza, negociable, recibe vehículo, marchamo y RTV al día).

## D14. Fuera de alcance

- Búsquedas guardadas y alertas de nuevos anuncios: no hay consumidor de notificaciones que las envíe.
- Orden por posición respecto al precio justo: depende del precio de referencia, que no existe todavía.
- Logos de marcas: las marcas van como texto.
- Conteos por característica del equipamiento: el filtro exige todas las elegidas y contarlas una por una costaría una consulta por código.
