## ADDED Requirements

### Requirement: Devolver un anuncio al vendedor
El backoffice DEBE (SHALL) poder devolver un anuncio en `PENDING_REVIEW` al vendedor con un motivo obligatorio de hasta 400 caracteres. El anuncio DEBE (MUST) volver a borrador, conservar el pago de la publicación y notificar al vendedor.

#### Scenario: Devolver con motivo
- **WHEN** el analista devuelve un anuncio en revisión con el motivo «La foto del odómetro está borrosa»
- **THEN** el anuncio queda en `DRAFT`, el vendedor recibe la notificación `LISTING_RETURNED` con el motivo y un enlace al asistente, y al reenviarlo no paga de nuevo

#### Scenario: Sin motivo
- **WHEN** el analista intenta devolver un anuncio sin motivo
- **THEN** el sistema responde `LISTING_RETURN_REASON_REQUIRED`

#### Scenario: Anuncio propio
- **WHEN** el analista intenta revisar su propio anuncio
- **THEN** el sistema responde `LISTING_SELF_REVIEW_FORBIDDEN`

### Requirement: Revisión completa antes de publicar
El backoffice NO DEBE (MUST NOT) ofrecer publicar desde la bandeja; la decisión se toma en la ficha completa del anuncio.

#### Scenario: Revisar desde la bandeja
- **WHEN** el analista pulsa «Revisar» en la bandeja de anuncios
- **THEN** ve fotos, vehículo, precio, estado de la publicación, descripción, mantenimiento y equipamiento, y las acciones Publicar y Devolver al vendedor
