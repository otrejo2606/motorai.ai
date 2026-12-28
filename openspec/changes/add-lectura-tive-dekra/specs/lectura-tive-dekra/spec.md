## ADDED Requirements

### Requirement: Solo el vendedor sube la tarjeta TIVE
El sistema DEBE (SHALL) permitir subir la tarjeta TIVE de DEKRA solo al vendedor dueño del anuncio (o a ADMIN), al
publicar y después desde «Mis anuncios», y DEBE (MUST) guardar el archivo original como evidencia privada.

#### Scenario: El taller no sube
- **WHEN** un usuario del taller aliado intenta subir una tarjeta TIVE
- **THEN** la solicitud se rechaza y el taller solo puede ver la tarjeta en la captura de la inspección

#### Scenario: Envío con evidencia
- **WHEN** el vendedor envía una foto de la tarjeta
- **THEN** el archivo se guarda en el bucket privado con una clave hecha de ids y la tarjeta queda en revisión

### Requirement: Lectura agnóstica al medio y tolerante a OCR
El sistema DEBE (SHALL) leer el texto de un PDF con las reglas de Motoria y una foto o PDF escaneado con el puerto de
IA, normalizando ambos con las mismas reglas, y NO DEBE (MUST NOT) llamar a servicios externos en demo ni en pruebas.

#### Scenario: Valor en la línea siguiente
- **WHEN** el texto trae «Odómetro actual» y en la línea siguiente «101 275 Km»
- **THEN** el odómetro actual leído es 101275

#### Scenario: VIN con letras mal leídas
- **WHEN** el VIN trae una «I» o una «O» que el OCR confundió
- **THEN** se lee como 1 o 0 y el VIN queda de 17 caracteres sin I, O ni Q

#### Scenario: Foto en demo
- **WHEN** el vendedor sube una foto y el proveedor de IA es el stub
- **THEN** la vista previa muestra una tarjeta ficticia determinista marcada como leída a partir de la foto

### Requirement: Validaciones con mensajes en «usted»
El sistema DEBE (SHALL) validar la tarjeta contra el anuncio con resultado OK, ALERTA o ERROR y mensajes en «usted».

#### Scenario: Placa distinta
- **WHEN** la placa de la tarjeta no coincide con la del vehículo del anuncio
- **THEN** la validación de placa es ERROR y pide verificar que subió la tarjeta de este vehículo

#### Scenario: Más km en DEKRA que los declarados
- **WHEN** DEKRA registró más kilómetros que los declarados en el anuncio, más la tolerancia
- **THEN** la validación es ALERTA de posible alteración del odómetro

#### Scenario: Odómetro hacia atrás
- **WHEN** el odómetro actual es menor que el anterior
- **THEN** la validación es ERROR

#### Scenario: Resultado incoherente
- **WHEN** la tarjeta dice «Favorable» y tiene un defecto GRAVE o MUY GRAVE
- **THEN** la validación de coherencia es ERROR

### Requirement: Clasificación configurable de los defectos
El sistema DEBE (SHALL) clasificar los defectos por su calificación con un efecto configurable y reutilizar el motivo
MECHANICAL_RISK para suspender el sello.

#### Scenario: Leve
- **WHEN** la tarjeta solo tiene defectos LEVE
- **THEN** el resultado es «Favorable con defectos leves», en ámbar, y la RTV cuenta como vigente

#### Scenario: Grave
- **WHEN** la tarjeta tiene un defecto GRAVE y fecha máxima de reinspección
- **THEN** se muestra en rojo «Requiere nueva inspección DEKRA» con esa fecha y la RTV no cuenta como vigente

#### Scenario: Muy grave
- **WHEN** la tarjeta confirmada tiene un defecto MUY GRAVE
- **THEN** el sello se suspende con el motivo MECHANICAL_RISK

### Requirement: Solo cuenta lo confirmado por el analista
El sistema DEBE (SHALL) mostrar al analista la imagen y los datos lado a lado para corregir y confirmar, y solo la
tarjeta confirmada DEBE (MUST) contar para el anuncio, el semáforo y el sello.

#### Scenario: Confirmación
- **WHEN** el analista confirma la tarjeta con los datos corregidos
- **THEN** la RTV del anuncio queda «verificada con tarjeta TIVE» y el sello se recalcula

#### Scenario: El vendedor no se revisa a sí mismo
- **WHEN** el vendedor intenta confirmar su propia tarjeta desde el backoffice
- **THEN** la solicitud se rechaza

### Requirement: Fuente sin logos
El sistema DEBE (SHALL) mostrar la tarjeta confirmada en la ficha, en la captura del taller y en el informe impreso
con «Fuente: tarjeta TIVE de DEKRA» y NO DEBE (MUST NOT) usar logos de DEKRA, MOPT ni COSEVI.

#### Scenario: Ficha pública
- **WHEN** un comprador abre la ficha de un anuncio publicado con tarjeta confirmada
- **THEN** ve el resultado, la vigencia, los defectos y las mediciones, sin placa, VIN ni número de tarjeta
