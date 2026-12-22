# Tasks

Marcas: (A) agente, (B) dueño. [x] hecho y probado. Rutas relativas a `backend/src/main/java/ai/motoria/payment/`,
`backend/src/test/java/ai/motoria/payment/` y `frontend/`. Sin migración.

## 0. Gestiones del dueño (antes de cobrar)

- [ ] 0.1 (B) **Contrato con un banco adquirente** de Costa Rica que procese comercio electrónico con CyberSource
  (cualquiera: Motoria es agnóstica). Pedir que incluya CRC y/o USD, liquidación a la cuenta de Motoria, tarifas
  (descuento por transacción, contracargos), plazo de reembolsos y si permite anular el mismo día.
- [ ] 0.2 (B) **Marketplace / cobro por cuenta de terceros**: preguntar al adquirente si el contrato permite cobrar
  ventas de accesorios y repuestos de terceros (vendedores o agencias) con la cuenta de Motoria. Si no, hace falta otra
  figura: facilitador de pagos (*payment facilitator*) o agregador registrado con las marcas, sub-comercios, o que cada
  vendedor cobre con su propia cuenta. Revisar también con abogado SUGEF (Ley 7786, art. 15 bis) antes de custodiar o
  repartir dinero de terceros.
- [ ] 0.3 (B) **Cuenta de CyberSource** (merchant ID) de **pruebas** (`businesscentertest.cybersource.com`) y luego de
  **producción** (go-live con soporte de CyberSource; tarda unos 3 días, no se hace en viernes).
- [ ] 0.4 (B) **Perfil de Secure Acceptance** tipo *Hosted Checkout* en cada entorno (no se copian): monedas, tarjetas,
  campos de facturación que pide la página, idioma, *retry limit*, «Transaction Response Page: hosted by you» y
  *Custom Cancel Response Page* con `https://<dominio>/api/payments/returns/cybersource`, *Merchant POST URL*
  `https://<dominio>/api/payments/webhooks/cybersource` (TLS 1.2+). Confirmar que SA se habilita a comercios nuevos (si
  solo ofrecen Unified Checkout, avisar: es otro adaptador).
- [ ] 0.5 (B) **Claves**: *Security Key* del perfil (access key + secret key, HMAC-SHA256, versión 1) y clave REST
  *shared secret* (key id + secreto) en Key Management. Guardarlas en el gestor de secretos y cargarlas en
  `MOTORIA_CYBERSOURCE_P1_*`. Nunca en el repositorio ni por correo.
- [ ] 0.6 (B) **URL pública** del backend con certificado válido (Caddy) antes de activar el perfil.
- [ ] 0.7 (B) **3-D Secure**: pedir a soporte de CyberSource que habilite *Payer Authentication* en el merchant ID y
  elegir 3-D Secure 2 en «Payment Settings» del perfil; confirmar con el adquirente las marcas (Visa Secure, Mastercard
  Identity Check, Amex SafeKey) y el traslado de responsabilidad en contracargos.
- [ ] 0.8 (B) Con el adquirente: decimales de CRC, desactivar aprobaciones parciales si se puede, descriptor que verá el
  tarjetahabiente (se configura en la cuenta), reglas de AVS/CVN/Decision Manager que generan `REVIEW`.
- [ ] 0.9 (B) Antes de marzo de 2027: confirmar con CyberSource si exigen MLE (cifrado de mensajes) para búsquedas,
  anulaciones y reembolsos; Motoria ya usa JWT.
- [ ] 0.10 (B) Facturación electrónica de cada cobro (sigue en `add-integracion-omniabrain`, puerta 0.7 de
  `add-cobros-motoria`).
- [ ] 0.11 (B/A) Primera prueba en el entorno de pruebas con tarjetas de prueba: verificar los puntos de «Pendiente de
  verificar» del design (cadena firmada, forma de Transaction Search, estados de void/refund).

## 1. Backend

- [x] 1.1 (A) Puerto genérico: `checkConfiguration`, `usesHostedForm`/`hostedForm`, `parseBrowserReturn`,
  `reconcilable`/`lookup`, evento `NOTICE`. Evidencia: `integration/PaymentGateway.java`,
  `service/PaymentGateways.java`.
- [x] 1.2 (A) `ChargeService`: `NOTICE` se registra sin cambiar el cobro; el `PAID` guarda la referencia del pago.
  Evidencia: `service/ChargeService.java`, `domain/Charge.java`, `ChargeServiceProviderEventsTest`.
- [x] 1.3 (A) Perfiles por id lógico y moneda, validación sin secretos. Evidencia:
  `integration/cybersource/CybersourceProfile.java`, `CybersourceSettings.java`, `CybersourceSettingsTest`.
- [x] 1.4 (A) Firma de Secure Acceptance y verificación de respuestas. Evidencia: `SecureAcceptanceSignature.java`,
  `SecureAcceptanceResponse.java`, `CybersourceDecision.java`, `SecureAcceptanceSignatureTest` (vectores a mano).
- [x] 1.5 (A) REST: JWT y HTTP Signature, búsqueda, void, refund. Evidencia: `CybersourceRestAuth.java`,
  `CybersourceRestClient.java`, `CybersourceRestAuthTest` (vectores a mano), `CybersourcePaymentGatewayTest`
  (servidor HTTP local).
- [x] 1.6 (A) Adaptador `cybersource`. Evidencia: `CybersourcePaymentGateway.java`, `CybersourcePaymentGatewayTest`.
- [x] 1.7 (A) Formulario firmado y respuesta del navegador. Evidencia: `service/HostedCheckoutService.java`,
  `rest/PaymentResource.java` (`POST /payments/charges/{id}/checkout-form`, `POST /payments/returns/{provider}`),
  `PaymentResourceTest`.
- [x] 1.8 (A) Conciliación en el job de mantenimiento. Evidencia: `service/ChargeReconciliation.java`,
  `service/ChargeMaintenanceJob.java`, `repository/ChargeRepository.java`, `ChargeReconciliationTest`.

## 2. Frontend

- [x] 2.1 (A) `packages/api/src/hostedCheckout.ts` (+ prueba), `Charge.checkoutForm` en `types.ts`.
- [x] 2.2 (A) Portal: `pages/payments/HostedCheckout.tsx` (formulario POST, avisos de resultado) en `PaymentPage.tsx`
  (+ `HostedCheckout.test.tsx`). Textos `hostedPayment.*` en `es.ts` y `en.ts`.

## 3. Despliegue

- [x] 3.1 (A) `deploy/prod/docker-compose.yml`, `.env.example` (solo nombres) y `README.md` («Cobros con CyberSource»).
- [ ] 3.2 (B) APISIX/Caddy: `POST /payments/webhooks/cybersource` y `/payments/returns/cybersource` públicos con cuerpo
  ≤ 64 KiB.
