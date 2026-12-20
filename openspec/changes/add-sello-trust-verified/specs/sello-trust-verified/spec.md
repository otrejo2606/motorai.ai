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
El sistema DEBE (SHALL) negar el sello ante una alerta crítica y DEBE (MUST) mostrar siempre las observaciones menores junto al sello.

#### Scenario: Gravamen en el registro
- **WHEN** el registro reporta una prenda o un embargo que bloquea el traspaso
- **THEN** el sello queda `BLOCKED` con el código `REGISTRY_PLEDGE` o `REGISTRY_SEIZURE`

#### Scenario: Alerta de fraude o daño estructural
- **WHEN** la inspección tiene una alerta de VIN distinto, odómetro alterado o un daño `STRUCTURAL` sin descartar
- **THEN** el sello queda `BLOCKED`

#### Scenario: Observación menor
- **WHEN** la inspección registra un rayón leve o una diferencia de color de severidad media
- **THEN** el sello puede estar `ACTIVE` y la observación se muestra junto a él

#### Scenario: Alerta descartada
- **WHEN** el analista descartó la alerta
- **THEN** la alerta no cuenta para el sello

### Requirement: Exposición del sello
El sistema DEBE (SHALL) exponer el estado del sello y el vencimiento de cada revisión en el resumen y el detalle del anuncio y en la verificación pública del certificado, y NO DEBE (MUST NOT) publicar los motivos críticos a terceros.

#### Scenario: Público
- **WHEN** un comprador consulta un anuncio con el sello bloqueado
- **THEN** ve el estado `BLOCKED` y las fechas de las revisiones, sin los motivos críticos

#### Scenario: Backoffice
- **WHEN** un operador abre la revisión del anuncio
- **THEN** ve el estado, las tres revisiones, las observaciones y los motivos críticos, y puede recalcular el sello
