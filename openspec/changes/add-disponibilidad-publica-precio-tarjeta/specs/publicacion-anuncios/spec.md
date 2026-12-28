## MODIFIED Requirements

### Requirement: Agendar cita desde el detalle del anuncio
El sistema DEBE (SHALL) mostrar en el detalle de un anuncio publicado, a la vista y sin botón de abrir, el bloque «Agendar una cita para ver el vehículo» con los puntos seguros activos, una tira con los días que tienen franjas libres y, debajo, solo las franjas del día elegido agrupadas en mañana, tarde y noche, en hora de Costa Rica, también a visitantes sin sesión; DEBE (SHALL) dejar elegido el primer punto seguro de la lista ordenada por cercanía para que las horas libres salgan sin clics; DEBE (MUST) pedir iniciar sesión solo para confirmar la cita, conservando el punto y la hora elegidos; y NO DEBE (MUST NOT) ofrecerlo al dueño del anuncio.

#### Scenario: Visitante sin sesión
- **WHEN** un visitante sin sesión abre la ficha de un anuncio publicado
- **THEN** ve el bloque con los puntos seguros, el primero elegido y sus horas libres, y el botón «Iniciar sesión para confirmar la cita»

#### Scenario: Elegir el día
- **WHEN** el visitante pulsa otro día en la tira de días
- **THEN** ve solo las horas libres de ese día, agrupadas en mañana, tarde y noche, y la hora que había elegido en otro día se quita

#### Scenario: Confirmar después de iniciar sesión
- **WHEN** el visitante elige un punto y una hora, pulsa «Iniciar sesión para confirmar la cita» e inicia sesión
- **THEN** vuelve al bloque de la ficha con el mismo punto y la misma hora elegidos y la elección guardada se borra del navegador

#### Scenario: Elegir punto y hora
- **WHEN** el comprador con sesión elige un punto seguro y una hora libre y envía
- **THEN** la cita queda `REQUESTED` y el portal le indica que Motoria la confirmará y que la verá en «Mis citas»

#### Scenario: Anuncio propio
- **WHEN** el vendedor abre la ficha de su propio anuncio
- **THEN** ve el aviso de que es su anuncio y no ve el bloque de citas

## ADDED Requirements

### Requirement: Lecturas públicas de la agenda
El sistema DEBE (SHALL) responder sin sesión la lista de puntos seguros activos (`GET /safe-points`) y las franjas libres de un anuncio publicado en un punto (`GET /appointments/listings/{listingId}/slots`), NO DEBE (MUST NOT) incluir en esas respuestas datos del vendedor ni de otras personas (teléfonos, correos, identificadores) y DEBE (MUST) seguir exigiendo sesión para pedir una cita y para el resto de las operaciones de citas.

#### Scenario: Lectura anónima
- **WHEN** una petición sin token pide `GET /safe-points` o las franjas libres de un anuncio publicado
- **THEN** el sistema responde 200 con punto, horario, zona y horas, sin datos del vendedor

#### Scenario: Pedir la cita sin sesión
- **WHEN** una petición sin token envía `POST /appointments`
- **THEN** el sistema responde 401 y no crea ninguna cita
