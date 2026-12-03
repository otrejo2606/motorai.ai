## ADDED Requirements

### Requirement: Compraventa con notario aliado en el anuncio
El sistema DEBE (SHALL) permitir que el vendedor dueño del anuncio marque «Incluir el traspaso con un notario aliado (escritura de compraventa e inscripción)» y elija quién paga honorarios y gastos (`SELLER`, `BUYER` o `SPLIT`), DEBE (MUST) exigir el pagador cuando se incluye el traspaso y NO DEBE (MUST NOT) guardar un pagador cuando no se incluye.

#### Scenario: Traspaso sin pagador
- **WHEN** el vendedor marca el traspaso incluido sin elegir quién paga
- **THEN** el sistema responde `LISTING_TRANSFER_PAYER_REQUIRED`

#### Scenario: Quitar el traspaso
- **WHEN** el vendedor desmarca el traspaso
- **THEN** el anuncio queda sin traspaso incluido y sin pagador

### Requirement: Insignia del traspaso en el detalle
El sistema DEBE (SHALL) mostrar en el detalle del anuncio la insignia «Traspaso con notario aliado incluido» y quién paga cuando el anuncio lo incluye, con un texto que aclara que el traspaso lo hace un notario aliado independiente, y NO DEBE (MUST NOT) decir que Motoria es notaría.

#### Scenario: Detalle con traspaso
- **WHEN** un visitante abre un anuncio con el traspaso incluido y pagado a medias
- **THEN** ve la insignia y el texto «Mitad cada parte»

### Requirement: Filtro y faceta de traspaso incluido
El sistema DEBE (SHALL) ofrecer en la búsqueda pública la bandera `notarialTransfer` como filtro y como faceta con su conteo, con fragmentos SQL fijos y parámetros, y NO DEBE (MUST NOT) exponer la placa completa en la búsqueda.

#### Scenario: Filtrar por traspaso incluido
- **WHEN** el comprador activa el filtro «Traspaso con notario aliado incluido»
- **THEN** solo ve anuncios publicados con el traspaso incluido y el conteo de la faceta coincide con el total

### Requirement: Paso de venta y citas en el asistente
El sistema DEBE (SHALL) incluir en el asistente de venta, después del equipamiento y antes de las fotos, un paso accesible (fieldset y legend, controles de 44 px, modo oscuro) donde el vendedor elige el traspaso y quién paga y declara su disponibilidad semanal y sus fechas bloqueadas en hora de Costa Rica.

#### Scenario: Guardar la disponibilidad
- **WHEN** el vendedor marca el sábado de 08:00 a 12:00, bloquea el 24 de diciembre y continúa
- **THEN** se guardan las condiciones de venta y la disponibilidad y el asistente pasa a las fotos

### Requirement: Agendar cita desde el detalle del anuncio
El sistema DEBE (SHALL) ofrecer en el detalle de un anuncio publicado el botón «Agendar cita para ver el vehículo», que pide iniciar sesión si hace falta, muestra los puntos seguros activos y las franjas libres agrupadas por día en hora de Costa Rica, y NO DEBE (MUST NOT) ofrecerlo al dueño del anuncio.

#### Scenario: Visitante sin sesión
- **WHEN** un visitante sin sesión abre el panel de agenda
- **THEN** ve el aviso para iniciar sesión y no ve las franjas

#### Scenario: Elegir punto y hora
- **WHEN** el comprador elige un punto seguro y una hora libre y envía
- **THEN** la cita queda `REQUESTED` y el portal le indica que Motoria la confirmará y que la verá en «Mis citas»
