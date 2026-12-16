# Motos y cuadraciclos

## Why

Motoria solo aceptaba carros. Omar señaló (2026-12) que las **motocicletas** se estaban quedando por fuera, y se decidió empezar con motos y cuadraciclos (incluye UTV / side by side). En Costa Rica son un mercado grande de vehículos usados, con compradores que buscan aparte de los carros.

## What Changes

- Categoría del anuncio: `CAR`, `MOTORCYCLE`, `TRUCK`, `VAN` y la nueva `ATV`. Las familias son carro (CAR, TRUCK, VAN), moto y cuadraciclo. El vendedor elige qué vende en el primer paso del asistente; sin elección es `CAR`. Credid no informa la clase del vehículo, así que no hay corrección registral de la categoría.
- Tipos de carrocería nuevos: SCOOTER, NAKED, SPORT_BIKE, TOURING, CRUISER, DUAL_SPORT, ENDURO (motos), QUAD y UTV (cuadraciclos). Cada tipo pertenece a una familia; uno que no corresponde a la categoría se rechaza.
- 20 características nuevas de moto y cuadraciclo (parabrisas, puños calefactables, frenos combinados, arranque eléctrico, quickshifter, baúl, alforjas, defensas de motor, parrillas de carga…). Lo que no aplica a la familia se rechaza o se limpia: puertas, color interior y bloque comercial no aplican a motos ni cuadraciclos; la tracción no aplica a motos.
- Cambiar la categoría de un borrador limpia el equipamiento y la ficha que dejan de aplicar.
- Búsqueda: parámetro `category` (CAR incluye TRUCK y VAN). Es una sección siempre aplicada, no una faceta. Pestañas Todo / Carros / Motos / Cuadraciclos en el portal; las búsquedas guardadas lo conservan.
- Protocolo de fotos por categoría (`photo_protocol_slot.category`): tomas propias para motos y cuadraciclos en CR, con instrucciones en es/en. El clasificador de ángulos es de carros: para motos y cuadraciclos las fotos quedan `NOT_CHECKED` (no bloquea; revisa el analista).
- La certificación con IA sigue siendo solo para carros: `INSPECTION_CATEGORY_NOT_SUPPORTED`. El portal no ofrece «Certificar» en motos ni cuadraciclos.
- Asistente de compra: los tipos de moto y cuadraciclo no encajan en los usos FAMILY ni WORK_CARGO.
- SEO: páginas `/motos` y `/cuadraciclos` para buscadores (HTML del backend vía nginx) y en el sitemap; para las personas llevan a la búsqueda con la sección puesta. Enlaces en el pie de página y tarjetas en el inicio.
- Backoffice: el protocolo de fotos se edita por tipo de vehículo.
- Migración V67.

## Impact

- Backend: `listing` (dominio, política de equipamiento, búsqueda, SEO), `media` (protocolo por categoría), `inspection`, `ai` (reglas de recomendación), `promotion` (SEO).
- Frontend: asistente de venta, búsqueda, inicio, pie de página, mis anuncios, backoffice, `@motoria/api`, `@motoria/ui` (íconos), i18n.
- Sin costo adicional de Credid: la consulta sigue siendo una por anuncio pagado.
