# Diseño · add-casas-rodantes

Sigue el mismo patrón que add-motos-cuadraciclos: la familia del anuncio decide fotos, equipamiento y ficha.

## D1. RV es una familia propia

`ListingCategory.RV` con `family() == RV` e `isCarFamily() == false`. Así reutiliza sin cambios todo lo que ya distingue carros de no carros: la política de equipamiento (sin puertas, color interior ni bloque comercial), `Listing.changeCategory`, el clasificador de ángulos (solo carros: las fotos quedan `NOT_CHECKED`), la certificación con IA (`ListingInspectionSnapshot.isCar` lista CAR, TRUCK y VAN, así que RV responde `INSPECTION_CATEGORY_NOT_SUPPORTED`), el botón «Certificar» de Mis anuncios y la búsqueda por sección (`ListingSearchParser.categories` expande por familia). La tracción solo se quita en motos, así que una autocaravana 4x4 la conserva.

No se separan autocaravana y caravana en categorías distintas: el comprador las busca juntas, y la carrocería (`MOTORHOME`, `CAMPER_VAN`, `CARAVAN`) ya las distingue en los filtros.

## D2. Habitáculo como categoría de equipamiento

`VehicleFeatureCategory.LIVING` va justo después de `COMFORT`: las características de una categoría son contiguas en el catálogo y el orden de categorías es el de las pestañas. Para carros, motos y cuadraciclos la pestaña no aparece porque ninguna de sus características aplica (el portal solo muestra categorías con algo aplicable). Las 11 características están en `NOT_FOR_CARS` y no están en las listas de moto ni de cuadraciclo.

Se reutilizan `SIDE_AWNING` (toldo lateral) y `BIKE_RACK` (portabicicletas) en vez de crear `AWNING`: dos códigos para el mismo toldo partirían los filtros de búsqueda.

## D3. Fotos

Mismos códigos de toma que los carros (las páginas para compartir, las publicaciones en redes y la bandeja del analista ya los conocen), con instrucciones propias `photoProtocol.rv.CODE`. Se agregan `INTERIOR_FRONT` (cabina o sala) e `INTERIOR_REAR` (zona de dormir, cocina o baño) como obligatorias, porque el interior es lo que más pesa en una casa rodante. `DASHBOARD_ODOMETER` y `ENGINE` son opcionales: una caravana remolcable no tiene ni tablero ni motor.

## D4. Kilometraje

El backend y el portal ya aceptan 0 km (`@Min(0)`), así que no hace falta una excepción por carrocería `CARAVAN`.

## D5. Migración V71

Reemplaza las restricciones `listing_category_check`, `listing_body_type_ck` y `photo_protocol_slot_category_ck` e inserta las tomas de RV para CR con `ON CONFLICT DO NOTHING`.
