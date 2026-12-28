# Diseño · add-captacion-mercado

## D1 Vigencia hasta la venta
- Estados: `PUBLISHED ⇄ PAUSED`, `PUBLISHED|PAUSED → SOLD`. `PAUSED` no aparece en búsqueda, ficha pública, destacados,
  alertas ni citas nuevas; el dueño lo ve en Mis anuncios.
- Campos en `listing.listing`: `availability_confirmed_at`, `availability_reminders`, `availability_reminded_at`,
  `paused_at`, `sold_at`, `sold_via` (`MOTORIA`, `ELSEWHERE`, `NOT_SAYING`), `previous_price`, `price_dropped_at`.
- `ListingAvailabilityJob` (cada 6 h): si la última confirmación (o la publicación) tiene más de
  `motoria.listing.availability.interval-days` (30) y el último recordatorio más de `reminder-gap-days` (7), envía un
  recordatorio; con `max-reminders` (2) sin respuesta y otro intervalo vencido, pausa. Confirmar, bajar el precio o
  reactivar reinicia el ciclo.
- Enlace de un clic: token HMAC-SHA256 (`listingId.action.expira`), secreto `MOTORIA_LISTING_AVAILABILITY_SECRET`,
  vigencia 21 días. El enlace abre una página del portal que muestra el anuncio y pide confirmar (un GET nunca cambia
  nada; los antivirus de correo abren los enlaces).

## D2 Notificaciones
- `notification.notification` (bandeja) y `notification.preference` (`email_enabled`, por defecto sí).
- `NotificationPort.notify(userId, type, title, body, link)` en el mismo commit que lo dispara; el correo se envía
  después del commit (`@Observes(during = AFTER_SUCCESS)`), con `quarkus-mailer`. Sin SMTP configurado el mailer
  queda en modo mock (solo log, sin datos personales). WhatsApp queda como puerta del dueño (API de WhatsApp Business).
- El texto del correo se arma con plantillas fijas y valores escapados; los enlaces son siempre del portal.

## D3 Favoritos, bajó de precio y vistas
- `listing.favorite (user_id, listing_id)`; `listing.listing_view_daily (listing_id, day, views)`.
- Vista contada en la ficha pública si quien mira no es el dueño; una por visitante y día (clave Redis con hash de
  IP + agente, 26 h). Fallo de Redis: no se cuenta (nunca rompe la ficha).
- `PUT /listings/{id}/price`: solo dueño, `PUBLISHED` o `PAUSED`. Si baja: guarda precio anterior, `price_dropped_at`,
  avisa a quienes lo tienen en favoritos (una vez por día por anuncio). Subir el precio borra el rótulo.

## D4 Alertas de búsqueda
- `listing.saved_search (id, user_id, name, params jsonb, active, last_checked_at, created_at)`; máximo 10 por usuario.
- `params` = los mismos parámetros de `GET /listings` (lista blanca); se validan al guardar con el parser de búsqueda.
- `SavedSearchAlertJob` (cada 15 min): búsqueda `NEWEST` con los filtros; anuncios con `publishedAt > last_checked_at`
  → una notificación con el total y el primero. Nunca avisa del anuncio propio.

## D5 Estadísticas del vendedor
- `GET /listings/{id}/stats` (dueño): vistas 7/30 días y serie diaria, favoritos, alertas que lo incluyen (aprox. no),
  promedio de vistas 30 días de anuncios publicados de la misma marca y modelo (o categoría si hay menos de 3), rango
  recomendado y posición del precio (%), destacado vigente.

## D6 Traer inventario
- `POST /listings/import/parse {text}`: parser de reglas (marca conocida del catálogo, año, precio ₡/$ y "millones",
  km, transmisión, combustible, provincia, negociable). Las URL del texto se ignoran: Motoria no descarga páginas de
  terceros. Devuelve sugerencias y avisos; el vendedor completa el asistente normal (placa, fotos guiadas).
- `POST /dealer/listings/import` (`DEALER`, `ADMIN`; CSV ≤ 1 MB, ≤ 200 filas): columnas `placa,precio,moneda,km,
  provincia,transmision,titulo,descripcion,negociable`. Cada fila en su transacción: registra la placa (puerto
  `VehicleRegistryPort.registerPlate`) y crea un BORRADOR. Respuesta por fila. Las fotos y la consulta registral se
  hacen después por anuncio, como siempre.

## D7 Referidos
- `usr.user_profile`: `referral_code` (8, único), `referred_by`, `referred_at`.
- `POST /me/referral {code}` solo si el perfil tiene menos de 30 días, no es su propio código y aún no tiene uno.
- Al primer anuncio publicado del referido (señal `ListingPublishedSignal.firstPublication`), quien invitó recibe un
  crédito de destacado de 7 días (`promotion.promotion_credit`, vence a 180 días), máximo
  `motoria.referral.max-rewards-per-month` (5).

## D8 Destacados gratis
- `promotion.listing_promotion.source`: `PAID`, `WELCOME`, `REFERRAL`, `CERTIFICATION`; fee 0 permitido salvo `PAID`.
- Bienvenida: primer anuncio publicado de un vendedor mientras `motoria.promotion.welcome.until` no haya pasado → 7
  días automáticos. Certificación en taller (`PARTNER_INSPECTED` o `MOTORIA_CERTIFIED`) → 7 días automáticos.
- Créditos: `GET /me/promotion-credits`, `POST /listings/{id}/promotions/redeem {creditId}`.
- Piezas para redes: solo para fuentes en `motoria.promotion.social.sources` (por defecto `PAID,CERTIFICATION`).

## D9 Resúmenes para redes
- `promotion.social_post`: `kind` (`LISTING`, `ROUNDUP`), `theme`, `listing_ids`; `listing_id` opcional.
- Temas: `CERTIFIED_WEEK`, `UNDER_BUDGET` (presupuesto configurable, ₡6 000 000), `NEW_THIS_WEEK`. Hasta 5 anuncios.
- `SocialRoundupJob` (lunes 7:00 hora de Costa Rica) crea un borrador por tema y red configurada; el backoffice también
  los crea con `POST /backoffice/social-posts/roundups {theme, network}`. Mismas reglas de aprobación.

## Contrato API (nuevo)
```
GET    /me/notifications?unreadOnly&page&size     → Page<Notification{id,type,title,body,link,createdAt,readAt}>
GET    /me/notifications/unread-count              → {count}
POST   /me/notifications/{id}/read                 → 204
POST   /me/notifications/read-all                  → 204
GET    /me/notification-preferences                → {emailEnabled}
PUT    /me/notification-preferences {emailEnabled} → {emailEnabled}

POST   /listings/{id}/availability/confirm         (dueño)  → ListingResponse
POST   /listings/{id}/reactivate                   (dueño, PAUSED) → ListingResponse
POST   /listings/{id}/sold {soldVia?}              (dueño, PUBLISHED|PAUSED) → ListingResponse
PUT    /listings/{id}/price {price}                (dueño, PUBLISHED|PAUSED) → ListingResponse
GET    /listing-availability/{token}               (público) → {listingId,title,price,currency,status,action,expiresAt}
POST   /listing-availability/{token} {soldVia?}    (público) → {listingId,status}
GET    /listings/{id}/stats                        (dueño) → ListingStats
POST   /listings/import/parse {text}               (SELLER, DEALER, ADMIN) → ParsedListing
POST   /dealer/listings/import (text/csv)          (DEALER, ADMIN) → ImportReport

PUT    /me/favorites/{listingId}                   → 204      DELETE /me/favorites/{listingId} → 204
GET    /me/favorites?page&size                     → Page<ListingSummary>
GET    /me/favorites/ids                           → [uuid]

GET    /me/saved-searches                          → [SavedSearch{id,name,params,active,createdAt,lastCheckedAt}]
POST   /me/saved-searches {name, params}           → SavedSearch (params: Record<string,string[]>)
PUT    /me/saved-searches/{id} {name?, active?}    → SavedSearch
DELETE /me/saved-searches/{id}                     → 204

GET    /me/referral                                → {code, link, invited, rewarded, maxRewardsPerMonth}
POST   /me/referral {code}                         → 204
GET    /me/promotion-credits                       → [Credit{id,days,source,status,expiresAt,createdAt}]
POST   /listings/{id}/promotions/redeem {creditId} → Promotion

POST   /backoffice/social-posts/roundups {theme, network} → SocialPost (kind ROUNDUP)
```
ListingSummary y ListingResponse suman: `previousPrice`, `priceDroppedAt`, `availabilityConfirmedAt`, `pausedAt`,
`soldVia`. `ListingStatus` suma `PAUSED`. Promotion suma `source`. SocialPost suma `kind`, `theme`, `listingIds`,
`listingId` opcional.
