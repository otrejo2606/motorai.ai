## ADDED Requirements

### Requirement: Condiciones publicadas para comparar
El sistema DEBE (SHALL) permitir al banco (en su portal) y al ADMIN registrar por producto los años de tasa fija, la referencia y el margen posteriores, si incluye el traspaso, el seguro, la multa por pago anticipado, la opción de compra del leasing y la vigencia, y DEBE registrar la fecha de la última actualización.

#### Scenario: Periodo fijo sin referencia
- **WHEN** el banco guarda 3 años de tasa fija sin referencia ni margen
- **THEN** el sistema rechaza el producto con un error de validación

#### Scenario: Condiciones vencidas
- **WHEN** la vigencia de un producto ya pasó
- **THEN** el producto no aparece en la comparación

### Requirement: Comparación transparente
El sistema DEBE (SHALL) aplicar todos los productos activos y vigentes al mismo precio, prima, plazo y moneda, indicar si cada uno califica y por qué no, con la corrección que lo haría calificar y su cuota, y ordenar primero los que califican según el criterio elegido (costo total, cuota, tasa o prima mínima). NO DEBE (MUST NOT) ordenar por pagos de los bancos.

#### Scenario: Prima insuficiente
- **WHEN** la persona compara con 20 % de prima y un producto exige 30 %
- **THEN** el producto aparece al final con «requiere 30 %» y la cuota que tendría con 30 %

#### Scenario: Ahorro
- **WHEN** tres productos califican
- **THEN** la comparación muestra como ahorro la diferencia entre el costo total más caro y el más barato de esos tres

### Requirement: Costo total con traspaso y fase variable
El sistema DEBE (SHALL) calcular el costo total como cuotas + comisión + traspaso estimado cuando el banco no lo incluye (+ opción de compra en leasing), y estimar la fase posterior al periodo fijo con la referencia vigente registrada en el backoffice más el margen, marcándola como estimación.

#### Scenario: Traspaso no incluido
- **WHEN** un producto no incluye el traspaso
- **THEN** su costo total suma el traspaso estimado y la tarjeta muestra «Traspaso no incluido · + monto aprox.»

### Requirement: Estimación del traspaso por arancel de referencia
El sistema DEBE (SHALL) estimar los honorarios del traspaso por los tramos del arancel de referencia del Colegio de Abogados sobre el mayor entre el precio y el valor fiscal, con el mínimo de referencia, más IVA, impuesto de traspaso, registro y timbres, con valores administrables por versión con vigencia y fuente.

#### Scenario: Base de 30 millones
- **WHEN** la base es ₡30 000 000
- **THEN** los honorarios sin IVA son ₡471 250

#### Scenario: Base pequeña
- **WHEN** la base es ₡2 000 000
- **THEN** los honorarios son el mínimo de referencia de ₡60 500

### Requirement: Solicitud al banco elegido
El sistema DEBE (SHALL) enviar la solicitud solo al banco del producto que la persona eligió en la comparación, con los requisitos de la solicitud de precalificación.

#### Scenario: Solicitar desde el detalle
- **WHEN** la persona abre el detalle de un producto que califica y confirma la solicitud
- **THEN** solo ese banco recibe la solicitud
