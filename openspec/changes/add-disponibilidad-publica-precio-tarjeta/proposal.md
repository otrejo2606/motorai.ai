# Propuesta · add-disponibilidad-publica-precio-tarjeta

## Por qué
La comparación con otro portal de autos (docs/COMPARATIVA_TRATTOAUTOS_2026-12-28.md) dejó dos mejoras que el dueño
pidió llevar a Motoria:

1. **Disponibilidad para ver el vehículo a la vista.** Hoy la ficha muestra el botón «Agendar cita para ver el
   vehículo» y solo al pulsarlo aparece el bloque; sin sesión, solo se ve el aviso de iniciar sesión. El backend
   protege con `@Authenticated` la lista de puntos seguros (`GET /safe-points`) y las horas libres
   (`GET /appointments/listings/{listingId}/slots`). El comprador no sabe si puede ver el carro esta semana hasta
   que se registra.
2. **Precio justo en la tarjeta del listado.** El precio de referencia y el veredicto de precio justo ya salen en la
   ficha (`FairPricePanel`) y en el panel lateral de la búsqueda (`FairPriceMeter`), pero no en las tarjetas. Se
   calcula bajo demanda (`FairPriceService.estimate`, cada cálculo queda en `ai_inference`) y no se puede calcular en
   cada búsqueda.

Decisiones del dueño (2026-12-28): bloque de disponibilidad **abierto y público**; **chip en la tarjeta**.

Capacidades del roadmap (design.md de define-plataforma-motoria): «Citas y compraventa» (agenda en puntos seguros) y
«Comparador del mismo rango» (precio justo, add-comparador-precio).

## Qué cambia
- **Lecturas públicas de la agenda**: `GET /safe-points` y `GET /appointments/listings/{listingId}/slots` pasan a
  `@PermitAll` a nivel de método. El resto de `AppointmentResource` (pedir la cita, «Mis citas», la disponibilidad
  del vendedor) sigue autenticado. Las respuestas no llevan datos de personas (solo punto, horario, zona y horas).
- **Ficha**: el bloque de citas se ve de una vez, sin botón de abrir ni de cerrar, con o sin sesión. El primer punto
  seguro de la lista (el más cercano si se conoce la ubicación) queda elegido y sus horas libres salen sin clics. Sin
  sesión, el botón dice «Iniciar sesión para confirmar la cita»: guarda el punto y la hora en `sessionStorage` y al
  volver con sesión se restauran y se borran. El ancla `#agendar` sigue llevando al bloque y dándole el foco.
- **Veredicto guardado**: V125 agrega a `listing.listing` `fair_price_position` (BELOW, WITHIN, ABOVE) y
  `fair_price_checked_at`. Cada cálculo del precio justo lo graba a través del puerto `ListingFairPricePort`
  (solo con estimación válida y confianza no baja; si no, nulo con fecha). Un job del módulo ai refresca cada hora
  los anuncios publicados con precio público (no «Precio a consultar») sin veredicto o con uno de más de 24 h, en
  páginas de 200 y con un máximo de 500 anuncios por corrida; tras desplegar V125 el catálogo se completa en varias
  corridas. Cambiar el precio o la moneda borra el veredicto.
- **Tarjetas**: `ListingSummaryResponse.fairPricePosition`; todas las tarjetas `ListingCard` (cuadrícula de la
  búsqueda, inicio, favoritos y vitrinas) y la lista de la vista dividida (`ResultCard`) muestran «Precio justo»
  (WITHIN) o «Bajo el mercado» (BELOW) con un title que explica de dónde sale. ABOVE no muestra etiqueta. Se decidió
  mantenerlo en todas las tarjetas, no solo en la búsqueda.
- i18n español e inglés.

## Fuera de alcance
- Agendar sin cuenta: confirmar la cita sigue pidiendo sesión (Motoria confirma y avisa por notificación).
- Calcular el precio justo dentro de la búsqueda o filtrar/ordenar por veredicto.
- Mostrar «Sobre el mercado» en la tarjeta: el detalle sigue en la ficha y el panel.
- Invalidar la caché `fair-price` al cambiar el precio (comportamiento previo: hasta 10 min).
