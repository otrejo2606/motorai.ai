# Canal oficial de WhatsApp con asistente

Parte de la rama `feat/catalogo-vehiculos`. Hoy WhatsApp es solo un enlace `wa.me` (`VITE_MOTORIA_WHATSAPP`): la conversación queda en el teléfono de alguien, no se registra, no crea órdenes y no se puede atender en equipo ni medir.

## Why

La mayoría de los compradores en Costa Rica prefieren escribir por WhatsApp antes que llenar un formulario. Para que ese canal venda y no cueste horas del equipo:

- Debe poder **pedir y pagar** «Verificar otro carro» desde el chat con las mismas reglas que el portal (precio configurado, pago primero, autorización del propietario).
- Debe responder **estados** de verificaciones (`VER-XXXXX`), solicitudes a aliados (`MOT-XXXXX`) y averías (`MOT-A-XXXXX`) sin intervención humana, y las preguntas frecuentes.
- Debe pasar a **una persona** cuando el cliente lo pide o el asistente no entiende, y el backoffice debe ver y contestar esas conversaciones.
- Debe cumplir las reglas de Meta (ventana de atención de 24 h, plantillas aprobadas fuera de ella) y la **Ley 8968** (consentimiento explícito y revocable para avisos proactivos).
- Debe poder **probarse y demostrarse sin Meta** (la verificación del negocio y la aprobación de plantillas toman semanas).

## What Changes

- **Módulo nuevo `messaging`** con el puerto `WhatsAppGateway` y dos adaptadores: `stub` (simulador, sin red; por defecto en desarrollo y demo) y `cloud-api` (WhatsApp Cloud API de Meta: texto y plantillas por Graph API). Credenciales solo desde el entorno.
- **Webhook** `GET/POST /whatsapp/webhook`: verificación de la suscripción (`hub.verify_token`), firma `X-Hub-Signature-256` con el secreto de la app antes de leer nada, idempotencia por id de mensaje de Meta y estados de entrega (`sent`, `delivered`, `read`, `failed`) que solo avanzan.
- **Esquema `messaging` (V75)**: conversación por número (estado `BOT | HUMAN | CLOSED`, operador asignado, último mensaje del cliente para la ventana de 24 h, paso del asistente), mensajes, libro de consentimientos y enlaces a órdenes de verificación, solicitudes y averías. Tipo de aviso `WHATSAPP_HANDOFF`.
- **Asistente por reglas** (en español, de «usted»), con un clasificador intercambiable: menú, «verificar un carro» (placa → nivel → autorización del propietario si es completa → nombre → confirmación → orden `PENDING_PAYMENT` con enlace de pago y código `VER-XXXXX`), estado por código solo para el dueño del número, preguntas frecuentes (precios, qué revisamos, garantía, sello) desde un archivo de textos, `ALTA`/`BAJA` de avisos y paso a una persona al pedirlo o tras dos mensajes no entendidos.
- **Avisos proactivos** por plantilla cuando una verificación o un caso de respaldo cambia de estado, solo a números con consentimiento y detrás de `motoria.whatsapp.notifications.enabled` (apagado por defecto).
- **Backoffice «WhatsApp»**: bandeja con filtros (sin asignar, con persona, con asistente, ventana abierta, cerradas), detalle con línea de tiempo, enlaces a lo relacionado, tomar / devolver al asistente / cerrar, respuesta del operador (deshabilitada fuera de la ventana, con explicación y botón para enviar la plantilla de retomar) y **simulador** (solo con `stub`).

## Impact

- Specs: capacidad nueva `whatsapp-asistente`.
- Código: módulo `messaging`; puertos `VerificationOrderingPort` (implementa `verification`), `CoverageCaseLookupPort` (implementa `coverage`), `UserLookupPort.findUserIdByPhone` (implementa `user`); señal `PersonNotifiedSignal` que dispara `notification`; `NotificationType.WHATSAPP_HANDOFF`; paquetes `api`, `ui` (ícono), `i18n` y backoffice.
- Base de datos: **V75** (esquema `messaging`, tipo de aviso).
- API nueva: `GET|POST /whatsapp/webhook` (público, firmado) y `/backoffice/whatsapp/**` (`BACKOFFICE`, `ADMIN`).
- Configuración: `motoria.whatsapp.*` (ver design D9); variables `MOTORIA_WHATSAPP_*` en `deploy/prod/.env.example`.
- Fuera de esta entrega: verificación del negocio en Meta, registro del número, aprobación de plantillas, clasificador con IA, multimedia y conexión de las variables en `docker-compose.yml` de producción (ver tasks).
