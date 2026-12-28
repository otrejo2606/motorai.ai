# Design: promoción, destacados y redes sociales

## D1. Compartir con vista previa

- `GET /share/listings/{id}` (`@PermitAll`, `text/html`, `Cache-Control: public, max-age=300`). Solo anuncios
  `PUBLISHED`; si no, una página genérica de Motoria con 404. Todo texto se escapa como HTML.
- Etiquetas: `og:type=website`, `og:site_name`, `og:title` ("Toyota Corolla 2019 · ₡11 450 000"), `og:description`
  (kilometraje, transmisión, provincia y nivel de certificación vigente), `og:image` (portada pública, absoluta),
  `og:url` (`motoria.portal.base-url` + `/listings/{id}`), `twitter:card=summary_large_image`. Las personas que
  lleguen ahí siguen al anuncio con `<meta http-equiv="refresh">` y un enlace.
- nginx: en `/listings/{uuid}`, si el `User-Agent` es de un robot de vista previa, reescribe a
  `/api/share/listings/{uuid}`; cualquier otro recibe la SPA. No hay datos personales: lo mismo que ya es público.
- Portal: `ShareButtons` en el detalle. `navigator.share` si existe; WhatsApp (`https://wa.me/?text=`), Facebook
  (`https://www.facebook.com/sharer/sharer.php?u=`) y copiar enlace. Instagram y TikTok no tienen enlace web para
  compartir: en el teléfono los ofrece el menú nativo.

## D2. Destacados

- Planes (`PromotionPlan`): `FEATURED_7` (7 días) y `FEATURED_15` (15 días). Tarifas en
  `motoria.promotion.fee.featured-7` y `featured-15` (vacía: el plan no se ofrece), moneda `CRC`. Igual que en F1 y
  F2, el vendedor envía la tarifa que vio (`acceptedFee`) y se compara con la configurada.
- `POST /listings/{id}/promotions {plan, acceptedFee}`: solo el vendedor dueño y solo con el anuncio `PUBLISHED`.
  Crea `promotion.listing_promotion` en `AWAITING_PAYMENT` y abre el cobro en la misma transacción (D2 de
  `add-cobros-motoria`). Una promoción por pagar por anuncio (índice único parcial). Respuesta: la promoción con
  `chargeId` y `checkoutUrl`.
- Pagada (`PaidServicePort.onPaid`): pasa a `ACTIVE`, `starts_at` es el mayor entre ahora y el `featured_until`
  vigente del anuncio, `ends_at = starts_at + días`, y el anuncio guarda `featured_until = ends_at`
  (`ListingPromotionPort`). Si el anuncio ya no está publicado, `onPaid` devuelve `false` y el cobro se reembolsa.
  No pagada: `CANCELLED`.
- `ExpirePromotionsJob` pasa a `EXPIRED` las activas vencidas (solo estado; la visibilidad depende de la fecha).
- Visibilidad: `featuredUntil` en los DTO solo cuando es futuro. `GET /listings/featured?limit=` (máx. 12) devuelve
  anuncios publicados destacados ahora en orden aleatorio, para repartir la exposición. La búsqueda y su orden no
  cambian; `MarketListing.sponsored` pasa a ser "destacado ahora", que el asistente solo rotula (las reglas de
  recomendación no lo leen).

## D3. Piezas para redes

- `promotion.social_post`: anuncio, promoción (opcional), red (`INSTAGRAM`, `FACEBOOK`, `TIKTOK`), estado, texto,
  URLs públicas de las imágenes, quién la creó, revisó y publicó, id y URL externos, error.
- Estados: `PENDING_RENDER` → `DRAFT` → `APPROVED` → `PUBLISHED`; `REJECTED` (con motivo) desde `DRAFT` o
  `APPROVED`; `FAILED` si la API externa falla (se puede reintentar o publicar a mano). El texto solo se edita en
  `DRAFT`. Aprobar y publicar exigen sesión del backoffice: nada sale sin una persona (control de contenido).
- Origen: un destacado pagado crea un borrador por red de `motoria.promotion.social.networks`; el backoffice puede
  crear uno para cualquier anuncio publicado.
- `SocialPostRenderJob` (cada minuto) arma las imágenes de los `PENDING_RENDER`, fuera de la transacción del pago.
  "Regenerar" lo hace al momento.
- Imágenes (`SocialImageRenderer`, Java2D, JPEG): Instagram y Facebook 1080x1350 (4:5), TikTok 1080x1920 (9:16).
  Portada con barra de marca, precio, año, kilometraje y sello de certificación; hasta 3 fotos más; cierre con la ficha
  y "Míralo en Motoria". Se leen las fotos del anuncio con `MediaPort.readContent` (propósito `SOCIAL_POST`, queda en
  la bitácora de acceso) y se publican en el bucket público con `MediaPort.publishPublicImage` (`social/{post}/{n}.jpg`),
  porque las API de Meta y TikTok descargan la imagen desde una URL pública. Fuente Plus Jakarta Sans empaquetada (OFL)
  para no depender de las fuentes del sistema (la imagen Alpine no trae).
- Texto (`SocialCaptionBuilder`): título, precio, año y kilometraje, provincia, nivel de certificación, enlace al
  anuncio y etiquetas (`motoria.promotion.social.hashtags` más marca y modelo). Sin datos del vendedor ni placa.

## D4. Publicación

- Puerto `SocialPublisher` por red; `motoria.promotion.social.{instagram|facebook|tiktok}.publisher`:
  - `manual` (por defecto): el backoffice descarga las imágenes, copia el texto, publica en la app y marca la pieza
    publicada con su URL.
  - `meta` (Instagram y Facebook, Graph API `v21.0`): Instagram crea un contenedor por imagen
    (`is_carousel_item=true`), el carrusel (`media_type=CAROUSEL`, `children`, `caption`) y lo publica
    (`media_publish`); Facebook sube las fotos sin publicar (`/{page-id}/photos?published=false`) y crea el post con
    `attached_media`. Credenciales: `motoria.promotion.social.meta.{page-id,ig-user-id,access-token}`.
  - `tiktok` (Content Posting API): `POST /v2/post/publish/content/init/` con `media_type=PHOTO`,
    `source=PULL_FROM_URL` y `post_mode=DIRECT_POST`. TikTok procesa en diferido: se guarda el `publish_id` como id
    externo. Exige dominio verificado para `PULL_FROM_URL`.
- Fallo de la API: `FAILED` con el mensaje (sin tokens), y se puede reintentar o publicar a mano.

## D5. Seguridad y privacidad

- A01: promoción solo del vendedor dueño; piezas solo `BACKOFFICE` y `ADMIN`. A03: HTML de vista previa escapado.
  A04: monto desde configuración y aprobación humana antes de publicar. A05: tokens de Meta y TikTok solo en el gestor
  de secretos, nunca en respuestas ni registros. A10 (SSRF): las URL externas son fijas por configuración; la imagen
  sale del almacenamiento propio, nunca de una URL del cliente.
- ISO 27001 A.8.15: cada cambio de estado de una pieza queda auditado (`@Audited`) con quién y cuándo.
- Ley 8968: las piezas y la vista previa muestran solo lo que el anuncio ya publica; nunca nombre, teléfono ni placa.
  Las fotos ya pasaron el difuminado de placas y caras del flujo de captura.

## D6. Pendiente del dueño

Montos de los planes; cuentas de Instagram Business ligada a una página de Facebook y app de Meta aprobada
(`instagram_content_publish`, `pages_manage_posts`); cuenta de desarrollador de TikTok con Content Posting API
aprobada y dominio verificado; texto legal del rótulo "Destacado" (puerta 0.7 de `add-comparador-precio`).
