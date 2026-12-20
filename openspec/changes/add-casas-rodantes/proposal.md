# Casas rodantes y caravanas

## Why

Con motos y cuadraciclos ya en el catálogo (add-motos-cuadraciclos), quedaban por fuera las **casas rodantes**: autocaravanas con motor, vans camperizadas y caravanas remolcables. Se decidió (2026-12) que no pueden quedar fuera: en Costa Rica son un mercado pequeño pero de ticket alto, con compradores que buscan aparte y que hoy no tienen dónde comparar con datos verificados.

## What Changes

- Categoría del anuncio `RV` (casa rodante), su propia familia como moto y cuadraciclo. El vendedor la elige en el primer paso del asistente («Casa rodante o caravana»).
- Tipos de carrocería nuevos de la familia RV: `MOTORHOME` (autocaravana con motor), `CAMPER_VAN` (van camperizada) y `CARAVAN` (caravana o remolque habitable, sin motor). Un tipo de otra familia se rechaza.
- Ficha técnica como la del cuadraciclo: sin puertas, color interior ni bloque comercial; la tracción y los asientos sí aplican.
- Categoría de equipamiento nueva **Habitáculo** (`LIVING`) con 11 características que solo aplican a casas rodantes: cocineta, refrigeradora, baño, ducha, tanque de agua potable, aire acondicionado de techo, paneles solares, planta eléctrica, batería auxiliar del habitáculo, toma de corriente externa y gatos niveladores. El toldo (`SIDE_AWNING`) y el portabicicletas (`BIKE_RACK`) ya existían y se reutilizan. Las casas rodantes reciben además un subconjunto del catálogo de carros (aire, crucero, radio, cámara de retroceso, ABS, alarma, llantas de aleación, tiro, historial…).
- Búsqueda: `category=RV` como sección, pestaña «Casas rodantes», tarjeta en el inicio y enlace en el pie de página.
- Protocolo de fotos de casas rodantes en CR (`photoProtocol.rv.*`), con sala o cabina y zona de dormir, cocina o baño obligatorias; tablero y motor opcionales porque una caravana remolcable no los tiene. El clasificador de ángulos y la certificación con IA siguen siendo solo para carros.
- Asistente de compra: autocaravana y van camperizada encajan en el uso carretera; ninguna casa rodante encaja en uso de trabajo o carga, y la autocaravana y la caravana no encajan en ciudad.
- SEO: `/casas-rodantes` para buscadores (HTML del backend vía nginx) y en el sitemap; para las personas lleva a la búsqueda con la sección puesta.
- Backoffice: el selector de tipo de vehículo del protocolo de fotos ofrece «Casa rodante».
- Migración V71.

## Impact

- Backend: `listing` (dominio, política de equipamiento, búsqueda), `media` (protocolo por categoría), `ai` (reglas de recomendación), `promotion` (SEO).
- Frontend: asistente de venta, búsqueda, inicio, pie de página, mis anuncios, backoffice, `@motoria/api`, `@motoria/ui` (íconos), i18n.
- Kilometraje: el mínimo ya es 0 en backend y portal, así que una caravana remolcable se publica con 0 km sin cambios.
- Sin costo adicional de Credid.
