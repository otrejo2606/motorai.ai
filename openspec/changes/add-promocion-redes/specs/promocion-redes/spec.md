## ADDED Requirements

### Requirement: Vista previa al compartir un anuncio
El sistema DEBE (SHALL) responder a los robots de vista previa de redes y mensajería con el título, precio, datos clave
y foto de portada de un anuncio publicado, y NO DEBE (MUST NOT) incluir datos personales del vendedor ni la placa.

#### Scenario: Enlace pegado en WhatsApp
- **WHEN** alguien comparte el enlace de un anuncio publicado y WhatsApp pide la página
- **THEN** recibe HTML con `og:title`, `og:description`, `og:image` y `og:url` del anuncio

#### Scenario: Anuncio no publicado
- **WHEN** el robot pide un anuncio vendido, pausado o inexistente
- **THEN** recibe una página genérica de Motoria con estado 404

#### Scenario: Texto con marcado
- **WHEN** el título del anuncio contiene `<script>` o comillas
- **THEN** el HTML lo muestra escapado y no se ejecuta

### Requirement: Destacado pagado
El sistema DEBE (SHALL) permitir al vendedor destacar un anuncio publicado por un plan de días con tarifa configurada,
cobrado antes de activarse, y mostrarlo rotulado como "Destacado" en una franja propia sin cambiar el orden de la
búsqueda ni las recomendaciones.

#### Scenario: Destacado pagado
- **WHEN** el vendedor elige el plan de 7 días, acepta la tarifa y el pago se confirma
- **THEN** el anuncio queda destacado 7 días y aparece en `GET /listings/featured`

#### Scenario: Plan sobre un destacado vigente
- **WHEN** el anuncio ya está destacado hasta una fecha y se paga otro plan
- **THEN** el nuevo plan empieza al terminar el vigente

#### Scenario: Anuncio de otro vendedor
- **WHEN** un usuario pide destacar un anuncio que no es suyo
- **THEN** recibe 403 y no se abre ningún cobro

#### Scenario: Anuncio despublicado antes del pago
- **WHEN** el pago llega y el anuncio ya no está publicado
- **THEN** la promoción no se activa y el cobro se reembolsa

#### Scenario: Orden de la búsqueda
- **WHEN** un comprador busca con cualquier orden
- **THEN** los anuncios destacados no suben por estar destacados; solo llevan el rótulo

### Requirement: Piezas para redes con aprobación humana
El sistema DEBE (SHALL) preparar las imágenes y el texto de una publicación por red social a partir de un anuncio
publicado, y NO DEBE (MUST NOT) publicarla sin que una persona del backoffice la apruebe.

#### Scenario: Destacado con redes
- **WHEN** se paga un destacado
- **THEN** se crea un borrador por cada red configurada y sus imágenes se generan en segundo plano

#### Scenario: Publicación manual
- **WHEN** no hay API configurada para la red
- **THEN** el backoffice descarga las imágenes, copia el texto y marca la pieza publicada con su URL

#### Scenario: Publicación sin aprobar
- **WHEN** se intenta publicar una pieza en borrador
- **THEN** se responde `SOCIAL_POST_INVALID_STATE` y nada sale a la red

#### Scenario: Falla de la API externa
- **WHEN** la API de Meta o TikTok rechaza la publicación
- **THEN** la pieza queda `FAILED` con el motivo, sin exponer credenciales, y se puede reintentar o publicar a mano
