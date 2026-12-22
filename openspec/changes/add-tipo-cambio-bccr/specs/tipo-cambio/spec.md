## ADDED Requirements

### Requirement: Tasa diaria del BCCR
El sistema DEBE (SHALL) guardar por fecha el tipo de cambio de referencia de compra y venta del BCCR, cargarlo a
diario y rellenar los días que falten de los últimos 90 en una sola consulta, sin duplicar fechas.

#### Scenario: Carga diaria
- **WHEN** corre el job de las 18:20 (hora de Costa Rica) y el BCCR ya publicó la tasa de mañana
- **THEN** quedan guardadas las tasas de hoy y de mañana con fuente BCCR

#### Scenario: Hueco al arrancar
- **WHEN** el backend arranca y faltan los últimos 5 días
- **THEN** se consulta al BCCR una sola vez por indicador desde el primer día que falta hasta mañana

#### Scenario: Sin credenciales
- **WHEN** no están `MOTORIA_BCCR_EMAIL` o `MOTORIA_BCCR_TOKEN`
- **THEN** el job no llama al BCCR, lo deja en el log y el backend arranca normalmente

#### Scenario: Respuesta hostil
- **WHEN** la respuesta trae una declaración DOCTYPE o entidades externas
- **THEN** se rechaza sin resolverlas y la carga queda como fallida

### Requirement: Tasa vigente con respaldo
Las conversiones colón/dólar DEBEN (SHALL) usar la venta vigente (la de hoy o la última anterior) y, sin ninguna tasa
cargada, el valor configurado; NO DEBEN (MUST NOT) recalcular la tasa guardada en operaciones ya registradas.

#### Scenario: Fin de semana
- **WHEN** hoy es domingo y la última tasa cargada es la del viernes
- **THEN** se usa la del viernes y se muestra su fecha

#### Scenario: Sin tasas
- **WHEN** la tabla está vacía
- **THEN** financiamiento, venta asistida, gama alta y el simulador de seguros usan su valor configurado

### Requirement: Fluctuación en la ficha
La ficha de un anuncio con precio DEBE (SHALL) mostrar el equivalente en la otra moneda con la fecha y la fuente y,
para precios en dólares, cuánto cambió el equivalente en colones frente a hace 30 días solo por el tipo de cambio.

#### Scenario: Precio en dólares
- **WHEN** un carro cuesta $20 000, la venta de hoy es ₡512,50 y la de hace 30 días ₡516,75
- **THEN** se lee «≈ ₡10 250 000 hoy · ₡85 000 menos que hace 30 días por el tipo de cambio» y «Tipo de cambio de
  referencia del BCCR del …, venta»

#### Scenario: Datos del demo
- **WHEN** la tasa vigente tiene fuente DEMO
- **THEN** se lee «Tipo de cambio de ejemplo (demo)» y nunca «del BCCR»

### Requirement: Backoffice del tipo de cambio
BACKOFFICE y ADMIN DEBEN (SHALL) poder ver el historial y el estado de la última carga, «Cargar ahora» y registrar una
tasa manual; las escrituras quedan en el registro de auditoría y nadie más puede usarlas.

#### Scenario: Comprador
- **WHEN** un usuario BUYER llama `POST /backoffice/exchange-rates/load`
- **THEN** recibe 403 y no se consulta al BCCR

#### Scenario: Tasa manual inverosímil
- **WHEN** el backoffice registra una venta de ₡5060
- **THEN** recibe 400 `FX_RATE_INVALID`
