## ADDED Requirements

### Requirement: Equipamiento declarado con catálogo cerrado
El sistema DEBE (SHALL) permitir al vendedor declarar el equipamiento de su vehículo con los códigos del catálogo cerrado `VehicleFeature` (129 códigos en 10 categorías desde `add-busqueda-dinamica`, entre ellas «Extras y accesorios» con los accesorios instalados) más un texto libre de «Otros extras» de hasta 500 caracteres para lo que no esté en el catálogo, y devolverlo en el detalle del anuncio en el orden del catálogo. NO DEBE (MUST NOT) aceptar códigos fuera del catálogo ni repetidos, ni ofrecer la afirmación «sin choques».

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

#### Scenario: Extras y accesorios
- **WHEN** el vendedor de un SUV marca «Snorkel» y «Planta (amplificador)» en la pestaña «Extras y accesorios» y sale del paso por el indicador de pasos
- **THEN** `equipment.features` trae `SNORKEL` y `AMPLIFIER`, y el detalle del anuncio los muestra con su ícono en la categoría «Extras y accesorios»

#### Scenario: Accesorio del cajón fuera de lugar
- **WHEN** un sedán particular envía `BEDLINER` en `equipment.features`
- **THEN** la respuesta es 400 con `LISTING_FEATURE_NOT_APPLICABLE` y `details` trae `BEDLINER`; en el portal el protector y la tapa de cajón solo aparecen cuando aplica el bloque comercial (por ejemplo, con carrocería pickup)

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
- **WHEN** el vendedor elige «Al día» en la tarjeta del marchamo y deja la RTV en «Sin declarar»
- **THEN** el anuncio guarda `taxPaid = true` e `inspectionCurrent = null`, y el detalle muestra «Marchamo: Al día» y «RTV: No declarado», cada uno con «Declarado por el vendedor»

#### Scenario: Quitar la declaración
- **WHEN** el vendedor elige «Sin declarar» en la tarjeta de la RTV y sale del paso por el indicador de pasos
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
El portal DEBE (SHALL) ofrecer, después de «Datos del anuncio», un paso «Equipamiento» con: contador animado de características declaradas y barra de avance; tarjetas de marchamo y RTV con un selector de tres opciones («Al día», «No al día», «Sin declarar»); una única aclaración legal de que todo es declarado por el vendedor; la ficha técnica con chips de ícono, steppers de al menos 44 px y muestras de color (incluido «Otro»), más el combustible, la transmisión y el kilometraje como datos de solo lectura (los dos últimos con el enlace «Cambiar en Datos del anuncio» y «No declarado» si faltan), con los bloques comercial y eléctrico visibles solo cuando aplican; el catálogo en pestañas por categoría con conteo (solo las que aplican), baldosas con un ícono distinto por característica, `aria-pressed` y foco visible, «Equipo de frío funcionando» como interruptor, y una búsqueda global en todas las categorías; y los extras como texto con contador de caracteres. El paso NO DEBE (MUST NOT) tener botones propios de navegación ni barra inferior: se sale por el indicador de pasos del asistente, que guarda antes lo pendiente. DEBE (MUST) tener textos en español e inglés con trato de usted, un solo estilo de selección con contraste AA, respetar `prefers-reduced-motion` y el modo oscuro, y tener un layout propio de escritorio desde 1024 px (panel lateral fijo y 5 o 6 columnas), 4 columnas de 640 a 1023 px y 3 columnas en el celular.

#### Scenario: Activar una característica
- **WHEN** el vendedor pulsa la baldosa «Cámara de retroceso» (o la enfoca y pulsa Espacio o Enter)
- **THEN** la baldosa se rellena con el color de marca, aparece el check, `aria-pressed` pasa a `true` y el contador suma uno

#### Scenario: Navegar con las flechas
- **WHEN** el foco está en una baldosa y el vendedor pulsa la flecha abajo
- **THEN** el foco pasa a la baldosa de la fila siguiente en la misma columna

#### Scenario: Búsqueda global
- **WHEN** la pestaña activa es «Confort» y el vendedor escribe «camara» en el buscador
- **THEN** se muestran «Cámara de retroceso» y «Cámara 360°» bajo el título «Asistencia a la conducción», con el total de resultados de todas las categorías, sin importar tildes ni mayúsculas ni la pestaña activa; al borrar el texto vuelve la pestaña «Confort»; con «planta» o «sub» aparecen «Planta (amplificador)» y «Subwoofer» bajo «Extras y accesorios»

#### Scenario: Pestañas con teclado
- **WHEN** el foco está en la pestaña «Confort» y el vendedor pulsa la flecha derecha
- **THEN** se activa y enfoca la pestaña siguiente que aplica, y su panel muestra sus baldosas; cada pestaña muestra cuántas características tiene marcadas

#### Scenario: Marchamo y RTV
- **WHEN** el vendedor elige «Al día» en «Marchamo al día»
- **THEN** la opción queda marcada en verde con `aria-checked="true"` y se envía `taxPaid = true`; si elige «No al día» o «Sin declarar», la opción queda marcada en neutro oscuro y se envía `false` o `null`

#### Scenario: Equipo de frío
- **WHEN** el uso es comercial, el cajón es refrigerado y el vendedor enciende el interruptor «Equipo de frío funcionando»
- **THEN** el interruptor queda con `aria-checked="true"` y estado «Sí», y `REFRIGERATION_UNIT_WORKING` viaja en `features`

#### Scenario: Extras vacíos
- **WHEN** el anuncio no tiene extras
- **THEN** el campo «Otros extras» está vacío con el texto de ayuda «Escriba aquí los extras que no encuentre en la lista…», nunca con `[object Object]`

#### Scenario: Bloque comercial
- **WHEN** el vendedor elige la carrocería «Pickup» o un uso comercial
- **THEN** aparece con una transición suave el bloque «Datos comerciales» y la categoría «Comercial» del catálogo; si vuelve a «Sedán» y «Particular», el bloque se oculta y sus datos no se envían

#### Scenario: Selección rápida
- **WHEN** el anuncio tiene carrocería «SUV» y el vendedor pulsa «Marcar lo típico: SUV»
- **THEN** se marcan como «Sugerida» las características típicas que aún no tenía y el vendedor puede confirmarlas, quitarlas todas o quitar una a una; sin carrocería conocida, el atajo no aparece

#### Scenario: Movimiento reducido
- **WHEN** el sistema operativo pide reducir el movimiento
- **THEN** las baldosas, chips, interruptores, contador y bloques cambian de estado sin animación

### Requirement: Indicador de pasos clicable en el asistente de venta
El portal DEBE (SHALL) mostrar un único indicador de pasos en el asistente de venta, accesible (`nav` con `aria-label`, `aria-current="step"`, Tab y Enter) y usable en el celular (desplazamiento horizontal, objetivos de 44 px). Cada paso ya visitado y el siguiente del actual DEBEN (MUST) poder abrirse con un clic si cumplen sus requisitos; los demás DEBEN quedar con `aria-disabled` y la razón visible como tooltip y leída por lectores de pantalla. Al salir de «Equipamiento» por el indicador, el portal DEBE guardar lo pendiente con `PUT /listings/{id}` y el bloque `equipment` y NO DEBE (MUST NOT) cambiar de paso si la validación o el guardado fallan.

#### Scenario: Salir de Equipamiento guardando
- **WHEN** el vendedor marcó características en «Equipamiento» y pulsa «Fotos» en el indicador de pasos
- **THEN** el portal envía el `PUT` con el bloque `equipment` y, al responder bien, abre «Fotos»

#### Scenario: Guardado fallido
- **WHEN** el `PUT` responde con error al pulsar otro paso en el indicador
- **THEN** el asistente se queda en «Equipamiento» y muestra el error arriba del paso

#### Scenario: Paso sin requisitos
- **WHEN** el vendedor aún no guardó «Datos del anuncio»
- **THEN** «Equipamiento», «Fotos», «Registro Nacional» y «Enviar» aparecen con `aria-disabled="true"` y la razón «Primero guarde los datos del anuncio.», y pulsarlos no cambia de paso

### Requirement: Equipamiento en el detalle del anuncio
El portal DEBE (SHALL) mostrar en el detalle del anuncio las insignias de marchamo y RTV («al día», «no al día», «no declarado») con la leyenda «Declarado por el vendedor»; «Lo más destacado» con hasta 6 características declaradas según un orden de prioridad fijo; la ficha técnica en grilla con ícono, etiqueta y valor, incluidos el kilometraje (entre los primeros datos), el combustible y la transmisión, y el bloque comercial si aplica; y el equipamiento completo por categoría, colapsable, con ícono y etiqueta, y los extras. El encabezado DEBE (MUST) mostrar el kilometraje con el separador de miles del idioma junto a carrocería, transmisión, combustible y ubicación. Las tarjetas de categoría de una misma fila DEBEN tener el mismo alto, los ítems largos NO DEBEN desbordar, y las categorías DEBEN usar los mismos nombres que las pestañas del paso «Equipamiento»; en escritorio van abiertas y en el celular solo la primera.

#### Scenario: Anuncio con equipamiento
- **WHEN** un comprador abre un anuncio publicado con `SINGLE_OWNER`, `REAR_CAMERA`, `AIR_CONDITIONING` y la ficha técnica declarada
- **THEN** ve «Único dueño» primero en «Lo más destacado», la ficha técnica con sus datos y el equipamiento agrupado por categoría

#### Scenario: El detalle muestra el kilometraje
- **WHEN** un comprador abre un anuncio con `mileage = 45000` declarado en «Datos del anuncio»
- **THEN** la ficha técnica muestra el kilometraje como uno de sus primeros datos, con el ícono de odómetro y el valor con el formato numérico del idioma activo y la unidad «km», sin campo nuevo en la API, y la línea de metadatos del encabezado muestra «45 000 km» en español o «45,000 km» en inglés

#### Scenario: Categorías en el celular
- **WHEN** un comprador abre el detalle en una pantalla de menos de 640 px
- **THEN** solo la primera categoría del equipamiento está abierta; desde 640 px están todas abiertas

#### Scenario: Anuncio sin equipamiento
- **WHEN** el vendedor no declaró nada
- **THEN** las insignias dicen «No declarado», «Lo más destacado» y la ficha técnica no se muestran y el equipamiento dice que el vendedor aún no lo declaró
