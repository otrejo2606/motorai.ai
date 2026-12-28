## ADDED Requirements

### Requirement: Instantánea diaria del mercado
El sistema DEBE (SHALL) guardar cada día, en la zona `America/Costa_Rica`, una instantánea por marca, modelo, año y
categoría con anuncios activos, precio mediano, promedio, p10 y p90 en colones, kilometraje mediano, vendidos en el
periodo, último precio publicado mediano de los vendidos y días publicados medianos.

#### Scenario: El trabajo corre dos veces el mismo día
- **WHEN** la instantánea del día ya existe y el trabajo vuelve a correr
- **THEN** no se escriben filas nuevas ni se duplican

#### Scenario: El servicio arrancó después de la hora programada
- **WHEN** falta la instantánea de hoy
- **THEN** la recuperación la toma y la marca como CATCH_UP

#### Scenario: Anuncio en dólares
- **WHEN** un anuncio está en dólares
- **THEN** su precio entra convertido a colones con el tipo de cambio de referencia vigente, y la fila dice cuántos se convirtieron y con qué tipo de cambio

### Requirement: Trayectoria de precio por anuncio
El sistema DEBE (SHALL) guardar una fila por anuncio y día cuando cambian su precio, su moneda o su estado, y NO DEBE
(MUST NOT) exponerla en APIs públicas.

#### Scenario: Cambio de precio
- **WHEN** un anuncio publicado cambia de precio
- **THEN** la siguiente corrida guarda el precio nuevo con la fecha del día

### Requirement: Consulta pública agregada
El sistema DEBE (SHALL) ofrecer `GET /bluebook?make=&model=&year=` sin sesión, con promedio, mediana, rango p10–p90,
kilometraje típico, cantidad de anuncios usados, tendencia frente a 30 y 90 días, origen del dato y nivel de muestra, y
NO DEBE (MUST NOT) incluir identificadores de anuncios, placas, vendedores ni valor fiscal.

#### Scenario: Muestra suficiente
- **WHEN** hay al menos `motoria.bluebook.min-sample` anuncios publicados con precio
- **THEN** la respuesta es OK con las cifras redondeadas y su nivel de muestra

#### Scenario: Muestra insuficiente
- **WHEN** hay menos anuncios que el mínimo
- **THEN** la respuesta es INSUFFICIENT_DATA, sin ninguna cifra de precio, con la cantidad de anuncios y los años disponibles

#### Scenario: Solo precios de referencia
- **WHEN** no hay muestra suficiente pero existen precios de referencia vigentes
- **THEN** la respuesta es REFERENCE_ONLY y trae un solo agregado de las referencias (rango o promedio, cantidad y la fecha más reciente), aparte de las cifras de anuncios, sin el nombre de ninguna fuente
- **AND** la página lo muestra como «Precio de referencia Motoria», dice «basada en referencias de mercado» y no da un número de anuncios publicados en Motoria para esa cifra

#### Scenario: Cuota diaria agotada
- **WHEN** un cliente supera la cuota diaria `bluebook`
- **THEN** recibe 429

#### Scenario: Sin historia suficiente
- **WHEN** no hay instantánea cercana a hace 30 o 90 días
- **THEN** el cambio correspondiente llega vacío y la página lo dice

### Requirement: Página «¿Cuánto vale su carro?»
El portal DEBE (SHALL) ofrecer `/guia-de-precios` con selectores marca → modelo → año, y páginas por modelo y por año
con cifras, barra de rango, dispersión, tendencia, kilometraje típico, «Ver anuncios» hacia la búsqueda filtrada y
«Publique el suyo», en español e inglés, y DEBE decir que es una referencia basada en anuncios de Motoria y no un avalúo.

#### Scenario: Página indexable
- **WHEN** un modelo y año tienen muestra suficiente
- **THEN** su página tiene título, descripción, canónica y migas, y aparece en el sitemap

#### Scenario: Página sin cifra
- **WHEN** no hay muestra suficiente
- **THEN** la página dice «Datos insuficientes», muestra lo que sí se sabe, lleva `noindex` y no está en el sitemap

### Requirement: Origen de los datos
El sistema DEBE (SHALL) construir la guía solo con anuncios de Motoria y con precios de referencia importados en el
backoffice con fuente y fecha, y NO DEBE (MUST NOT) recopilar de forma automática anuncios de otros portales. Las referencias de mercado de terceros se cargan como importación puntual desde el backoffice, se muestran al público como «Precio de referencia Motoria» sin contarse como anuncios de Motoria, y su uso queda pendiente de revisión legal antes del lanzamiento.

### Requirement: La fuente de los precios de referencia no es pública
El sistema NO DEBE (MUST NOT) mostrar ni entregar al público el nombre de la fuente de los precios de referencia
importados (`ai.reference_price.source_name`): ni en la guía `/guia-de-precios`, ni en su HTML para buscadores, ni en
la API pública (`GET /bluebook`, `GET /pricing/listings/{id}/fair-price`). El público DEBE (SHALL) ver la cifra como
«Precio de referencia Motoria» (estimación propia), con su fecha y la nota de método «Calculado por Motoria con
anuncios publicados en Motoria y referencias de mercado de anuncios públicos de terceros», más «No es un avalúo» y
«precio pedido, no de venta». El sistema NO DEBE (MUST NOT) afirmar que esas referencias son anuncios de Motoria ni
contarlas como «N anuncios publicados en Motoria». El nombre exacto de la fuente y su fecha DEBEN (SHALL) seguir
visibles en el backoffice (precios de referencia) y en la API de administración.

#### Scenario: API pública sin nombre de fuente
- **WHEN** alguien consulta `GET /bluebook` o el precio justo de un anuncio
- **THEN** la respuesta no trae `sourceName`, `references` ni `referenceSources`

#### Scenario: Cifra solo de referencias
- **WHEN** la cifra pública viene solo de referencias de mercado
- **THEN** el texto dice «basada en referencias de mercado» y no menciona un número de anuncios de Motoria

#### Scenario: Backoffice
- **WHEN** un administrador abre los precios de referencia
- **THEN** ve el nombre exacto de la fuente y su fecha

#### Scenario: Datos de demostración
- **WHEN** la historia incluye filas de la semilla demo
- **THEN** la respuesta lo marca y la página lo advierte

### Requirement: Cobertura en el backoffice
El sistema DEBE (SHALL) mostrar a BACKOFFICE y ADMIN qué modelos y años alcanzan la muestra mínima en la última
instantánea, y permitir al ADMIN volver a tomar la de hoy con registro de auditoría.

#### Scenario: Usuario sin rol
- **WHEN** alguien sin sesión pide la cobertura
- **THEN** recibe 401
