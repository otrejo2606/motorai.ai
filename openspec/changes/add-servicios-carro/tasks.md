# Tareas · add-servicios-carro

- [x] V112: esquema `servicios` (parámetros, servicio, solicitud y respuesta de cotización, reserva), `parts.kit.services`,
      CHECK de cobros y notificaciones ampliados leyendo `pg_get_constraintdef`
- [x] `PartnerKind` DETAILING, BODY_PAINT, WRAP, TINT_PPF (sin servicios de inspección obligatorios)
- [x] Puertos y adaptadores: agenda, carga de reservas, productos y kits, daños del informe, anuncio del vendedor
- [x] Dominio: tamaño por carrocería, precio por tamaño, `PriceBreakdown` (descuento desde la comisión), reglas de
      cancelación, fotos 3–6, límites de la cotización
- [x] Servicios: catálogo público, reservas, compras (pack y producto con instalación, todo o nada), cotizaciones,
      panel del aliado, backoffice, cobros (`CAR_SERVICE`), job de vencimientos
- [x] REST `/services`, `/me/services` (cuotas diarias), `/partner-portal/services`, `/backoffice/services` (auditado)
- [x] Portal: `/servicios` (pestañas, SEO, migas, JSON-LD), detalle, cotización con fotos, comparación, pack,
      Mis servicios, panel del aliado; venta cruzada en ficha, Mi Garaje, informe de inspección y producto
- [x] Backoffice: página «Servicios» y servicios del kit (pack mixto)
- [x] i18n es/en (usted) en archivos propios
- [x] Demo: `seed/servicios.sql` (8 aliados ficticios, 16 servicios, reservas, cotización con 3 respuestas, 3 packs)
- [x] Pruebas: dominio, reservas, compras, cotizaciones, cobros, panel del aliado, recursos (roles, IDOR, cuotas),
      vitest de las páginas clave
- [ ] Liquidación periódica a los aliados de servicios
- [ ] Negocio: confirmar comisiones por categoría y el descuento de vendedores antes de producción
- [ ] Opcional: texto informativo del polarizado con fuente oficial (ADMIN)
