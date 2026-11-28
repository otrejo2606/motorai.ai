## ADDED Requirements

### Requirement: Equipamiento declarado con catálogo cerrado
El sistema DEBE (SHALL) permitir al vendedor declarar el equipamiento de su vehículo con los códigos del catálogo cerrado `VehicleFeature` (92 códigos en 9 categorías) más un texto libre de extras de hasta 500 caracteres, y devolverlo en el detalle del anuncio en el orden del catálogo. NO DEBE (MUST NOT) aceptar códigos fuera del catálogo ni repetidos, ni ofrecer la afirmación «sin choques».

#### Scenario: Declarar características
- **WHEN** el dueño de un anuncio en `DRAFT` envía `equipment.features` con `["ALARM", "AIR_CONDITIONING", "RADIO"]`
- **THEN** el anuncio guarda las tres y `GET /listings/{id}` las devuelve como `["AIR_CONDITIONING", "RADIO", "ALARM"]`

#### Scenario: Código desconocido
- **WHEN** `equipment.features` incluye `WARP_DRIVE`
- **THEN** la respuesta es 400 con el código `LISTING_FEATURE_UNKNOWN`, `details` trae `WARP_DRIVE` y el anuncio no cambia

#### Scenario: Código repetido
- **WHEN** `equipment.features` incluye dos veces `RADIO`
- **THEN** la respuesta es 400 con el código `LISTING_FEATURE_DUPLICATED` y `details` trae `RADIO`

#### Scenario: Extras demasiado largos
- **WHEN** `equipment.featuresExtra` tiene más de 500 caracteres, antes o después de sanear el texto
- **THEN** la respuesta es 400 (`VALIDATION_ERROR` con el campo `featuresExtra`, o `LISTING_FEATURES_EXTRA_TOO_LONG` si el largo se supera al sanear)

#### Scenario: Código retirado del catálogo
- **WHEN** un anuncio guardado tiene un código que ya no existe en el catálogo
- **THEN** la lectura lo ignora y el anuncio se muestra con el resto de sus características

### Requirement: Una sola fuente de equipamiento
El sistema DEBE (SHALL) usar el catálogo de `VehicleFeature` como única fuente de equipamiento del anuncio, para el detalle y para la IA de redacción. NO DEBE (MUST NOT) leer ni escribir el campo `declaredEquipment` de F1, y DEBE (MUST) conservar los códigos de F1 que tienen equivalente al migrar.

#### Scenario: Migración de los anuncios de F1
- **WHEN** se aplica V11 a un anuncio con `declared_equipment = ["ABS", "SUNROOF", "Texto libre"]`
- **THEN** `vehicle_features` queda con `ABS_BRAKES` y `SUNROOF`, `declared_equipment` no se borra y las columnas de auditoría no cambian

#### Scenario: IA de redacción
- **WHEN** el vendedor pide sugerir título y descripción
- **THEN** el modelo recibe las etiquetas legibles de las características y de la ficha técnica declaradas, y no recibe los extras, el marchamo ni la RTV

### Requirement: Marchamo y RTV declarados por el vendedor
El sistema DEBE (SHALL) permitir declarar si el marchamo (derecho de circulación) y la Revisión Técnica Vehicular están al día, con tres estados: al día (`true`), no al día (`false`) y no declarado (`null`), y DEBE (MUST) rotularlos siempre como declarados por el vendedor. NO DEBE (MUST NOT) presentarlos como verificados por Motoria.

#### Scenario: Declarar el marchamo
- **WHEN** el vendedor activa «Marchamo al día» y deja la RTV sin declarar
- **THEN** el anuncio guarda `taxPaid = true` e `inspectionCurrent = null`, y el detalle muestra «Marchamo: Al día» y «RTV: No declarado», cada uno con «Declarado por el vendedor»

#### Scenario: Quitar la declaración
- **WHEN** el vendedor pulsa «Quitar declaración» en la tarjeta de la RTV y guarda
- **THEN** `inspectionCurrent` vuelve a `null`

### Requirement: Ficha técnica declarada
El sistema DEBE (SHALL) permitir declarar, todos opcionales y con `null` como no declarado: carrocería, tracción, uso, puertas (2 a 5), asientos (1 a 60), color exterior e interior, cilindrada (50 a 16000 cc), cilindros (1 a 16) y origen; el bloque comercial (tipo de cajón, capacidad de 1 a 60000 kg, ejes de 2 a 5 y cabina) solo si el uso es comercial o la carrocería es pickup, camión, van o microbús; y la autonomía eléctrica (1 a 1500 km) solo si el combustible es eléctrico o híbrido enchufable. NO DEBE (MUST NOT) duplicar el combustible ni la transmisión, ni limpiar en silencio datos que no aplican.

#### Scenario: Pickup de carga
- **WHEN** el vendedor declara `bodyType = PICKUP`, `cargoBodyType = OPEN_BED`, `cargoCapacityKg = 1000` y `axles = 2`
- **THEN** el anuncio los guarda y el detalle muestra la ficha técnica con el bloque «Datos comerciales»

#### Scenario: Datos comerciales en un sedán particular
- **WHEN** el vendedor envía `bodyType = SEDAN`, `usage = PRIVATE` y `cargoBodyType = FLATBED`
- **THEN** la respuesta es 400 con el código `LISTING_SPEC_NOT_APPLICABLE`, `details` trae `cargoBodyType` y el anuncio no cambia

#### Scenario: Número fuera de rango
- **WHEN** el vendedor envía `doors = 9`
- **THEN** la respuesta es 400 (`VALIDATION_ERROR` con el campo `doors`; `LISTING_SPEC_OUT_OF_RANGE` si llega a la regla del dominio)

#### Scenario: Valor de catálogo desconocido
- **WHEN** el vendedor envía `bodyType = SPACESHIP`
- **THEN** la respuesta es 400 con el código `LISTING_SPEC_VALUE_UNKNOWN` y `details` trae `bodyType`

#### Scenario: Autonomía en un vehículo de gasolina
- **WHEN** el combustible del registro es `GASOLINE` y el vendedor envía `electricRangeKm = 400`
- **THEN** la respuesta es 400 con el código `LISTING_SPEC_NOT_APPLICABLE` y `details` trae `electricRangeKm`

#### Scenario: Equipo de frío sin cajón refrigerado
- **WHEN** el vendedor de un camión con `cargoBodyType = CLOSED_BOX` marca `REFRIGERATION_UNIT_WORKING`
- **THEN** la respuesta es 400 con el código `LISTING_FEATURE_NOT_APPLICABLE` y `details` trae `REFRIGERATION_UNIT_WORKING`

### Requirement: El bloque de equipamiento viaja completo
El sistema DEBE (SHALL) tratar `equipment` de `POST /listings` y `PUT /listings/{id}` como un bloque: si se omite, conserva lo guardado; si viene, lo reemplaza por completo. DEBE (MUST) validarlo antes de cambiar el anuncio y aceptarlo solo con el anuncio en `DRAFT`.

#### Scenario: Guardar los datos del anuncio
- **WHEN** el vendedor guarda «Datos del anuncio», que no manda `equipment`
- **THEN** el equipamiento, el marchamo, la RTV y la ficha técnica guardados no cambian

#### Scenario: Reemplazo
- **WHEN** el vendedor guarda el paso «Equipamiento» con solo `RADIO` y sin carrocería
- **THEN** el anuncio queda con `RADIO` como única característica y la carrocería en `null`

#### Scenario: Anuncio en revisión
- **WHEN** el vendedor envía `equipment` para un anuncio en `PENDING_REVIEW`
- **THEN** la respuesta es 409 con `LISTING_INVALID_STATE`, como cualquier edición fuera de `DRAFT`

### Requirement: Paso de equipamiento con íconos
El portal DEBE (SHALL) ofrecer, después de «Datos del anuncio», un paso «Equipamiento» con: contador animado de características declaradas y barra de avance; tarjetas de marchamo y RTV con interruptor y el estado «sin declarar»; la ficha técnica con chips de ícono, steppers de al menos 44 px y muestras de color, más el combustible, la transmisión y el kilometraje como datos de solo lectura (los dos últimos con el enlace «Cambiar en Datos del anuncio» y «No declarado» si faltan), con los bloques comercial y eléctrico visibles solo cuando aplican; el catálogo agrupado por categoría en baldosas con un ícono distinto por característica, `aria-pressed`, foco visible, búsqueda en todas las categorías y navegación por categorías con conteo; y los extras con contador de caracteres. DEBE (MUST) tener textos en español e inglés, respetar `prefers-reduced-motion` y el modo oscuro, y tener un layout propio de escritorio desde 1024 px (panel lateral fijo y 5 o 6 columnas), 4 columnas de 640 a 1023 px y 3 columnas con barra inferior fija en el celular.

#### Scenario: Activar una característica
- **WHEN** el vendedor pulsa la baldosa «Cámara de retroceso» (o la enfoca y pulsa Espacio o Enter)
- **THEN** la baldosa se rellena con el color de marca, aparece el check, `aria-pressed` pasa a `true` y el contador suma uno

#### Scenario: Navegar con las flechas
- **WHEN** el foco está en una baldosa y el vendedor pulsa la flecha abajo
- **THEN** el foco pasa a la baldosa de la fila siguiente en la misma columna

#### Scenario: Búsqueda
- **WHEN** el vendedor escribe «camara» en el buscador
- **THEN** se muestran «Cámara de retroceso» y «Cámara 360°» de todas las categorías, sin importar tildes ni mayúsculas

#### Scenario: Bloque comercial
- **WHEN** el vendedor elige la carrocería «Pickup» o un uso comercial
- **THEN** aparece con una transición suave el bloque «Datos comerciales» y la categoría «Comercial» del catálogo; si vuelve a «Sedán» y «Particular», el bloque se oculta y sus datos no se envían

#### Scenario: Selección rápida
- **WHEN** el anuncio tiene carrocería «SUV» y el vendedor pulsa «Marcar lo típico: SUV»
- **THEN** se marcan como «Sugerida» las características típicas que aún no tenía y el vendedor puede confirmarlas, quitarlas todas o quitar una a una; sin carrocería conocida, el atajo no aparece

#### Scenario: Movimiento reducido
- **WHEN** el sistema operativo pide reducir el movimiento
- **THEN** las baldosas, chips, interruptores, contador y bloques cambian de estado sin animación

### Requirement: Equipamiento en el detalle del anuncio
El portal DEBE (SHALL) mostrar en el detalle del anuncio las insignias de marchamo y RTV («al día», «no al día», «no declarado») con la leyenda «Declarado por el vendedor»; «Lo más destacado» con hasta 6 características declaradas según un orden de prioridad fijo; la ficha técnica en grilla con ícono, etiqueta y valor, incluidos el kilometraje (entre los primeros datos), el combustible y la transmisión, y el bloque comercial si aplica; y el equipamiento completo por categoría, colapsable, con ícono y etiqueta, y los extras.

#### Scenario: Anuncio con equipamiento
- **WHEN** un comprador abre un anuncio publicado con `SINGLE_OWNER`, `REAR_CAMERA`, `AIR_CONDITIONING` y la ficha técnica declarada
- **THEN** ve «Único dueño» primero en «Lo más destacado», la ficha técnica con sus datos y el equipamiento agrupado por categoría

#### Scenario: El detalle muestra el kilometraje
- **WHEN** un comprador abre un anuncio con `mileage = 45000` declarado en «Datos del anuncio»
- **THEN** la ficha técnica muestra el kilometraje como uno de sus primeros datos, con el ícono de odómetro y el valor con el formato numérico del idioma activo y la unidad «km», sin campo nuevo en la API

#### Scenario: Anuncio sin equipamiento
- **WHEN** el vendedor no declaró nada
- **THEN** las insignias dicen «No declarado», «Lo más destacado» y la ficha técnica no se muestran y el equipamiento dice que el vendedor aún no lo declaró
