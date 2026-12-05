## MODIFIED Requirements

### Requirement: Peritaje por IA tipo inspección de seguro
El sistema DEBE (SHALL) analizar las fotos aceptadas de la inspección y producir hallazgos por panel con: tipo de daño (`SCRATCH`, `DENT`, `CRACK`, `CORROSION`, `NON_ORIGINAL_PAINT`, `PANEL_MISALIGNMENT`), severidad (`MINOR`, `MODERATE`, `SEVERE`, `STRUCTURAL`), toma y caja normalizada sobre la foto, confianza y rango de costo tomado de la tabla configurable por severidad, y DEBE (MUST) registrar cada análisis en `ai_inference` con proveedor, versión del modelo, versión del contrato, referencias de las fotos, salida validada y confianza. El análisis DEBE (MUST) hacerlo un modelo de visión propio de Motoria en su red privada; las fotos NO DEBEN (MUST NOT) enviarse a un proveedor externo.

#### Scenario: Daño detectado
- **WHEN** la IA detecta una abolladura en la puerta delantera izquierda
- **THEN** el hallazgo guarda el panel `FRONT_LEFT_DOOR`, la severidad, la toma con su caja, la confianza y el rango de costo de su severidad, y se publica `inspection.ai.completed`

#### Scenario: Salida fuera del esquema
- **WHEN** el modelo devuelve un panel que no existe o una caja fuera de la foto
- **THEN** el sistema descarta ese hallazgo, cuenta el descarte en la inferencia y conserva los válidos

#### Scenario: Adaptador stub por defecto
- **WHEN** el servicio de visión local no está habilitado (`motoria.ai.inspection-vision.provider=stub`, el valor por defecto)
- **THEN** el análisis termina sin error con resultado vacío y confianza 0: no registra `AI_ANALYSIS_FAILED`, marca `LOW_CONFIDENCE`, `ODOMETER_UNREADABLE` y `VIN_UNREADABLE` (si el vehículo tiene VIN registral) y la inspección pasa a revisión del analista, que agrega los daños y escribe las lecturas a mano

#### Scenario: Modelo no disponible
- **WHEN** el adaptador `http` está configurado y el servicio de visión local falla, responde un error o no responde a tiempo, o su URL falta
- **THEN** la inspección registra `AI_ANALYSIS_FAILED`, pasa a revisión humana y el analista puede pedir un reanálisis

### Requirement: Verificación del kilometraje
El sistema DEBE (SHALL) leer el kilometraje de la foto del odómetro, convertir millas a kilómetros, compararlo con el declarado en el anuncio y con las lecturas anteriores de la misma placa en Motoria, y señalar `ODOMETER_UNREADABLE`, `ODOMETER_ROLLBACK`, `ODOMETER_BELOW_DECLARED_HISTORY` u `ODOMETER_DECLARED_MISMATCH` según los umbrales configurados. La lectura depende del OCR del servicio de visión local (puerta del dueño 0.3): mientras no exista, la lectura llega nula, se marca `ODOMETER_UNREADABLE` y el analista escribe el kilometraje. La comparación con la RTV queda diferida hasta que exista la fuente, y el desgaste visible (volante, pedales, asiento) queda diferido hasta medir con el conjunto dorado.

#### Scenario: Kilometraje menor que en una publicación anterior
- **WHEN** el odómetro muestra menos kilómetros que una lectura confirmada anterior de la misma placa, más allá de la tolerancia
- **THEN** el sistema marca la alerta alta `ODOMETER_ROLLBACK` como señal de fraude y envía el caso a revisión humana

#### Scenario: Kilometraje menor que en la última RTV
- **WHEN** el odómetro muestra menos kilómetros que la última RTV conocida
- **THEN** el sistema marca alerta alta de alteración de odómetro y envía el caso a revisión humana (diferido a F7: no hay fuente de RTV)

#### Scenario: Odómetro ilegible
- **WHEN** la IA no lee el odómetro o lo lee con confianza bajo el umbral
- **THEN** el sistema marca `ODOMETER_UNREADABLE` y el analista puede escribir la lectura, que queda con fuente `ANALYST`

### Requirement: Consistencia con el registro
El sistema DEBE (SHALL) verificar que el VIN o número de chasis, el color, el estilo y la placa visibles en las fotos coinciden con la ficha registral, comparando lo leído sin enviar los valores registrales al modelo, y DEBE (MUST) registrar cada diferencia de VIN o color en las diferencias del vehículo con fuente `PHOTO_OBSERVED`. El estilo queda diferido hasta F8 (decodificador VIN), porque no hay catálogo de estilos con qué compararlo.

La lectura de VIN y placa depende del OCR del servicio de visión local (puerta del dueño 0.3); mientras no exista llegan nulas, se marca `VIN_UNREADABLE` para el analista, que puede escribir el valor leído, y la placa queda sin comparar.

#### Scenario: VIN distinto
- **WHEN** el VIN leído con confianza suficiente no coincide con el del registro
- **THEN** el sistema marca `VIN_MISMATCH` como señal de fraude, el nivel máximo pasa a `NOT_CERTIFIED` y la certificación queda bloqueada mientras la alerta siga abierta

#### Scenario: Color distinto
- **WHEN** el color leído pertenece a otra familia de color que el registral
- **THEN** el sistema marca `COLOR_MISMATCH` de severidad media y registra la diferencia sin bloquear la certificación

### Requirement: Integridad de las fotos
El sistema DEBE (SHALL) guardar cada foto con hash sha256, metadatos de captura y una huella perceptual de 64 bits, y DEBE (MUST) rechazar dentro de la inspección toda foto que coincida dentro del umbral con la foto de otro usuario o de otro vehículo, además de rechazar las fotos de otro vehículo y señalar fotos sin metadatos. La foto con sospecha de edición DEBE (MUST) señalarse al analista; su rechazo automático queda diferido hasta el análisis forense (design D11).

#### Scenario: Sospecha de edición
- **WHEN** la IA señala que una foto parece editada
- **THEN** el sistema marca `PHOTO_EDIT_SUSPECTED` de severidad media para el analista y no rechaza la foto por sí solo

#### Scenario: Foto reutilizada
- **WHEN** una foto coincide por huella perceptual con la de otro anuncio de otro vendedor
- **THEN** el sistema rechaza la foto con `PHOTO_REUSED`, registra la señal de fraude y envía el caso al analista

#### Scenario: Misma foto del mismo vehículo
- **WHEN** la foto del aliado se parece a una foto del vendedor del mismo vehículo
- **THEN** el sistema no la marca como reutilizada

### Requirement: Niveles de certificación con decisión humana
El sistema DEBE (SHALL) calcular un nivel máximo (`NOT_CERTIFIED`, `AI_INSPECTED`, `PARTNER_INSPECTED`, `MOTORIA_CERTIFIED`) con reglas y umbrales configurables, y DEBE (MUST) enviar al analista todo caso bajo el umbral de confianza, con alertas altas abiertas, con daño estructural o mientras la revisión por defecto esté activa; el analista NO DEBE (MUST NOT) aprobar un nivel mayor que el máximo ni aprobar con alertas bloqueantes abiertas.

#### Scenario: Caso dudoso
- **WHEN** la confianza global del peritaje está bajo el umbral configurado
- **THEN** el sistema publica `inspection.review.required` con el motivo `LOW_CONFIDENCE` y el nivel queda pendiente hasta la decisión del analista

#### Scenario: Analista cambia el nivel propuesto
- **WHEN** el analista aprueba un nivel menor que el propuesto por las reglas
- **THEN** el sistema guarda el nivel propuesto, el final, las notas y el analista, escribe la decisión humana en la inferencia y publica `inspection.completed`

#### Scenario: Nivel por encima del máximo
- **WHEN** el analista intenta aprobar `MOTORIA_CERTIFIED` en una inspección hecha solo con fotos del vendedor
- **THEN** el sistema rechaza la decisión con `INSPECTION_LEVEL_ABOVE_MAXIMUM`

### Requirement: Informe explicable y reutilizable
El sistema DEBE (SHALL) emitir un informe de inspección legible para el comprador en pantalla y en PDF, en español e inglés, con el nivel, la vigencia, la versión del modelo, las fechas de análisis y decisión, los hallazgos, el odómetro, la consistencia, la lista mecánica y el identificador verificable del certificado, sin datos del propietario ni alertas de fraude. La API para aseguradoras y bancos queda diferida a F4 y F6.

#### Scenario: Comprador abre el informe
- **WHEN** un visitante abre el informe de una inspección con certificado activo
- **THEN** el sistema muestra el informe y permite descargarlo en PDF

#### Scenario: Informe sin certificado
- **WHEN** un visitante abre el informe de una inspección sin certificado activo
- **THEN** el sistema responde `INSPECTION_REPORT_NOT_AVAILABLE`, mientras que el vendedor dueño y el backoffice sí lo ven

#### Scenario: Aseguradora consulta el informe
- **WHEN** NEXUS Broker pide el informe de un vehículo con consentimiento del propietario
- **THEN** el sistema entrega el informe vigente y registra el acceso en la auditoría (diferido a F4/F6: depende de los contratos de NEXUS y de los bancos)

## ADDED Requirements

### Requirement: Solicitud de certificación
El sistema DEBE (SHALL) permitir al vendedor dueño pedir la certificación de un anuncio activo cuyo vehículo tenga la ficha registral verificada, en modo `REMOTE` (fotos del anuncio) o `PARTNER` (sesión en un aliado), mostrando antes la tarifa configurada, y DEBE (MUST) admitir una sola inspección activa por anuncio.

#### Scenario: Falta la foto del odómetro
- **WHEN** el vendedor pide la certificación en modo `REMOTE` sin la foto obligatoria del tablero
- **THEN** el sistema responde `INSPECTION_PHOTOS_INCOMPLETE` con las tomas que faltan y no crea la inspección

#### Scenario: Segunda solicitud
- **WHEN** el anuncio ya tiene una inspección activa
- **THEN** el sistema responde `INSPECTION_ALREADY_ACTIVE`

### Requirement: Vigencia y revocación del certificado
El sistema DEBE (SHALL) emitir un certificado con vigencia configurable al cerrar una inspección con nivel, reemplazar el certificado anterior del mismo anuncio, vencerlo al cumplirse la vigencia y permitir su revocación con motivo por el backoffice, informando cada cambio al anuncio con `listing.certification.completed`.

#### Scenario: Certificado vencido
- **WHEN** la vigencia de un certificado termina
- **THEN** el certificado pasa a `EXPIRED`, el anuncio deja de mostrar el nivel y deja de aparecer en el filtro "Inspección certificada"
