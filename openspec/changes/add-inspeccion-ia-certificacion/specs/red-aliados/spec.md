## MODIFIED Requirements

### Requirement: Registro y habilitación de aliados
El sistema DEBE (SHALL) gestionar aliados (autolavados, talleres, centros de fotografía) con datos legales, ubicación, horarios, servicios ofrecidos, capacidad diaria y sesiones simultáneas, y estado `PENDING`, `ACTIVE`, `SUSPENDED`; solo un `ADMIN` DEBE (MUST) aprobar un aliado, y solo con documentos verificados y capacitación en el protocolo; solo un aliado `ACTIVE` recibe citas.

#### Scenario: Aliado nuevo
- **WHEN** un taller completa su registro
- **THEN** queda `PENDING` hasta que un administrador confirme sus documentos y su capacitación

#### Scenario: Aprobación sin capacitación
- **WHEN** el administrador intenta aprobar un aliado sin marcar la capacitación en el protocolo
- **THEN** el sistema rechaza la aprobación con `PARTNER_APPROVAL_INCOMPLETE`

### Requirement: Agenda de sesiones
El sistema DEBE (SHALL) permitir al vendedor ver las franjas libres de un aliado activo según su horario, sus sesiones simultáneas y su capacidad diaria, y reservar una sin exceder el cupo aun con reservas simultáneas; la reserva publica `inspection.scheduled`. Los recordatorios quedan diferidos hasta elegir proveedor de notificaciones.

#### Scenario: Agendar sesión
- **WHEN** el vendedor elige un aliado y un horario libre
- **THEN** el sistema reserva el cupo, la inspección pasa a `SCHEDULED` y publica `inspection.scheduled`

#### Scenario: Franja llena
- **WHEN** el vendedor elige una franja sin cupo
- **THEN** el sistema responde `PARTNER_SLOT_FULL` y no crea la cita

### Requirement: Captura certificada en el aliado
El sistema DEBE (SHALL) dar al operador del aliado (rol `PARTNER` y operador activo del aliado de la cita) una pantalla de captura que siga el protocolo paso a paso y guarde con cada foto su identidad, la ubicación y la precisión del dispositivo, y DEBE (MUST) otorgar el sello de aliado solo si todas las fotos se tomaron dentro de la zona del aliado.

#### Scenario: Captura fuera del local
- **WHEN** la ubicación de una foto está fuera del radio del aliado más la precisión informada
- **THEN** el sistema marca `CAPTURE_OUTSIDE_PARTNER` y la inspección no recibe el sello de aliado

#### Scenario: Operador de otro aliado
- **WHEN** un operador intenta capturar fotos de una cita de otro aliado
- **THEN** el sistema responde `INSPECTION_OPERATOR_NOT_ALLOWED`

### Requirement: Revisión física complementaria
El sistema DEBE (SHALL) permitir al operador de un aliado con servicio de revisión mecánica registrar la lista de verificación configurable por país (motor, transmisión, frenos, suspensión, escáner OBD y demás puntos activos) y los códigos OBD activos, que se suman al informe y limitan el nivel según la regla configurada.

#### Scenario: Escáner con códigos de falla
- **WHEN** el taller registra más códigos OBD activos que los permitidos para `MOTORIA_CERTIFIED`
- **THEN** el informe los muestra con su descripción, se marca `OBD_ACTIVE_CODES` y el nivel máximo queda en `PARTNER_INSPECTED`

### Requirement: Calidad y liquidación del aliado
El sistema DEBE (SHALL) medir por periodo la calidad de cada aliado (sesiones completadas, ausencias, cancelaciones, duración promedio y proporción de fotos rechazadas) y avisar al administrador cuando la proporción de fotos rechazadas supere el umbral. La liquidación de la participación del aliado queda diferida hasta que exista el cobro (F5).

#### Scenario: Aliado bajo el umbral de calidad
- **WHEN** el porcentaje de fotos rechazadas de un aliado supera el umbral en el periodo con el mínimo de sesiones configurado
- **THEN** el sistema marca la alerta de calidad, publica `partner.quality.alert` y el administrador puede suspender nuevas citas
