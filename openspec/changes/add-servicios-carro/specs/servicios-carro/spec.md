## ADDED Requirements

### Requirement: Precio por tamaño del vehículo
Cada servicio reservable DEBE (SHALL) tener precio por tamaño del vehículo; con un vehículo elegido, el portal DEBE
mostrar el precio para su tamaño y la tabla de los demás. El tamaño se deriva de la carrocería según design.md D2.

#### Scenario: SUV grande de Mi Garaje
- **WHEN** el cliente entra a `/servicios` con su pickup de Mi Garaje
- **THEN** ve «Tamaño: SUV grande o pickup» y cada oferta con el precio para ese tamaño y la tabla de los otros

#### Scenario: SUV sin asientos conocidos
- **WHEN** el carro es un SUV y no se conoce el número de asientos
- **THEN** el tamaño es SUV y el cliente puede cambiarlo a mano

### Requirement: Reserva pagada en la agenda del aliado
Una reserva DEBE ocupar una hora libre de la agenda del aliado y cobrarse en línea con el monto calculado por el
servidor; sin pago, la hora DEBE liberarse.

#### Scenario: Hora ocupada
- **WHEN** el cliente reserva una hora que ya no tiene cupo
- **THEN** recibe un error de agenda y no se abre ningún cobro

#### Scenario: Cobro vencido
- **WHEN** vence el cobro de una reserva pendiente
- **THEN** la reserva queda vencida y la hora vuelve a estar libre

### Requirement: Cotización de latonería con fotos
El cliente DEBE poder pedir cotización con 3 a 6 fotos propias (o el daño de su informe de inspección) y su cantón; la
solicitud DEBE llegar solo a talleres aliados cercanos, que responden precio, plazo y garantía.

#### Scenario: Comparar y agendar
- **WHEN** tres talleres respondieron y el cliente elige uno con una hora libre
- **THEN** se reserva con el precio cotizado, se abre el cobro y las otras respuestas quedan «no elegidas»

#### Scenario: Fotos ajenas
- **WHEN** la solicitud trae una foto de otro usuario
- **THEN** se rechaza con `SERVICES_QUOTE_PHOTOS`

#### Scenario: Aliado ajeno
- **WHEN** un aliado intenta ver o responder una solicitud que no le llegó
- **THEN** recibe 404

### Requirement: Pack mixto todo o nada
Un pack con productos y servicios DEBE pagarse en un solo cobro y solo completo, con la cita de cada servicio; el
descuento (máx. 25 %) DEBE salir de la comisión de Motoria.

#### Scenario: Falta una cita
- **WHEN** el cliente compra el pack sin elegir la cita de uno de sus servicios
- **THEN** recibe `SERVICES_PACK_INCOMPLETE` y no se cobra nada

#### Scenario: Una hora se ocupa al comprar
- **WHEN** una de las horas ya no está libre al confirmar la compra
- **THEN** no se coloca ningún pedido ni se abre el cobro

### Requirement: Polarizado sin límites inventados
El portal NO DEBE (MUST NOT) afirmar límites legales del polarizado; solo PUEDE (MAY) mostrar un texto informativo que
cargue el ADMIN con su fuente.

#### Scenario: Sin texto
- **WHEN** el ADMIN no cargó texto
- **THEN** el portal indica que consulte la normativa vigente con el aliado, sin cifras

#### Scenario: Texto sin fuente
- **WHEN** el ADMIN guarda un texto sin fuente
- **THEN** se rechaza con `SERVICES_SETTINGS_INVALID`

### Requirement: Wrap con aviso del Registro
Las ofertas de wrap DEBEN pedirse por cotización con color y acabado y mostrar que el aliado indica si debe
actualizarse el dato ante el Registro, sin asesoría legal en la plataforma.

#### Scenario: Pedir wrap
- **WHEN** el cliente elige color y acabado publicados por el aliado y envía la solicitud
- **THEN** la cotización llega solo a ese aliado

### Requirement: Autorización y cuotas
Reservas, cotizaciones y fotos DEBEN ser visibles solo para su dueño (404 para ids ajenos); las solicitudes de
cotización y reservas DEBEN tener cuota diaria; los cambios del backoffice DEBEN auditarse y los parámetros solo los
cambia un ADMIN.

#### Scenario: Cuota diaria
- **WHEN** el cliente supera 5 solicitudes de cotización en el día
- **THEN** recibe 429 `DAILY_QUOTA_EXCEEDED`
