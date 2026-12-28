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

### Requirement: Solicitud calificada
El sistema DEBE (SHALL) marcar una solicitud como calificada solo si tiene vehículo, monto, prima disponible, plazo, identidad nivel 2, consentimiento para enviarla a entidades financieras y un teléfono válido de Costa Rica, y DEBE guardar el resultado con sus motivos para el banco y el backoffice.

#### Scenario: Teléfono inválido
- **WHEN** un comprador con un teléfono que no es de Costa Rica envía una solicitud
- **THEN** la solicitud se envía al banco pero queda no calificada con el motivo `INVALID_PHONE`

#### Scenario: Duplicada dentro de la ventana
- **WHEN** el mismo comprador vuelve a enviar una solicitud para el mismo vehículo y banco dentro de la ventana de atribución
- **THEN** la nueva queda no calificada con el motivo `DUPLICATE`

#### Scenario: Contacto previo documentado
- **WHEN** el banco documenta con nota y evidencia, dentro del plazo, que ya tenía contacto con la persona por ese vehículo
- **THEN** la solicitud deja de ser calificada con el motivo `PRIOR_CONTACT` y no causa remuneración

### Requirement: Aceptación y formalización por el banco
El sistema DEBE (SHALL) permitir al banco aceptar una solicitud calificada o rechazarla como no calificada con motivo, y reportar después si el crédito se formalizó (monto desembolsado y fecha) o se canceló.

#### Scenario: Rechazo sin motivo
- **WHEN** el banco rechaza una solicitud calificada sin escribir el motivo
- **THEN** el sistema no registra el rechazo

#### Scenario: El comprador ve la formalización
- **WHEN** el banco reporta el crédito formalizado
- **THEN** el comprador ve en «Mis solicitudes de crédito» la fecha y el monto desembolsado, sin ninguna remuneración

### Requirement: Remuneración según el convenio
El sistema DEBE (SHALL) causar la remuneración del banco según la única modalidad activa de su convenio firmado y vigente, en USD, y solo dentro de la ventana de atribución.

#### Scenario: Por solicitud
- **WHEN** un banco con convenio por solicitud a USD 25 acepta una solicitud calificada dentro de la ventana
- **THEN** se causan USD 25 para la liquidación del mes

#### Scenario: Por desembolso con mínimo y máximo
- **WHEN** un banco con convenio por desembolso al 0,85 % formaliza un crédito de USD 8 000
- **THEN** se causan USD 100, el mínimo, en lugar de USD 68

#### Scenario: Fuera de la ventana
- **WHEN** el banco formaliza el crédito 40 días después de la solicitud con una ventana de 30 días
- **THEN** no se causa remuneración

#### Scenario: Anticipo descontado
- **WHEN** una solicitud ya causó una tarifa por solicitud y luego se formaliza bajo un convenio por desembolso
- **THEN** la comisión por desembolso descuenta lo ya causado y nunca queda negativa

### Requirement: Liquidación mensual
El sistema DEBE (SHALL) liquidar cada mes cerrado por banco, con el detalle por solicitud, y enviarla a OmniaBrain para facturar.

#### Scenario: Día 1 del mes
- **WHEN** llega el día 1 y un banco tiene remuneración causada el mes anterior
- **THEN** se genera su liquidación con el código MOT, la fecha, la modalidad y el monto de cada solicitud, y se encola `settlement.ready`

#### Scenario: Conciliación
- **WHEN** el backoffice marca conciliada una liquidación
- **THEN** queda con la fecha, la persona y la nota, y ya no se puede volver a conciliar

### Requirement: Seguro incluido en el préstamo
El sistema NO DEBE (MUST NOT) atribuir una póliza del cotizador de seguros para el mismo comprador y vehículo dentro de la ventana cuando el banco reportó que el préstamo incluye seguro, salvo que haya evidencia de que es otra póliza.

#### Scenario: Póliza sin evidencia
- **WHEN** se emite una póliza para un comprador cuyo préstamo formalizado incluye seguro del mismo vehículo
- **THEN** la póliza no se atribuye y queda el motivo `LOAN_INCLUDES_INSURANCE`

