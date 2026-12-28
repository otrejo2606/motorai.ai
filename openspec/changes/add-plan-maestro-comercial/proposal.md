# Plan maestro comercial: código del anuncio, WhatsApp, precios del piloto y venta asistida

Parte de la rama `feat/catalogo-vehiculos`. Aplica las secciones «Un solo negocio…», «2. Qué paga el vendedor», «4. WhatsApp y recomendaciones» y, como contexto, «5. Cómo cobrar por cada solicitud» del plan maestro.

## Why

- El comprador quiere escribir por WhatsApp, pero hoy la ficha no distingue entre hablar con el vendedor y pedir a Motoria que verifique el carro, y no hay forma de saber de qué anuncio viene un mensaje.
- Los precios del piloto (anuncio básico gratis, destacado, verificación, planes de agencia) deben poder cambiarse sin desplegar código ni tocar la interfaz.
- La venta asistida «Cierre Seguro» es la forma de cobrar por el resultado, no por el anuncio. Solo funciona si las condiciones son claras, voluntarias, versionadas y si nunca se cobra sin un cierre confirmado.

## What Changes

- **Código público del anuncio** `MOT-NNNN` (secuencia de base de datos, estable, único), visible en la ficha, en «Mis anuncios», en las estadísticas y en el texto de «Compartir informe».
- **Dos botones en la ficha** (`/listings/:id`):
  - «Escribir al vendedor»: `GET /listings/{id}/whatsapp` redirige (302) a `wa.me` con un texto editable que incluye el nombre del carro y el código. El número nunca se publica. Sin WhatsApp del vendedor se mantiene el contacto actual (agendar cita).
  - «Pedir verificación»: abre el WhatsApp de Motoria (`VITE_MOTORIA_WHATSAPP`) con «Quiero verificar el {carro} {código}». Sin número configurado va a `/verificar?anuncio={código}`.
- **Clics de salida** de ambos botones contados por visitante y día, mostrados en las estadísticas del vendedor.
- **Asistente de WhatsApp**: reconoce `MOT-NNNN`, enlaza la conversación al anuncio (`listing_id`, enlace `LISTING`) y ofrece los niveles de verificación con la placa ya conocida.
- **Precios del piloto configurables**: anuncio básico gratis por 30 días, destacado de 15 días a USD 14,99 (equivalente en colones), verificación 29 / 99 (109 como alternativa), planes de agencia 10/25/50/100 anuncios a USD 19/39/69/119 al mes (más de 100: cotizar). El plan fija `maxListings` del contrato de agencia de OmniaBrain.
- **Página pública `/agencias`** con la tabla de planes y contacto; el plan se muestra en la página de contratos del backoffice.
- **Venta asistida «Cierre Seguro»**: el vendedor la pide desde «Mis anuncios» aceptando las condiciones versionadas; el backoffice (`/assisted-sales`) registra compradores atribuidos y el cierre; el cierre calcula la comisión y emite el cobro por el puerto de pagos (outbox de OmniaBrain cuando el proveedor es `omniabrain`).

## Impact

- Specs: capacidad nueva `plan-comercial`. Relacionados: `add-whatsapp-asistente` (flujo por código de anuncio), `add-integracion-omniabrain` (límite del contrato por plan, cobro de comisión), `add-promocion-redes` (destacado del piloto).
- Código: módulo nuevo `assistedsale`; `listing` (código, WhatsApp de contacto, clics); `subscription` (catálogo de planes); `messaging`; `verification` (orden por código de anuncio, verificación pagada por placa); `omniabrain` (plan del contrato); `coverage` (códigos de solicitud siempre con una letra); paquetes `api`, `i18n`, portal y backoffice.
- Base de datos: **V79**.
- API nueva: `GET /listings/{id}/whatsapp`, `POST /listings/{id}/verify-click`, `PUT /listings/{id}/contact-whatsapp`, `GET /agency-plans`, `/assisted-sales/**`, `/backoffice/assisted-sales/**`.
- Configuración: ver design D7.
