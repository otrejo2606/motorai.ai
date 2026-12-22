# Propuesta · add-logos-marcas

## Por qué
El comprador reconoce una marca por su logo antes que por su nombre. Mostrar los logos de las marcas de vehículos en
el inicio («Buscar por marca») y en el filtro «Marca» de la búsqueda hace la navegación más rápida. El dueño decidió
usarlos con cuidados: el vehículo es de un tercero y la marca es evidente, pero Motoria no debe dar a entender alianza
ni respaldo, no altera los logos y puede retirar cualquiera sin tocar código.

## Qué cambia
- **Catálogo**: cada marca (`catalog.make`, V89) guarda la clave de su logo en el bucket público de medios, el tipo
  (SVG, PNG o WEBP) y el interruptor `logo_enabled`.
- **Backoffice (solo ADMIN)**: en «Catálogo de vehículos», columna «Logo» con la miniatura, subir / reemplazar /
  quitar y el interruptor «Mostrar en el portal». Cada cambio queda en el registro de auditoría del catálogo.
- **Validación**: el tipo se lee del contenido (no del nombre); hasta 200 KB y 2048 px por lado; el SVG se sanea:
  se rechaza todo lo activo (scripts, manejadores `on*`, `foreignObject`, animaciones, enlaces o referencias fuera del
  archivo, `javascript:`, CSS con `@import` o `url()` externo, DOCTYPE con entidades) y se quita lo que no se dibuja
  (metadatos y datos de editores). El PNG se vuelve a escribir sin metadatos con los mismos píxeles.
- **Portal**: sección «Buscar por marca» en el inicio (tarjetas blancas, logo a su color original, nombre debajo;
  primero las marcas con más anuncios publicados y luego las más comunes en Costa Rica; «Ver todas las marcas»),
  logo de 20 px junto al nombre en el filtro «Marca» y, en el pie de página, el aviso «Las marcas y logotipos
  pertenecen a sus respectivos dueños; su uso es solo para identificar los vehículos y productos.».
- **Catálogo público**: `/catalog/makes` devuelve `logoUrl` solo si el logo está activo.
- **Demo**: 20 logos de Wikimedia Commons en dominio público (PD-textlogo / PD-shape; Jeep además CC0) en
  `deploy/demo/seed/logos/` con `ATTRIBUTION.csv`; `s3-init` los sube y el seed los asigna.

## Fuera de alcance
- Logos en la ficha del anuncio, en las tarjetas de resultados o en el informe impreso.
- Logos de marcas de llantas o repuestos (el marketplace de llantas puede reutilizar el mismo patrón después).
- Convertir SVG a PNG en el servidor: se rechaza lo que no se puede sanear con seguridad.
