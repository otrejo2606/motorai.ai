## ADDED Requirements

### Requirement: Páginas legibles por buscadores
El sistema DEBE (SHALL) servir a los robots de búsqueda HTML con los datos públicos de cada anuncio publicado y de las páginas por marca, modelo y provincia, con título, descripción, URL canónica y datos estructurados de schema.org, y NO DEBE (MUST NOT) mostrar placa, VIN ni datos del vendedor.

#### Scenario: Google visita un anuncio
- **WHEN** Googlebot pide `/listings/{id}` de un anuncio publicado
- **THEN** recibe HTML con título, precio, ficha, fotos y un bloque `Car` con `Offer`, sin redirección

#### Scenario: Página sin anuncios
- **WHEN** un robot pide una marca, modelo o provincia sin anuncios publicados
- **THEN** recibe 404 con `noindex`

### Requirement: Sitemap y robots.txt
El sistema DEBE (SHALL) publicar `/sitemap.xml` con la portada, las páginas por marca, modelo y provincia con anuncios, y los anuncios publicados con su última modificación, y `/robots.txt` que bloquee la API y las áreas privadas y apunte al sitemap.

#### Scenario: Anuncio vendido
- **WHEN** un anuncio deja de estar publicado
- **THEN** sale del sitemap y su página para robots responde 404

### Requirement: Metadatos en el portal
El portal DEBE (SHALL) poner título, descripción y URL canónica en la portada, la búsqueda y cada anuncio, y `noindex` en las áreas privadas.

#### Scenario: Persona que llega desde Google a una página de marca
- **WHEN** una persona abre `/carros/toyota`
- **THEN** ve la búsqueda filtrada por esa marca
