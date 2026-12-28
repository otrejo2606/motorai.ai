# Design: plan maestro comercial

## D1. Código público del anuncio

- `listing.public_code` `varchar(14)`, `NOT NULL`, `UNIQUE`, CHECK `^MOT-[0-9]{4,10}$`, por defecto `'MOT-' || nextval('listing.listing_code_seq')`. V79 asigna los códigos de los anuncios existentes por fecha de creación desde `MOT-1001` y mueve la secuencia.
- La entidad lo lee con `@Generated` (no se inserta ni se actualiza desde Java). El código no revela la placa ni el vendedor.
- Los códigos de solicitudes a aliados (`MOT-XXXXX`) ahora siempre llevan al menos una letra, para que nunca choquen con un código de anuncio. El asistente busca primero el anuncio y, si no existe, el estado de la solicitud.

## D2. Botones de la ficha y privacidad del vendedor

- `listing.contact_whatsapp` (8 a 15 dígitos; 8 dígitos reciben `506`). Lo edita solo el dueño desde las estadísticas del anuncio. La respuesta pública solo dice `sellerWhatsapp: true|false`; el número solo se devuelve al dueño y al personal.
- `GET /listings/{id}/whatsapp` (público): si el anuncio está publicado y tiene número, cuenta el clic y responde 302 a `https://wa.me/{número}?text=…` con `Cache-Control: no-store` y `Referrer-Policy: no-referrer`; si no, 404 `LISTING_NO_WHATSAPP`. Texto: «Hola, vi en Motoria el {carro} ({código}). ¿Sigue disponible?», editable en WhatsApp.
- «Pedir verificación» se arma en el portal con `VITE_MOTORIA_WHATSAPP` y el texto «Quiero verificar el {carro} {código}». Sin número va a `/verificar?anuncio={código}`: la página oculta el campo de placa y el backend resuelve la placa por el código (la placa nunca va en la URL). El clic se registra con `POST /listings/{id}/verify-click`.
- Clics: columnas `seller_whatsapp_clicks` y `verify_clicks` en `listing_view_daily`, deduplicadas por visitante y día en Redis; un fallo al contar nunca bloquea la redirección. Las estadísticas muestran los totales de 30 días.
- «Compartir informe» incluye el código en el texto.

## D3. Asistente de WhatsApp

- El clasificador reconoce `MOT-[0-9]{4,10}` como código. Con un anuncio publicado, la conversación guarda `listing_id`, crea el enlace `LISTING` y pasa al paso de nivel con la placa tomada del registro del vehículo (no se repite en el chat; se muestra el nombre del carro y el código). Sin placa conocida pide la placa; con un anuncio no publicado avisa que no está disponible.

## D4. Precios del piloto

| Producto | Valor del piloto | Configuración |
|---|---|---|
| Anuncio básico | Gratis; confirmar disponibilidad cada 30 días | `MOTORIA_PUBLICATION_FEE` vacío, `MOTORIA_LISTING_BASIC_DAYS=30` |
| Destacado 15 días | USD 14,99 = ₡7570 (tipo de cambio supuesto ₡505 por USD) | `MOTORIA_PROMOTION_FEE_FEATURED_15=7570`, `MOTORIA_PROMOTION_FEE_FEATURED_7` vacío (no se ofrece) |
| Verificación | Básica USD 29, completa USD 99 (alternativa 109) | `MOTORIA_VERIFICATION_PRICE_BASIC`, `MOTORIA_VERIFICATION_PRICE_FULL` |

El tipo de cambio supuesto es el mismo de referencia de financiamiento (`MOTORIA_FINANCING_USD_CRC_RATE`, 505). Ningún precio está escrito en la interfaz.

## D5. Planes de agencia

- `motoria.agency.plans` = `AGENCIA-10:10:19,AGENCIA-25:25:39,AGENCIA-50:50:69,AGENCIA-100:100:119` (USD al mes); más de 100 anuncios se cotiza. Entradas inválidas se ignoran.
- `GET /agency-plans` (público) devuelve planes, moneda, si están activos, el umbral de cotización y el correo de contacto. `/agencias` muestra la tabla y el contacto (correo, WhatsApp de Motoria o publicar).
- Puerto `AgencyPlanPort`: cuando el contrato de agencia de OmniaBrain trae un plan configurado, el plan fija `maxListings` (pisa el valor explícito); un plan desconocido deja el valor recibido. La página de contratos del backoffice muestra el precio del plan y llena el límite al escribir un plan conocido.

## D6. Venta asistida «Cierre Seguro»

- Esquema `assisted_sale`: `sale_request` (anuncio, código, vendedor, particular o agencia, estado `REQUESTED → ACTIVE → CLOSED | CANCELLED`, copia de las condiciones aceptadas: versión, fecha, tasa, mínimo, máximo, moneda, días de atribución y crédito; datos del cierre y del cobro) y `lead` (comprador presentado: nombre, teléfono, fecha de presentación, contacto previo, nota). Una sola solicitud abierta por anuncio.
- Condiciones: particular 1 % (mínimo 100, máximo 500); agencia 0,5 % (mínimo 75, máximo 250); ventana de atribución 30 días; crédito de USD 29 si el vendedor ya pagó una verificación de ese carro; venta directa fuera del servicio 0 %. Llevan versión con fecha (`MOTORIA_ASSISTED_SALE_TERMS_VERSION`); el vendedor debe aceptar la versión vigente.
- Cálculo (`AssistedSaleCommission`): sin comprador atribuible la comisión es 0; si no, `clamp(round2(precio × tasa), mínimo, máximo) − min(crédito, bruto)`. Ejemplo: USD 20 000 → 200; con verificación pagada → 171. Precio en colones: se convierte a dólares con `usd-crc-rate`.
- Atribución: el comprador del cierre debe ser uno de los presentados, sin contacto previo, y el cierre debe caer entre su fecha de presentación y esa fecha más los días de atribución.
- Backoffice (`BACKOFFICE`, `ADMIN`): lista, detalle, aceptar, registrar compradores, cancelar con motivo obligatorio. Solo `ADMIN` registra el cierre (precio final, moneda, evidencia, comprador, fecha) y reintenta el cobro.
- Cobro: solo después de un cierre confirmado con comisión mayor que 0, por `ChargePort` con `ChargePurpose.ASSISTED_SALE` (con el proveedor `omniabrain` sale por el outbox como `charge.requested`). Sin proveedor de pagos queda `NO_PROVIDER` para cobro manual. El pago confirmado marca `PAID` por `PaidServicePort`.

## D7. Configuración nueva

`MOTORIA_LISTING_BASIC_DAYS`, `MOTORIA_PROMOTION_CURRENCY`, `MOTORIA_AGENCY_PLANS`, `MOTORIA_AGENCY_PLANS_ACTIVE`, `MOTORIA_AGENCY_CONTACT_EMAIL`, `MOTORIA_ASSISTED_SALE_ENABLED`, `MOTORIA_ASSISTED_SALE_TERMS_VERSION`, `MOTORIA_ASSISTED_SALE_PRIVATE_RATE|MIN|MAX`, `MOTORIA_ASSISTED_SALE_DEALER_RATE|MIN|MAX`, `MOTORIA_ASSISTED_SALE_ATTRIBUTION_DAYS`, `MOTORIA_ASSISTED_SALE_VERIFICATION_CREDIT`. El tipo de cambio reutiliza `MOTORIA_FINANCING_USD_CRC_RATE`.
