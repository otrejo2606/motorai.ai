## ADDED Requirements

### Requirement: Solo el ADMIN administra los logos de las marcas
El sistema DEBE (SHALL) permitir subir, reemplazar, quitar, mostrar y retirar el logo de una marca solo a ADMIN, y
DEBE (MUST) registrar cada cambio en el registro de auditoría del catálogo.

#### Scenario: Otro rol no puede
- **WHEN** un usuario BACKOFFICE intenta subir, quitar o retirar un logo
- **THEN** la solicitud se rechaza con 403 y nada cambia

#### Scenario: Subida
- **WHEN** el ADMIN sube un SVG válido para Toyota
- **THEN** el archivo saneado queda en el bucket público con una clave nueva hecha del código de la marca, el logo
  queda visible en el portal y se registra `UPLOAD_MAKE_LOGO`

### Requirement: Validación y saneamiento del archivo
El sistema DEBE (SHALL) aceptar solo SVG, PNG o WEBP de hasta 200 KB y 2048 px por lado, reconocidos por su contenido,
y NO DEBE (MUST NOT) guardar un SVG con contenido activo o referencias externas.

#### Scenario: SVG malicioso
- **WHEN** el SVG trae `<script>`, un atributo `onload`, `foreignObject`, un enlace externo o una entidad en el DOCTYPE
- **THEN** se rechaza con `CATALOG_LOGO_INVALID` y no se guarda nada

#### Scenario: Metadatos del editor
- **WHEN** el SVG trae metadatos y atributos de Inkscape
- **THEN** se guardan solo los elementos de dibujo, con las mismas formas y colores

#### Scenario: Archivo grande
- **WHEN** el archivo pesa más de 200 KB
- **THEN** se rechaza con `CATALOG_LOGO_INVALID`

### Requirement: Retirar un logo sin tocar código
El sistema DEBE (SHALL) permitir al ADMIN retirar un logo del portal sin borrarlo, y el catálogo público NO DEBE
(MUST NOT) devolver la URL de un logo retirado.

#### Scenario: Logo retirado
- **WHEN** el ADMIN apaga «Mostrar en el portal» de una marca
- **THEN** `/catalog/makes` devuelve la marca sin `logoUrl` y el portal muestra solo su nombre

### Requirement: Logos en el portal sin sugerir alianza
El portal DEBE (SHALL) mostrar los logos solo para identificar los vehículos, a su color original sobre fondo blanco,
y DEBE (MUST) mostrar en el pie el aviso «Las marcas y logotipos pertenecen a sus respectivos dueños; su uso es solo
para identificar los vehículos y productos.».

#### Scenario: Buscar por marca
- **WHEN** el visitante abre el inicio
- **THEN** ve «Buscar por marca» con las marcas de más anuncios primero (o las más comunes en Costa Rica sin conteo),
  y al tocar una llega a la búsqueda filtrada por esa marca

#### Scenario: Marca sin logo
- **WHEN** una marca no tiene logo activo
- **THEN** su tarjeta es igual a las demás y muestra solo el nombre

#### Scenario: Filtro de la búsqueda
- **WHEN** el visitante abre el filtro «Marca»
- **THEN** ve un logo de 20 px junto al nombre de las marcas que lo tienen activo
