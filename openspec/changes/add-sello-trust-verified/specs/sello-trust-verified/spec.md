## ADDED Requirements

### Requirement: Otorgamiento del sello Motoria Trust Verified
El sistema DEBE (SHALL) mostrar el sello «Motoria Trust Verified» en un anuncio solo cuando la consulta registral, la inspección con IA y la revisión mecánica de un taller aliado están completas y vigentes y no hay alertas críticas.

#### Scenario: Tres revisiones vigentes
- **WHEN** el registro se consultó hace 2 días, la inspección con IA y la revisión mecánica se hicieron hace 10 días, el anuncio tiene un certificado vigente y no hay alertas críticas
- **THEN** el sello está `ACTIVE` y vence cuando vence la primera revisión

#### Scenario: Falta una revisión
- **WHEN** el anuncio solo tiene la inspección remota con IA y nunca tuvo revisión mecánica
- **THEN** el sello queda `INCOMPLETE` y el distintivo no se muestra

#### Scenario: Certificado revocado
- **WHEN** el certificado del anuncio fue revocado o venció
- **THEN** las inspecciones no cuentan para el sello

### Requirement: Vencimiento automático de cada revisión
El sistema DEBE (SHALL) vencer cada revisión por separado (registro 7 días, IA 30 días, mecánica 30 días, configurables) y DEBE (MUST) ocultar el distintivo en cuanto vence cualquiera, aunque la tarea programada no haya corrido.

#### Scenario: Vence la consulta registral
- **WHEN** pasan 7 días desde la consulta registral
- **THEN** el sello pasa a `EXPIRED` y el distintivo desaparece

#### Scenario: Vence la inspección con IA
- **WHEN** pasan 30 días desde la inspección con IA
- **THEN** el sello pasa a `EXPIRED`

#### Scenario: Vence la revisión mecánica
- **WHEN** pasan 30 días desde la revisión mecánica
- **THEN** el sello pasa a `EXPIRED`

#### Scenario: Aviso al vendedor
- **WHEN** la tarea programada encuentra que el sello de un anuncio publicado dejó de estar activo
- **THEN** el vendedor recibe un aviso `TRUST_SEAL_EXPIRED` una sola vez, con la revisión que venció

### Requirement: Alertas críticas y observaciones menores
El sistema DEBE (SHALL) suspender el sello ante una alerta crítica y DEBE (MUST) mostrar siempre las observaciones menores junto al sello.

#### Scenario: Gravamen en el registro
- **WHEN** el registro reporta una prenda o un embargo que bloquea el traspaso
- **THEN** el sello queda `SUSPENDED` por `REGISTRY_IMPEDIMENT` con el código `REGISTRY_PLEDGE` o `REGISTRY_SEIZURE`

#### Scenario: Alerta de fraude o daño estructural
- **WHEN** la inspección tiene una alerta de VIN distinto, odómetro alterado o un daño `STRUCTURAL` sin descartar
- **THEN** el sello queda `SUSPENDED`

#### Scenario: Observación menor
- **WHEN** la inspección registra un rayón leve o una diferencia de color de severidad media
- **THEN** el sello puede estar `ACTIVE` y la observación se muestra junto a él

#### Scenario: Alerta descartada
- **WHEN** el analista descartó la alerta
- **THEN** la alerta no cuenta para el sello

### Requirement: Exposición del sello
El sistema DEBE (SHALL) exponer el estado del sello y el vencimiento de cada revisión en el resumen y el detalle del anuncio y en la verificación pública del certificado, y NO DEBE (MUST NOT) publicar los motivos críticos a terceros.

#### Scenario: Público
- **WHEN** un comprador consulta un anuncio con el sello suspendido
- **THEN** ve el estado `SUSPENDED`, los motivos en lenguaje claro y las fechas de las revisiones, sin los códigos críticos

#### Scenario: Backoffice
- **WHEN** un operador abre la revisión del anuncio
- **THEN** ve el estado, las tres revisiones, las observaciones y los motivos críticos, y puede recalcular el sello

### Requirement: Suspensión del sello
El sistema DEBE (SHALL) suspender el sello, en un estado distinto de vencido y de no obtenido, cuando hay un motivo de revisión profesional, y DEBE (MUST) derivar el caso a la cola «Sellos suspendidos» del backoffice.

#### Scenario: VIN que no coincide
- **WHEN** la última inspección tiene la alerta `VIN_MISMATCH` sin descartar, o la foto del VIN del anuncio no coincide con el Registro
- **THEN** el sello queda `SUSPENDED` por `VIN_MISMATCH` y no se muestra

#### Scenario: Riesgo mecánico crítico del taller
- **WHEN** la última inspección en taller tiene una alerta o un daño crítico, o falla un punto de la lista que limita el nivel
- **THEN** el sello queda `SUSPENDED` por `MECHANICAL_RISK`

#### Scenario: Impedimento registral
- **WHEN** el Registro reporta un gravamen, embargo, anotación o colisión, o quien vende no figura como titular
- **THEN** el sello queda `SUSPENDED` por `REGISTRY_IMPEDIMENT`

#### Scenario: Daño nuevo después de la última revisión
- **WHEN** el backoffice reporta un daño con una nota, o la última inspección de una modalidad reporta un daño que la anterior de la misma modalidad no tenía
- **THEN** el sello queda `SUSPENDED` por `NEW_DAMAGE`

#### Scenario: Aviso y cola
- **WHEN** el sello pasa a `SUSPENDED`
- **THEN** el anuncio aparece en «Sellos suspendidos» (la suspensión más antigua primero) y el vendedor recibe un aviso una sola vez

#### Scenario: Reactivación por revisión
- **WHEN** una revisión nueva ya no muestra el motivo (o una inspección se decide después del reporte de daño)
- **THEN** la suspensión se cierra y el sello vuelve a evaluarse con las tres revisiones

#### Scenario: Reactivación por el backoffice
- **WHEN** el backoffice levanta la suspensión con una nota
- **THEN** los códigos de ese momento dejan de suspender y se muestran como observaciones; un código crítico nuevo vuelve a suspender

#### Scenario: Rayón documentado
- **WHEN** la evidencia tiene un rayón leve documentado
- **THEN** el sello sigue `ACTIVE` y el rayón se muestra como observación

### Requirement: Alcance del sello
El texto del sello DEBE (MUST) decir que describe la evidencia revisada a una fecha y que no garantiza el estado futuro del vehículo ni la ausencia de accidentes.

#### Scenario: Panel del sello
- **WHEN** alguien abre el sello en la ficha
- **THEN** lee el aviso de alcance junto a las revisiones

### Requirement: Módulos con fecha, fuente y color con significado
La ficha del anuncio, el informe de inspección y el informe compartible DEBEN (SHALL) mostrar cada módulo (Registro, Carrocería con IA, Inspección mecánica y Cierre notarial si aplica) con fecha, fuente y un estado escrito: verde solo para revisión completa sin observaciones, ámbar para observaciones, rojo para alertas críticas y gris para pendiente.

#### Scenario: Rayón en una puerta
- **WHEN** la IA detectó un rayón en la puerta delantera derecha
- **THEN** el módulo Carrocería con IA está en ámbar con «Con observaciones», el hallazgo dice panel, tipo, quién lo detectó, la fecha y enlaza la foto

#### Scenario: Falta evidencia
- **WHEN** un módulo no tiene revisión o la revisión venció
- **THEN** el módulo está en gris y dice «Pendiente» y por qué

#### Scenario: Color sin texto
- **WHEN** se dibuja cualquier módulo
- **THEN** el color va acompañado del estado escrito y de un icono
