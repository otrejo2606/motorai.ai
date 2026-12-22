## ADDED Requirements

### Requirement: Valor fiscal interno por vehículo
El sistema DEBE (SHALL) guardar el valor fiscal de cada vehículo en colones con su fecha y su fuente (CREDID, NOTARY o
DEMO) y NO DEBE (MUST NOT) mostrarlo al público, al dueño en el portal, en la ficha del anuncio ni en APIs públicas.

#### Scenario: Credid trae el valor fiscal como texto
- **WHEN** la respuesta de Credid trae el campo configurado con «₡7.500.000,50»
- **THEN** se guarda 7 500 000,50 colones con fuente CREDID y la fecha del día

#### Scenario: Campo no configurado
- **WHEN** `motoria.vehicle.registry.credid.fiscal-value-field` está vacío
- **THEN** la consulta funciona igual y no se guarda ningún valor fiscal

#### Scenario: Valor del notario
- **WHEN** el notario guarda los términos del expediente con un valor fiscal
- **THEN** ese valor queda en el vehículo con fuente NOTARY

### Requirement: Estadísticas agregadas de desviación
El sistema DEBE (SHALL) ofrecer al BACKOFFICE y al ADMIN, con auditoría, la desviación entre el valor de mercado
(precio publicado, de cierre real o de referencia, en colones) y el valor fiscal por grupo, sin vehículos, placas ni
valores fiscales individuales.

#### Scenario: Grupo con pocas muestras
- **WHEN** un grupo tiene menos de 5 vehículos
- **THEN** la respuesta trae solo su cantidad, sin mediana, percentiles ni promedio, y la página lo marca «pocas muestras»

#### Scenario: Atípico evidente
- **WHEN** un cociente mercado/fiscal está fuera de [0,1; 10]
- **THEN** se excluye de las cifras y se suma a los excluidos informados

#### Scenario: Otro rol
- **WHEN** un SELLER o un NOTARY pide `/backoffice/fiscal-values/statistics`
- **THEN** recibe 403; sin sesión, 401

### Requirement: Aviso al notario por precio bajo
El sistema DEBE (SHALL) avisar a la notaría y a Motoria, sin bloquear, cuando el precio pactado queda por debajo del
valor fiscal y del percentil 25 de vehículos similares, o por debajo de la proporción configurada del valor fiscal.

#### Scenario: Precio al 80 % del fiscal
- **WHEN** el precio pactado es el 80 % del valor fiscal y el P25 de vehículos similares es 1,05
- **THEN** el expediente muestra el aviso con el porcentaje, la mediana esperada y la cantidad de casos
