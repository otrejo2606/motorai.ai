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
- **THEN** la respuesta es REFERENCE_ONLY y muestra cada fuente con su fecha, aparte de las cifras de anuncios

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
backoffice con fuente y fecha, y NO DEBE (MUST NOT) tomar anuncios de otros portales sin convenio o licencia.

#### Scenario: Datos de demostración
- **WHEN** la historia incluye filas de la semilla demo
- **THEN** la respuesta lo marca y la página lo advierte

### Requirement: Cobertura en el backoffice
El sistema DEBE (SHALL) mostrar a BACKOFFICE y ADMIN qué modelos y años alcanzan la muestra mínima en la última
instantánea, y permitir al ADMIN volver a tomar la de hoy con registro de auditoría.

#### Scenario: Usuario sin rol
- **WHEN** alguien sin sesión pide la cobertura
- **THEN** recibe 401
