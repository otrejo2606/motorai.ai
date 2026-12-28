# Diseño · add-gama-alta-coleccion

## D1. Módulo propio y datos públicos en el anuncio
`ai.motoria.highend` (esquema `highend`) guarda reglas, segmentos, perfil de colección, documentos, valoraciones,
inspecciones extendidas o de especialista, reservas y solicitudes al asesor. Lo que el buscador y las tarjetas
necesitan vive en `listing.listing` (`high_end`, `collection`, `price_on_request`) y lo escribe solo
`ListingSegmentPort.applySegment`; así la búsqueda, la vitrina y las tarjetas no cruzan esquemas.

## D2. Reglas de segmento (backoffice, una fila `segment_settings`)
`SegmentRuleSet` evalúa solo carros y vans (motos, camiones y otras categorías quedan fuera):
- marca: slug de `catalog_make_code` o de la marca escrita (`MERCEDES-BENZ`, `LAND-ROVER`…);
- modelo: `MARCA:MODELO`, igual o prefijo con guion (`TOYOTA:LAND-CRUISER` cubre `LAND-CRUISER-PRADO`);
- versión: palabra completa sobre modelo + código de versión + título, sin tildes ni mayúsculas; `A/T` y `M/T` se
  quitan antes para que la palabra «M» no coincida con una transmisión manual;
- precio: CRC, o USD × `motoria.financing.usd-crc-rate`, ≥ umbral, solo si la regla está activa.
Una decisión manual INCLUDE agrega `MANUAL`; EXCLUDE saca el anuncio sin borrar los motivos (el backoffice los sigue
viendo). Al guardar reglas se reevalúan todos los anuncios; además se evalúa cada anuncio al publicarse
(`ListingPublishedSignal`) y un job cada 15 min reevalúa por lotes de 200.

## D3. Precio a consultar
El precio se sigue guardando y usando para buscar y ordenar; el público recibe `price = null` en la ficha, el resumen,
la promoción y el SEO. Solo aplica a anuncios de gama alta o colección aprobada. El dueño y el backoffice ven el precio
en la ficha. Limitación conocida: «Mis anuncios» del vendedor muestra «Precio a consultar» (usa el mismo resumen).

## D4. Solo compradores verificados
`ListingContactGatePort` cierra la salida pública a WhatsApp del vendedor; el portal usa
`POST /high-end/listings/{id}/contact`, que exige identidad nivel 2 (`UserIdentityPort`, rango ≥ 2). La reserva y
«Hablar con asesor» también lo exigen cuando la opción está activa. Las citas (BookingPanel) no se cierran en este
cambio.

## D5. Colección
Elegible con `año actual (Costa Rica) − año modelo ≥ 25` (configurable). Estados `NONE → PENDING → APPROVED|REJECTED`;
rechazar exige nota. Un vendedor que edita un perfil aprobado no lo devuelve a revisión. Los documentos públicos son
solo los VERIFIED o INCLUDED; el perfil, la valoración y la inspección se publican solo si la colección está aprobada.

## D6. Valoración por especialista
Reemplaza al precio justo en la ficha de clásico: monto, rango (mín ≤ monto ≤ máx), fecha, taller aliado (id del
módulo de aliados o nombre escrito) y notas. La registra el backoffice; un endpoint para el portal de aliados queda
pendiente.

## D7. Inspección extendida / de especialista
Registro propio (`extended_inspection`) con tipo, taller, fecha (no futura), puntos revisados, resumen, puntos
destacados (OK / WARN / FAIL, máx. 40) y, si existe, el id de la inspección del módulo de inspecciones. La etiqueta
«Inspección extendida» se muestra solo con una vigente (180 días, configurable).

## D8. Depósito de reserva
`POST /high-end/listings/{id}/reservation` abre un cobro `COLLECTION_DEPOSIT` en la moneda del anuncio (USD → US$1 000,
cualquier otra → ₡500 000; ambos configurables). Un índice único impide dos reservas que retengan el anuncio
(`PENDING_PAYMENT` o `ACTIVE`). Si el mismo comprador repite, recibe el mismo checkout. Pagado: `ACTIVE` y «Reservado»
hasta `paid_at + 7 días`. Sin pago: se cancela. Un pago que llega cuando otro ya reservó se devuelve. Vencida la
reserva queda `EXPIRED` y libera el anuncio; ACTIVE o EXPIRED esperan la decisión del ADMIN: devolver
(`ChargePort.refundPaid`) o aplicar a la compra, siempre con motivo.

## D9. Régimen legal de clásicos (pendiente de verificación)
No se pudo verificar en una fuente oficial el régimen costarricense de placas especiales ni de revisión técnica (RTV)
para vehículos de colección. No se cita ninguna ley ni decreto. `segment_settings.legal_note` está vacío; cuando el
dueño confirme el texto con una fuente oficial, el ADMIN lo escribe en «Reglas» y el portal lo muestra en la ficha de
clásico.

## D10. Portal
Componentes propios en `pages/highend`; cambios mínimos en `ListingDetailPage` (precio nulo, bloque de gama alta,
ficha de clásico cuando `collection`), `ListingCard` (precio nulo), `App.tsx` (menú y rutas) y `SaleStep` (sección
opcional). Textos en `packages/i18n/src/locales/highEnd.ts` (es/en, usted) mezclados en `index.ts`. Los clásicos sin
fotos muestran una ilustración propia (SVG de trazo), nunca fotos sin licencia.

## D11. Decisiones para confirmar con el dueño
- Palabra clave «M» (BMW M): coincide con palabras sueltas «M» del título o la versión.
- Solo carros y vans entran al segmento (no motos ni camiones).
- «Verificado» = identidad nivel 2.
- La pestaña «Gama alta» no muestra los clásicos aprobados (tienen su pestaña).
