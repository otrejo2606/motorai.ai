# Tareas · add-accesorios-compatibles

- [x] V108: `parts.wheel_spec`, `parts.kit`, requisitos de la oferta, descuento del pedido y de la línea, categoría
      «4x4 y off-road», `centerBore` en aros; sin tocar CHECK existentes
- [x] Dominio: `DriveRequirement`, `BoltPattern`, `FitStatus`, `WheelSpec`, `PartsKit`; `PartOffer.requirements`,
      `PartsOrderItem` y `PartsOrder` con descuento
- [x] `CompatibilityEngine` (puro) y `VehicleFitService` (Mi Garaje solo del dueño, anuncio publicado, manual)
- [x] REST: `GET /parts/for-vehicle`, `GET /me/parts/for-vehicle/{carId}`, `/backoffice/parts-fit/wheel-specs`,
      `/backoffice/parts-fit/kits`
- [x] Kits: precio en vivo, visibilidad, «Armar mi kit» en `OrderService`, descuento asumido de la comisión (D5)
- [x] Formulario de la tienda y CSV: `traccion`, `carrocerias`, `nota_ajuste`
- [x] Portal: «Accesorios para su carro», bloque del anuncio con cuota estimada, enlace en Mi Garaje y en el inicio de
      accesorios, carrito con descuento del kit
- [x] Backoffice: pestaña «Compatibilidad y kits»
- [x] i18n es/en (usted), razones del motor y códigos `PARTS_VEHICLE_*`, `PARTS_WHEEL_SPEC_*`, `PARTS_KIT_*`
- [x] Demo: `seed/accesorios-compatibles.sql` (Montero Sport 2014 4x4, productos y marcas ficticias, «Kit Aventura
      4x4»), ilustraciones SVG, `INSTRUCCIONES-DEMO.md`
- [x] Pruebas: motor, servicio (acceso, sin placa), recursos (401/403/404), kits (precio, visibilidad, pedido,
      libro), CSV, administración; vitest de la API y de la página
- [ ] Revalidar la compatibilidad del kit al pagar y atar los pedidos de un kit de varias tiendas (fuera de alcance)
- [ ] Filtro por patrón de pernos en el buscador general de aros (hoy está en «Accesorios para su carro»)
