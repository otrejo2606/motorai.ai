# Atajos: eléctricos, premium y vehículos de agencia

## Why

Omar pidió (2026-12) secciones para eléctricos, gama alta o lujo («premium») y autos nuevos de agencia o concesionario. La clasificación del catálogo sigue siendo Carros / Motos / Cuadraciclos y el tipo de carrocería (SUV, sedán…): eléctrico, premium o de agencia no son categorías sino rasgos que cruzan esas clases. Por eso se ofrecen como **atajos** de búsqueda y cada anuncio de agencia lleva una **marca** que dice si es nuevo o usado.

## What Changes

- Anuncio: `seller_kind` (`PRIVATE`, `DEALER`) y `stock` (`NEW`, `USED`).
  - `seller_kind` se fija al crear el anuncio: `DEALER` si la cuenta tiene el rol de agencia.
  - Solo una agencia puede marcar un vehículo como nuevo (`LISTING_NEW_REQUIRES_DEALER`), y un nuevo tiene como máximo 1 000 km (`LISTING_NEW_MILEAGE_TOO_HIGH`). La regla se revisa también al editar el kilometraje.
  - Los anuncios existentes quedan `PRIVATE` / `USED`.
- Importación CSV de agencias: columna opcional `nuevo` (si / yes / true / 1 / x). La placa sigue siendo obligatoria.
- Búsqueda: parámetros `premium` (lista fija de marcas de gama alta en `ListingSegments`), `sellerKind` y `stock`, junto al ya existente `fuel=ELECTRIC`. Se aplican siempre (no son facetas) y se limpian con «Limpiar filtros».
- Portal:
  - Atajos «Eléctricos», «Premium», «Nuevos de agencia» y «Usados de agencia» en la búsqueda y en el inicio.
  - Sello «Agencia · Nuevo» / «Agencia · Usado» en la tarjeta y en la ficha.
  - Selector nuevo/usado en el asistente de venta, solo para agencias.
- Demo: usuario `agencia@motoria.demo` (rol DEALER) y dos anuncios de agencia (uno nuevo, uno usado).
- Migración V68.

## Impact

- Backend: `listing` (dominio, alta y edición, importación, búsqueda).
- Frontend: búsqueda, inicio, tarjeta, ficha, asistente de venta, `@motoria/api`, i18n.
- Sin costos nuevos.
