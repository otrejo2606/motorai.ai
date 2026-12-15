## ADDED Requirements

### Requirement: Condiciones cargadas por los bancos
El sistema DEBE (SHALL) permitir registrar bancos aliados y, por banco, líneas de crédito con moneda, tasa anual fija o variable, prima mínima, plazo mínimo y máximo, tope de endeudamiento y comisión de formalización, y opcionalmente montos, antigüedad máxima del vehículo y meses mínimos de empleo.

#### Scenario: El banco cambia su tasa
- **WHEN** un operador del banco cambia la tasa de su línea de crédito
- **THEN** las simulaciones siguientes usan la tasa nueva y las solicitudes ya enviadas conservan la suya

### Requirement: Tabla de amortización
El sistema DEBE (SHALL) calcular la cuota fija por sistema francés y mostrar la tabla de amortización completa con interés, abono a capital y saldo de cada mes, terminando en saldo cero.

#### Scenario: Tabla de 60 meses
- **WHEN** el comprador pide la tabla de un préstamo a 60 meses
- **THEN** recibe 60 filas cuyo abono a capital suma el monto del préstamo

### Requirement: Comparativa entre bancos
El sistema DEBE (SHALL) mostrar todas las líneas de crédito lado a lado con la misma prima y el mismo plazo, en la moneda del anuncio, con cuota, tasa, comisión, intereses, costo del crédito (intereses más comisión) y total pagado, ordenables por cuota, costo o tasa, y marcar la menor cuota y el menor costo total entre las que cumplen las condiciones del banco.

#### Scenario: Un banco presta en dólares
- **WHEN** el anuncio está en colones y una línea de crédito es en dólares
- **THEN** la comparativa convierte sus montos con el tipo de cambio de referencia y los marca como aproximados

### Requirement: Perfil financiero mínimo
El sistema DEBE (SHALL) pedir al comprador solo ingresos, gastos, pagos de deudas actuales, tipo de ingreso y meses en el trabajo para medir su capacidad de endeudamiento, y NO DEBE (MUST NOT) pedir variables protegidas.

#### Scenario: Capacidad por banco
- **WHEN** un comprador con perfil simula la compra de un carro
- **THEN** cada línea de crédito indica si la cuota le alcanza, le alcanza justo o supera su capacidad, con su ratio de endeudamiento y, si supera, la prima que haría falta

### Requirement: Solicitud con requisitos
El sistema DEBE (SHALL) enviar una solicitud de precalificación solo con identidad verificada, perfil financiero, consentimiento de envío a entidades financieras y las condiciones del producto cumplidas, y solo al banco elegido.

#### Scenario: Sin consentimiento
- **WHEN** el comprador pide la precalificación sin haber otorgado el consentimiento
- **THEN** el sistema responde `CREDIT_CONSENT_REQUIRED` y no envía nada

#### Scenario: El banco preaprueba
- **WHEN** el operador del banco preaprueba la solicitud con una tasa y un plazo
- **THEN** el comprador recibe el aviso y ve las condiciones ofrecidas en sus solicitudes
