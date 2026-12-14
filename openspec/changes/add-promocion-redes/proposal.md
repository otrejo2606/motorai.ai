# Promoción: compartir, destacados y redes sociales

Implementa el ingreso 1 (planes destacados) y 7 (promoción en redes) del design D2 de `define-plataforma-motoria`.
Pedido del dueño del 2026-12-14: "construye lo de las redes sociales" (compartir, destacados, Instagram, Facebook y
TikTok). Parte de la rama `feat/catalogo-vehiculos`.

## Why

- Un anuncio compartido por WhatsApp o Facebook hoy no muestra foto, precio ni título: el portal es una SPA y los
  robots de vista previa no ejecutan JavaScript. En Costa Rica los carros se mueven por WhatsApp y Marketplace.
- No hay forma de que un vendedor pague por más visibilidad: los módulos `promotion` y `subscription` están vacíos y
  `MarketListing.sponsored` siempre vale `false`.
- Motoria no publica nada en sus redes: cada pieza habría que armarla a mano.

## What Changes

- **Compartir con vista previa**: `GET /share/listings/{id}` (público) devuelve HTML mínimo con Open Graph y Twitter
  Card (título, precio, datos clave, foto de portada) y redirige a las personas al anuncio. nginx manda ahí a los robots
  de vista previa (WhatsApp, Facebook, X, Telegram, LinkedIn, Slack, Discord, TikTok, Pinterest). Botón "Compartir" en
  el detalle: WhatsApp, Facebook, copiar enlace y el menú nativo del teléfono.
- **Destacados pagados**: planes de 7 y 15 días cobrados con `add-cobros-motoria` (`ChargePurpose.PROMOTION`). Pagado,
  el anuncio queda destacado hasta `featured_until`; un plan nuevo se suma al final del vigente. El destacado se rotula
  "Destacado", aparece en una franja propia de la portada y de la búsqueda (`GET /listings/featured`) y **no** cambia
  el orden de la búsqueda ni las recomendaciones (reglas de `add-comparador-precio`).
- **Redes sociales**: cada destacado pagado crea borradores para las redes configuradas (Instagram, Facebook, TikTok);
  el backoffice también puede crear uno para cualquier anuncio publicado. El sistema arma las imágenes (carrusel 4:5
  para Instagram y Facebook, fotos 9:16 para TikTok) con la portada, precio, datos y nivel de certificación, y un texto
  con enlace y etiquetas. Nada sale sin la aprobación de una persona del backoffice. Publicación por puerto
  (`SocialPublisher`): `manual` (se descargan las imágenes, se copia el texto y se marca publicada con su URL) o la API
  de Meta y la de TikTok cuando el dueño tenga las cuentas aprobadas.

## Impact

- Specs: capacidad nueva `promocion-redes`.
- Código: módulo `promotion` (hoy vacío), `ChargePurpose.PROMOTION`, columna `featured_until` en `listing.listing`,
  `MediaPort.publishPublicImage`, fuente Plus Jakarta Sans (OFL) en los recursos del backend, `nginx.conf` del
  frontend, portal y backoffice.
- Base de datos: **V61** (esquema `promotion`, propósito `PROMOTION` en `payment.charge`, `featured_until`).
- API nueva:
  - Público: `GET /share/listings/{id}`, `GET /listings/featured`, `GET /promotions/options`.
  - Vendedor: `POST /listings/{id}/promotions`, `GET /listings/{id}/promotions`.
  - Backoffice (`BACKOFFICE`, `ADMIN`): `/backoffice/social-posts` (lista, detalle, crear, editar texto, regenerar
    imágenes, aprobar, rechazar, publicar, marcar publicada).
- `ListingSummaryResponse` y `ListingResponse` agregan `featuredUntil` (null si no está destacado ahora).
