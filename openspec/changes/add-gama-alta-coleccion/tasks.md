# Tareas · add-gama-alta-coleccion

- [x] V100: esquema `highend`, columnas `high_end`, `collection`, `price_on_request` en `listing.listing`, índices
      parciales, `COLLECTION_DEPOSIT` en el CHECK de `payment.charge`, valores por defecto de las reglas
- [x] Dominio: `SegmentRuleSet` (marca, modelo, versión, precio, decisión manual), `SegmentSettings`, `ListingSegment`,
      `CollectionProfile`, `CollectionDocument`, `SpecialistAppraisal`, `ExtendedInspection`, `Reservation`,
      `AdvisorRequest`
- [x] Servicios: evaluación (al publicar, job y al guardar reglas), opciones del vendedor, colección, backoffice,
      reservas con `ChargePort` / `PaidServicePort`, asesor, contacto solo verificados
- [x] Listing: `ListingSegmentPort`, `ListingContactGatePort`, vitrina `/showcase/listings` y `/showcase/counts`,
      `premium` por `high_end`, precio público nulo; se elimina `ListingSegments`
- [x] REST: `/high-end` (público y comprador), `/high-end/my-listings/{id}` (vendedor), `/backoffice/high-end`
- [x] Portal: `/gama-alta`, ficha de clásico, bloque en la ficha normal, tarjetas, menú, sección opcional del asistente
      y `/my-listings/:id/gama-alta`
- [x] Backoffice: anuncios y motivos, decisión manual, colección, chasis/VIN, documentos, valoración, inspección,
      depósitos, asesor, reglas (ADMIN)
- [x] i18n es/en (usted), errores `HIGH_END_*`, `chargePurpose.COLLECTION_DEPOSIT`
- [x] Demo: `seed/gama-alta.sql` (Mercedes C200 AMG 2013 a ₡14,5 M, Toyota Land Cruiser FJ40 1978 en colones,
      Mercedes-Benz 280 SL 1969 en dólares, BMW X5 con precio a consultar, inspecciones extendidas)
- [x] Pruebas backend y vitest (`highEnd.test.ts`)
- [ ] Régimen legal de placas y RTV de colección: verificar con fuente oficial (dueño) y llenar `legal_note`
- [ ] Portal de aliados: registrar valoraciones e inspecciones desde el taller (hoy las registra el backoffice)
- [ ] Notificaciones (reserva pagada, solicitud al asesor) y cierre de citas para «solo verificados»
