## MODIFIED Requirements

### Requirement: Rango comparable
El sistema DEBE (SHALL) definir para cada anuncio publicado un conjunto comparable (misma categoría y carrocería, misma moneda y rango de precio, año y kilometraje, con parámetros configurables) y mostrar al comprador hasta N alternativas publicadas, distintas del propio anuncio, con el criterio usado; el orden de las alternativas NO DEBE (MUST NOT) depender de que un anuncio sea patrocinado.

#### Scenario: Comparables de un sedán
- **WHEN** el comprador abre un anuncio publicado de un sedán 2019
- **THEN** el sistema muestra hasta N sedanes publicados cercanos en precio, año y kilometraje, e indica el rango de precio, años y kilometraje usados

#### Scenario: Anuncio no publicado
- **WHEN** se piden las alternativas de un anuncio que no está publicado
- **THEN** el sistema responde `PRICING_LISTING_NOT_FOUND`

### Requirement: Precio justo explicado
El sistema DEBE (SHALL) estimar un rango de precio justo con un modelo trazable y versionado a partir de los anuncios propios publicados y vendidos (de los vendidos, el último precio publicado mientras no haya precio de cierre confiable, y lo DEBE decir) y de los precios de referencia vigentes cargados por un `ADMIN`, con un peso de la referencia que baja cuando hay más comparables propios; ajustar cada comparable por kilometraje, año, equipamiento y daños del peritaje con coeficientes configurables; indicar si el anuncio está bajo, dentro o sobre el rango; explicar los factores principales; y entregar SIEMPRE la confianza con su nivel.

#### Scenario: Pocos datos de mercado sin precios de referencia
- **WHEN** hay menos comparables propios que el mínimo configurado y no hay precios de referencia vigentes
- **THEN** el sistema no muestra rango, informa que faltan datos y entrega la confianza con nivel bajo

#### Scenario: Pocos datos de mercado con precios de referencia
- **WHEN** hay menos comparables propios que el mínimo configurado y hay precios de referencia vigentes
- **THEN** el sistema muestra el rango como "estimación con baja confianza", con nivel bajo, e informa el peso de los precios de referencia

#### Scenario: Vendidos sin precio de cierre
- **WHEN** entre los comparables hay anuncios vendidos
- **THEN** el sistema usa su último precio publicado y lo informa como factor

#### Scenario: Daños del peritaje
- **WHEN** el anuncio tiene una certificación vigente con daños severos
- **THEN** el centro del rango baja según el descuento configurado por severidad y el factor de daños aparece en la explicación

### Requirement: Comparativo lado a lado
El sistema DEBE (SHALL) permitir comparar de 2 a 4 anuncios publicados en ficha técnica, equipamiento, nivel de certificación, daños de la inspección y precio frente al rango justo, resaltando las diferencias; el consumo y el costo de mantenimiento DEBEN mostrarse solo si un `ADMIN` los cargó para esa marca, modelo y año (si no, "Sin dato"), y el costo de seguro y la cuota de crédito DEBEN mostrarse como "No disponible todavía" hasta F4 y F6. La lista para comparar DEBE poder armarse desde la búsqueda y el detalle.

#### Scenario: Comparar tres anuncios
- **WHEN** el comprador agrega tres anuncios al comparador
- **THEN** el sistema muestra la tabla con las diferencias resaltadas, seguro y crédito "No disponible todavía" y consumo "Sin dato" donde no hay datos cargados

#### Scenario: Un solo anuncio
- **WHEN** se pide comparar un solo anuncio o más de cuatro
- **THEN** el sistema responde `COMPARE_SIZE_INVALID`

### Requirement: Recomendación al comprador
El sistema DEBE (SHALL) ofrecer a un usuario autenticado un asistente que, a partir del presupuesto, el uso y las prioridades, recomiende anuncios publicados con sus razones a favor y en contra decididas por reglas versionadas; el modelo de lenguaje solo PUEDE (MAY) redactar la explicación de esas razones, su salida DEBE validarse y descartarse si cambia el orden, nombra otros anuncios, agrega números no entregados o habla de patrocinio, y entonces se usan textos fijos en el idioma del comprador. Un anuncio patrocinado DEBE rotularse y NO DEBE (MUST NOT) subir en el orden por serlo.

#### Scenario: Anuncio destacado en la recomendación
- **WHEN** un anuncio pagado aparece entre las recomendaciones
- **THEN** se rotula como patrocinado, su puesto es el mismo que tendría sin serlo y la explicación no lo presenta como el mejor por ese motivo

#### Scenario: El modelo agrega un dato
- **WHEN** el texto del modelo menciona un número que no se le entregó
- **THEN** el sistema descarta ese texto, entrega los textos fijos y registra la falla

#### Scenario: Sin proveedor de lenguaje
- **WHEN** el proveedor configurado es el `stub`
- **THEN** el sistema no llama al modelo y entrega las recomendaciones con los textos fijos

### Requirement: Trazabilidad de la recomendación
El sistema DEBE (SHALL) registrar cada recomendación y estimación de precio en `ai_inference` con las entradas por referencia, la versión de las reglas o del modelo, la salida, la explicación entregada y la confianza, y permitir a `BACKOFFICE` y `ADMIN` consultarlas.

#### Scenario: Auditoría de una recomendación
- **WHEN** un analista consulta por qué se recomendó un anuncio
- **THEN** el sistema muestra las entradas, el orden con sus razones y la explicación tal como se entregaron

#### Scenario: Comprador consulta la auditoría
- **WHEN** un usuario `BUYER` pide la lista de estimaciones y recomendaciones
- **THEN** el sistema responde 403

## ADDED Requirements

### Requirement: Precios de referencia auditados
El sistema DEBE (SHALL) permitir solo a un `ADMIN` cargar precios de referencia por marca, modelo, año, versión o rango de kilometraje, con fuente declarada, fecha y vigencia, y retirarlos sin editarlos, registrando quién cargó y quién retiró cada valor; y DEBE (SHALL) ofrecer un puerto para una fuente externa de precios que, mientras no exista, no aporta datos.

#### Scenario: Carga por un analista
- **WHEN** un usuario `BACKOFFICE` intenta cargar un precio de referencia
- **THEN** el sistema responde 403

#### Scenario: Corrección de un precio
- **WHEN** el `ADMIN` retira un precio de referencia y carga otro
- **THEN** el primero queda inactivo con quién y cuándo lo retiró, y las estimaciones siguientes usan solo el nuevo
