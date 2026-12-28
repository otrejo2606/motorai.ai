# Tasks

Marcas: (A) agente, (B) puerta del dueño. Migración: **V61** (rango F5, V60 a V79). Base: rama `feat/catalogo-vehiculos`.

## 0. Puertas del dueño

- [ ] 0.1 (B) (en el demo ya: 9900 y 16900) Montos de los planes: `MOTORIA_PROMOTION_FEE_FEATURED_7` y `MOTORIA_PROMOTION_FEE_FEATURED_15` (plan comercial: ₡9 900 y ₡16 900).
- [ ] 0.2 (B) Instagram Business ligada a una página de Facebook, app de Meta con `instagram_content_publish` y `pages_manage_posts` aprobados; `MOTORIA_SOCIAL_META_PAGE_ID`, `MOTORIA_SOCIAL_META_IG_USER_ID` y el token en el gestor de secretos.
- [ ] 0.3 (B) Cuenta de desarrollador de TikTok con Content Posting API aprobada y dominio de las imágenes verificado; token en el gestor de secretos.
- [ ] 0.4 (B) Texto legal del rótulo "Destacado" (puerta 0.7 de `add-comparador-precio`).
- [ ] 0.5 (B) Apache APISIX: `/share/*`, `/listings/featured` y `/promotions/options` públicos; `/backoffice/social-posts` para `BACKOFFICE` y `ADMIN`.

## 1. Compartir

- [x] 1.1 (A) `GET /share/listings/{id}` con Open Graph escapado. Evidencia: `ShareResource` + `SharePageService` (escapado, 404, `Cache-Control`); `SharePageServiceTest`, `PromotionResourcesTest`.
- [x] 1.2 (A) nginx: robots de vista previa a `/api/share/listings/{id}`. Evidencia: `frontend/nginx.conf`: user agents de vista previa → `/api/share/listings/{id}`; probado en el demo con UA de WhatsApp (OG) y de Chrome (SPA).
- [x] 1.3 (A) Portal: botón Compartir en el detalle. Evidencia: `ShareButtons` (WhatsApp, Facebook, X, copiar enlace, Web Share); `ShareButtons.test.tsx`.

## 2. Destacados

- [x] 2.1 (A) V61: esquema `promotion`, `listing_promotion`, `social_post`, `PROMOTION` en `payment.charge`, `featured_until` en `listing.listing`. Evidencia: `V61__promocion_redes.sql` aplicada en el demo (Flyway v61).
- [x] 2.2 (A) Planes, cobro, activación, cancelación y vencimiento. Evidencia: `PromotionService`, `PromotionPayments`, `PromotionExpiryJob`; `PromotionServiceTest`, `PromotionPaymentsTest`.
- [x] 2.3 (A) `featuredUntil` en los DTO, `GET /listings/featured`, `sponsored` en el mercado. Evidencia: `ListingMapper`, `ListingSearchService.featured`, `ListingMarketPortAdapter`.
- [x] 2.4 (A) Portal: destacar desde "Mis anuncios", franja en la portada y en la búsqueda, rótulo en la tarjeta. Evidencia: `PromotePage`, `FeaturedStrip`, `FeaturedBadge`; recorrido en el demo: pago sandbox ₡9 900 → destacado hasta +7 días, franja en la portada.

## 3. Redes

- [x] 3.1 (A) Texto e imágenes de la pieza (fuente OFL empaquetada). Evidencia: `SocialCaptionBuilder`, `SocialImageRenderer` (Plus Jakarta Sans, OFL); 1080×1350 y 1080×1920; `SocialImageRendererTest`.
- [x] 3.2 (A) Estados, auditoría y tarea de generación. Evidencia: `SocialPost`, `SocialPostService` (`@Audited`), `SocialPostRenderJob`; `SocialPostTest`, `SocialPostServiceTest`.
- [x] 3.3 (A) Publicadores `manual`, `meta` y `tiktok`. Evidencia: `SocialPublishers` (manual por defecto, sin credenciales cae a manual), `MetaSocialPublisher`, `TikTokSocialPublisher`; `SocialPublishersHttpTest`.
- [x] 3.4 (A) Backoffice: cola de piezas con vista previa, edición, aprobación y publicación. Evidencia: `SocialPostsPage`, `SocialPostDetailPage`; recorrido en el demo: regenerar, aprobar, registrar enlace publicado.

## 4. Pruebas

- [x] 4.1 (A) Backend: vista previa, promociones, piezas, publicadores con un servidor HTTP de prueba. Evidencia: `mvn test`: 735 pruebas, 0 fallos.
- [x] 4.2 (A) Frontend: typecheck, pruebas y build; recorrido en el demo. Evidencia: typecheck OK, vitest 50/50 (+1 caso), build de portal y backoffice; recorrido completo en el demo sin errores de consola.
