# Publicación pagada y consulta al Registro Nacional después del pago

## Why

Cada consulta a Credid (Registro Nacional) cuesta. Hoy se consulta al ingresar la placa, aunque el vendedor nunca termine el anuncio ni lo pague. Omar decidió (2026-12):

- El vendedor declara marca, modelo, año y combustible, y paga la publicación.
- **Solo después del pago** se consulta Credid, una vez por anuncio. Así se ahorra un hit por cada anuncio abandonado.
- El registro **no impide publicar**: sirve para confirmar la titularidad. Si el vendedor no es el titular, el anuncio se publica con confianza baja y se le avisa que debe hacer el traspaso.
- Si los datos declarados no coinciden con el registro, se usa el dato oficial y se avisa al vendedor.

## What Changes

- Tarifa de publicación opcional (`MOTORIA_PUBLICATION_FEE`, moneda CRC). Sin tarifa, el flujo sigue gratis y la consulta corre al enviar a revisión.
- `PUT /listings/{id}/declared-vehicle`: el vendedor declara marca, modelo, año y combustible mientras el anuncio está en borrador.
- Enviar a revisión con tarifa abre (o reutiliza) un cobro `LISTING_PUBLICATION`; el anuncio queda en borrador hasta que se confirma el pago y entonces pasa a `PENDING_REVIEW`.
- La consulta al registro desde el asistente se difiere (`DEFERRED`) cuando hay tarifa, salvo que ya existan datos recientes que reutilizar.
- Tarea programada `ListingRegistryCheckJob` (cada minuto): consulta pendientes, reintenta cada 15 min hasta 5 veces y luego marca `UNAVAILABLE`.
- Conciliación: los datos oficiales reemplazan los declarados (`registry_corrections`), la titularidad queda `MATCH`, `MISMATCH` o `UNKNOWN` y la confianza `REGISTRY_VERIFIED` exige vehículo verificado **y** titular.
- Notificación `LISTING_REGISTRY_CHECKED` al vendedor con el resultado y las correcciones.
- Se eliminan los motivos de rechazo `VEHICLE_NOT_VERIFIED` y `SELLER_NOT_OWNER`; aparece `VEHICLE_DATA_INCOMPLETE`. El backoffice puede aprobar anuncios con titularidad sin verificar.
- Migración V66 con columnas nuevas y estados ampliados.
- Portal: datos del vehículo en el asistente, pago de publicación, estado del registro para el dueño. Textos es/en.

## Impact

- Backend: módulos `listing`, `vehicle`, `payment` (propósito nuevo), notificaciones.
- Frontend: asistente de venta, detalle del anuncio, cola del backoffice, `@motoria/api`, i18n.
- Costos: una consulta Credid por anuncio pagado, en vez de una por placa ingresada.
