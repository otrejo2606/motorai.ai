# Tareas · add-publicacion-pagada

- [x] V66: columnas de pago y de consulta al registro en `listing.listing`; propósitos y tipos ampliados
- [x] Declarar marca, modelo, año y combustible (`PUT /listings/{id}/declared-vehicle`)
- [x] Cobro `LISTING_PUBLICATION`: abrir o reutilizar al enviar, `onPaid` pasa a revisión, `onUnpaid` libera el cobro
- [x] Diferir la consulta del asistente (`DEFERRED`) cuando hay tarifa; reutilizar datos recientes
- [x] Tarea programada de consulta con reintentos y estado `UNAVAILABLE`
- [x] Conciliación: datos oficiales sobre declarados, titularidad, confianza y notificación
- [x] Política de publicación: el registro nunca bloquea; `VEHICLE_DATA_INCOMPLETE`
- [x] Portal: datos del vehículo, pago, estado del registro para el dueño; backoffice sin bloqueo por confianza
- [x] i18n es/en y sincronía de enums
- [x] Pruebas de dominio, servicio y consulta diferida
