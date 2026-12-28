## ADDED Requirements

### Requirement: Informe del vehículo con fuente, fecha y estado por sección
El sistema DEBE (SHALL) entregar un informe por vehículo cuyas secciones (Registro, VIN, retiros de fábrica, historial en Estados Unidos, multas y revisión técnica, historial en Motoria, kilometraje saludable, precio y costo) indiquen cada una su fuente, la fecha de la consulta y un estado `DISPONIBLE`, `SIN_DATOS` o `NO_CONSULTADO`. NO DEBE (MUST NOT) afirmar que un vehículo no tuvo accidentes o choques.

#### Scenario: Fuente que no existe
- **WHEN** se pide el informe de cualquier vehículo
- **THEN** la sección de multas y partes trae `NO_CONSULTADO` con fuente `COSEVI` y motivo `NO_PUBLIC_SERVICE`, y la del historial en Estados Unidos `NO_CONSULTADO` con motivo `PROVIDER_NOT_CONTRACTED`

#### Scenario: Datos registrales sin confirmar
- **WHEN** no hay nombres de campo configurados para traspasos, fecha de inscripción, anotación por colisión o anotaciones
- **THEN** esos datos llegan `SIN_DATOS` y el portal muestra «Sin datos disponibles de esta fuente»

#### Scenario: Sin clasificar colisiones
- **WHEN** una anotación menciona una colisión y no hay palabras clave configuradas
- **THEN** el texto se muestra tal cual a quien puede verlo y no se marca como colisión

### Requirement: Control de acceso del informe
El sistema DEBE (MUST) respetar el acceso de la función por la que se llega y responder 404 a lo que no es del lector.

#### Scenario: Visitante en un anuncio publicado
- **WHEN** un visitante pide `GET /vehicle-reports/listings/{id}` de un anuncio publicado
- **THEN** recibe el informe sin placa completa (solo el último dígito), con el VIN enmascarado, solo atributos públicos y sin el texto de gravámenes ni anotaciones

#### Scenario: Anuncio no publicado
- **WHEN** alguien que no es el vendedor ni del backoffice pide el informe de un anuncio en borrador, en revisión o vendido
- **THEN** la respuesta es 404 `VEHICLE_REPORT_NOT_FOUND`

#### Scenario: Orden o carro ajeno
- **WHEN** un usuario pide el informe de una verificación o de un carro de Mi garaje que no es suyo
- **THEN** la respuesta es 404

#### Scenario: Placa anotada en Mi garaje
- **WHEN** el dueño de un carro de Mi garaje no hizo la consulta registral ni tiene una verificación entregada de esa placa
- **THEN** el Registro y el VIN llegan `NO_CONSULTADO` (`REGISTRY_REQUIRES_VERIFICATION`) y no se listan anuncios de otros vendedores

### Requirement: VIN y retiros de fábrica
El sistema DEBE (SHALL) validar el VIN antes de consultar, usar solo las URL configuradas y guardar la respuesta para no repetir la consulta durante `vin.cache-days`.

#### Scenario: VIN de otro mercado
- **WHEN** el VIN no tiene 17 caracteres válidos o su dígito verificador no calcula
- **THEN** no se llama a la NHTSA y la sección queda `SIN_DATOS`

#### Scenario: Retiros
- **WHEN** el VIN se decodifica con marca, modelo y año
- **THEN** se listan los retiros publicados para ese modelo y año y el portal avisa que corresponden al mercado de Estados Unidos y pueden no aplicar en Costa Rica

#### Scenario: Fuente caída o apagada
- **WHEN** la NHTSA no responde o está desactivada
- **THEN** el informe se entrega igual, con la sección `NO_CONSULTADO`

### Requirement: Inconsistencia de kilometraje
El sistema DEBE (SHALL) marcar una inconsistencia cuando un kilometraje registrado (anuncio, inspección o tarjeta de revisión técnica) es menor que uno anterior por más de la tolerancia.

#### Scenario: Anuncio posterior con menos kilómetros
- **WHEN** un vehículo se publicó con 148 000 km y después con 96 000 km
- **THEN** el informe muestra la inconsistencia con ambas lecturas, sus fechas y la diferencia

### Requirement: Kilometraje declarado frente a la tarjeta de revisión técnica
El sistema DEBE (SHALL) comparar el kilometraje declarado en el anuncio con el odómetro de la tarjeta de revisión técnica (DEKRA) que entregó el vendedor, considerando el tiempo transcurrido desde la fecha de la revisión, y mostrar el resultado con su fuente como un dato por verificar. NO DEBE (MUST NOT) afirmar que el odómetro fue alterado, ni tratar como hecho una tarjeta que un analista no ha confirmado, ni consultar a DEKRA o COSEVI.

#### Scenario: Declarado menor que la tarjeta
- **WHEN** el kilometraje declarado es menor que el de la tarjeta confirmada por más de la tolerancia configurada
- **THEN** el informe dice «Inconsistencia: el kilometraje declarado es menor que el registrado en la revisión técnica del dd/mm/aaaa» y el chip del anuncio dice «Kilometraje por verificar» en lugar de la clasificación

#### Scenario: Declarado coherente
- **WHEN** el declarado es igual o mayor que el de la tarjeta y la diferencia cabe en lo que el vehículo pudo recorrer desde la revisión
- **THEN** el informe dice «Coherente con la revisión técnica»

#### Scenario: Aumento inusual
- **WHEN** el declarado supera al de la tarjeta en más de la tolerancia más `mileage-max-km-per-year` por los años transcurridos
- **THEN** el informe muestra el aviso «Revise el dato», dice que el máximo anual es una referencia general, y el chip conserva su clasificación

#### Scenario: Odómetro actual menor que el anterior
- **WHEN** la tarjeta confirmada trae un odómetro actual menor que el anterior
- **THEN** el informe lo marca como inconsistencia por verificar y el chip dice «Kilometraje por verificar»

#### Scenario: Sin tarjeta
- **WHEN** no hay una tarjeta confirmada con odómetro
- **THEN** la comparación llega `SIN_DATOS` y el portal muestra «Sin datos disponibles de esta fuente»

#### Scenario: Tarjeta sin confirmar
- **WHEN** la tarjeta del anuncio todavía espera al analista
- **THEN** solo el vendedor y el backoffice ven la comparación, marcada «leída automáticamente, sin confirmar», y no cambia el chip ni la gráfica

#### Scenario: Inconsistencia del historial
- **WHEN** el historial en Motoria tiene un kilometraje posterior menor que uno anterior
- **THEN** el chip del anuncio también dice «Kilometraje por verificar»

#### Scenario: Sin bloqueo automático
- **WHEN** hay una inconsistencia de kilometraje
- **THEN** el anuncio no se bloquea ni se suspende el sello por ello; el analista ve la alerta al revisar el anuncio y decide

### Requirement: Kilometraje saludable
El sistema DEBE (SHALL) ubicar el kilometraje frente al rango esperado para la edad (`SUSPICIOUSLY_LOW`, `LOW`, `EXPECTED`, `HIGH`) usando solo datos de Motoria, del grupo más específico al más general, y decir con qué se comparó, con cuántos vehículos, el kilometraje típico y los km por año.

#### Scenario: Muestra suficiente del mismo modelo y año
- **WHEN** hay al menos `min-sample` anuncios de la misma marca, modelo y año
- **THEN** `basis = MODEL_YEAR` y el portal dice «frente a N {marca} {modelo} {año} publicados en Motoria»

#### Scenario: Muestra insuficiente
- **WHEN** ningún grupo alcanza el mínimo
- **THEN** `basis = CONFIGURED_AVERAGE` y el portal lo presenta como estimación general, no como estadística oficial

#### Scenario: Casos límite
- **WHEN** el vehículo es del año en curso, o falta el año o el kilometraje
- **THEN** no se clasifica como bajo ni sospechoso en el primer caso, y no hay conclusión en los otros

### Requirement: El precio de referencia se presenta como estimación de Motoria
En las vistas públicas del informe y de la ficha (sección de precio y costo, precio justo y comparación de precios) el
sistema DEBE (SHALL) presentar la cifra como una estimación propia de Motoria, con su fecha y la nota de método
«Calculado por Motoria con anuncios publicados en Motoria y referencias de mercado de anuncios públicos de terceros»,
y decir que no es un avalúo y que parte de precios pedidos, no de precios de venta. NO DEBE (MUST NOT) mostrar ni
entregar en la API pública el nombre de la fuente de los precios de referencia importados
(`ai.reference_price.source_name`), ni afirmar que esas referencias son anuncios de Motoria, ni contarlas como
«N anuncios publicados en Motoria». Esta regla prevalece, para esos precios, sobre la de indicar la fuente de cada
sección: la fuente pública de la sección de precio es «Motoria». El nombre exacto de la fuente sigue visible en el
backoffice.

#### Scenario: Precio justo con referencias de mercado
- **WHEN** en el precio justo de un anuncio pesan referencias de mercado
- **THEN** la respuesta pública dice cuántas pesaron pero no trae el nombre de su fuente, y la ficha muestra la nota de método

#### Scenario: Cifra solo de referencias
- **WHEN** no hay anuncios comparables de Motoria y la cifra sale solo de referencias
- **THEN** el texto dice «basada en referencias de mercado» sin número de anuncios de Motoria

### Requirement: Comparación de precios con puntos anónimos
El sistema DEBE (SHALL) ofrecer `GET /pricing/listings/{id}/market-points` con solo precio en colones, año y kilometraje de los anuncios publicados de la misma marca y modelo. NO DEBE (MUST NOT) incluir identificadores de anuncio, placa ni vendedor.

#### Scenario: Muestra suficiente
- **WHEN** hay al menos `market-points.min-sample` comparables
- **THEN** `status = OK`, los puntos van ordenados por precio y se informa cuántos se convirtieron de dólares y con qué tipo de cambio

#### Scenario: Muestra insuficiente
- **WHEN** hay menos comparables que el mínimo
- **THEN** `status = INSUFFICIENT_DATA`, sin puntos, y el portal dice por qué no dibuja la gráfica
