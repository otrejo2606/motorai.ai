# Pagos en línea con CyberSource (Visa Acceptance)

Parte de la rama `feat/catalogo-vehiculos`. Decisión del dueño (2026-12-22): «pago en línea desde el inicio, CyberSource
Visa», **agnóstico al banco adquirente** (cualquier banco de Costa Rica que procese con CyberSource) y decisiones según
buenas prácticas.

## Why

`add-cobros-motoria` dejó el módulo de pagos detrás de un puerto (`PaymentGateway`) con dos proveedores que no mueven
dinero real (`sandbox`) o dependen de un tercero (`omniabrain`). Para cobrar con tarjeta desde el inicio hace falta un
proveedor real. CyberSource es la plataforma de Visa que usan los bancos adquirentes de Costa Rica para comercio
electrónico; con su página de pago alojada la tarjeta nunca pasa por Motoria (alcance PCI DSS mínimo).

## What Changes

- **Proveedor `cybersource`** (`motoria.payment.provider=cybersource`), un adaptador más de `PaymentGateway`; `sandbox`
  y `omniabrain` siguen igual y la demo sigue con `sandbox`.
- **Secure Acceptance Hosted Checkout**: Motoria firma (HMAC-SHA256) los campos de cada intento y el navegador los envía
  por POST a la página de CyberSource; la respuesta al navegador solo elige la página de resultado; el cobro cambia
  solo con la notificación servidor a servidor (*merchant POST*) verificada por firma, o con la conciliación.
- **REST API** (solo JDK): conciliación de cobros pendientes (Transaction Search), anulación (*void*) y reembolso
  (*follow-on refund*) idempotentes, con autenticación JWT de secreto compartido (recomendada por CyberSource) o HTTP
  Signature (en desuso desde marzo de 2027).
- **Puerto genérico ampliado** sin tocar a quien cobra: checkout por formulario (`hostedForm`), respuesta del navegador
  (`parseBrowserReturn`), conciliación (`lookup`), evento informativo (`NOTICE`) y validación de configuración al
  arrancar. Cualquier módulo que cobre por `ChargePort` (inspección, informe, publicación, marketplace…) lo usa sin
  cambios, y otra pasarela futura se agrega como otro adaptador.
- **Varios perfiles a la vez**, por id lógico y moneda (por ejemplo uno para CRC y otro para USD, o el banco nuevo junto
  al anterior mientras este conserve cobros reembolsables). Nada del código ni de la configuración nombra un banco.
- **Portal**: botón «Pagar con tarjeta» que pide los campos firmados y envía el formulario; mensajes «Pago aprobado»,
  «Pago rechazado», «Pago en revisión», «Pago cancelado» y error, en usted, en español e inglés.
- **Despliegue**: variables `MOTORIA_CYBERSOURCE_*` (solo nombres en `.env.example`), documentadas en `deploy/prod`.

## Impact

- Código: `backend/src/main/java/ai/motoria/payment/**` (adaptador nuevo `integration/cybersource`, puerto, servicio y
  recurso), `frontend/packages/api` (`hostedCheckout.ts`, tipo `Charge.checkoutForm`), portal
  (`pages/payments/HostedCheckout.tsx`, `PaymentPage.tsx`) y textos `hostedPayment.*`.
- Datos: **sin migración**. La referencia del proveedor (`provider_ref`, 120) guarda `perfil:cobro[:transacción]`; los
  eventos `NOTICE` caben en `provider_event.type` (20).
- No toca el marketplace (`parts`) ni sus páginas: cobra por el puerto existente.
