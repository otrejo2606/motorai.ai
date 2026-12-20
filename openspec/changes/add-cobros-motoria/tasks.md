# Tasks

Fase F5a. Marcas: (A) agente, (B) puerta del dueño. [x] significa escrito; la evidencia de pruebas se anota cuando corrieron. Migraciones reservadas para F5: **V60 a V79** (usada V60). Base: rama `feat/catalogo-vehiculos`.

Rutas de evidencia relativas a `backend/src/main/java/ai/motoria/` (código), `backend/src/main/resources/` (migraciones y configuración), `backend/src/test/java/ai/motoria/` (pruebas) y `frontend/` (portales).

## 0. Puertas del dueño

- [ ] 0.1 (B) Criterio de abogado: cobrar en línea tarifas propias por servicios de Motoria no la convierte en sujeto obligado ante SUGEF (Ley 7786, artículo 15 bis; D7.4 de la base). La custodia del precio de venta sí depende de esa respuesta.
- [ ] 0.2 (B) Contrato con un proveedor de pagos de Costa Rica con checkout alojado (tarjeta y SINPE Móvil), webhooks firmados, idempotencia y reembolsos por API. Después, (A) escribir su adaptador de `PaymentGateway` y configurar `MOTORIA_PAYMENT_PROVIDER`.
- [ ] 0.3 (B) Montos: `MOTORIA_REGISTRY_REQUEST_FEE`, `MOTORIA_INSPECTION_FEE_REMOTE` y `MOTORIA_INSPECTION_FEE_PARTNER`. Cada uno debe cubrir el costo directo (informe registral o pago al aliado, más el costo de la IA), la comisión del proveedor y el IVA. Con un monto menor, Motoria pierde en cada venta.
- [ ] 0.4 (B) Política de reembolso cuando el vendedor cancela una inspección ya pagada (total, parcial o ninguno, según el momento). Hoy la decide el `ADMIN` caso por caso (design D3).
- [ ] 0.5 (B) Apache APISIX: `POST /payments/webhooks/*` público con límite de cuerpo de 64 KiB (y, si el proveedor publica sus IP, lista permitida), `/payments/charges/*` con sesión y `/admin/payments/*` para `BACKOFFICE` y `ADMIN`.
- [ ] 0.6 (B) Secretos en el gestor: `MOTORIA_PAYMENT_SANDBOX_SECRET` (solo fuera de producción) y las credenciales del proveedor real. `MOTORIA_PORTAL_BASE_URL` con la URL pública del portal.
- [ ] 0.7 (B) Facturación electrónica de Hacienda: se emite con OmniaBrain (`add-integracion-omniabrain`); faltan los datos de emisor. Después, (A) emitir el comprobante de cada cobro pagado y la nota de crédito de cada reembolso. Es obligatoria antes de cobrar en producción.
- [ ] 0.8 (B) Decidir si la tarifa de certificación se acredita al vendedor cuando vende por Motoria (depende de F5b para saber cuándo se cierra una venta).

## 1. Plataforma y datos

- [x] 1.1 (A) Puertos entre módulos. Evidencia: `common/domain/ChargePurpose.java`, `common/port/ChargePort.java`, `common/port/PaidServicePort.java`, `common/port/ChargeRequest.java`, `common/port/ChargeSnapshot.java`.
- [x] 1.2 (A) Migración V60: esquema `payment`, `charge` (CHECK de monto, moneda, propósito, estado, `paid_at` y motivo de reembolso; un cobro vivo por solicitud), `provider_event` (único por proveedor y evento), `AWAITING_PAYMENT` y `charge_id` en `vehicle.registry_request` e `inspection.inspection`. Evidencia: `db/migration/V60__cobros_motoria.sql`. `MigrationVersionsTest` acepta V60 a V79.
- [x] 1.3 (A) Configuración `motoria.payment.*` (proveedor `none` por defecto). Evidencia: `application.properties`.

## 2. Módulo `payment`

- [x] 2.1 (A) Dominio `Charge` con transiciones guardadas y `ProviderEvent` sin cuerpo crudo. Evidencia: `payment/domain/Charge.java`, `payment/domain/ProviderEvent.java`.
- [x] 2.2 (A) Puerto `PaymentGateway` y adaptador `sandbox` con HMAC-SHA256. Evidencia: `payment/integration/PaymentGateway.java`, `payment/integration/SandboxPaymentGateway.java`.
- [x] 2.3 (A) Selección del proveedor; rechazo del desconocido y del `sandbox` en producción. Evidencia: `payment/service/PaymentGateways.java`.
- [x] 2.4 (A) `ChargeService`: apertura en la transacción del servicio, procesamiento único y exacto, devoluciones, reintentos y reembolso por el `ADMIN`. Evidencia: `payment/service/ChargeService.java`.
- [x] 2.5 (A) Tarea de mantenimiento: vencimientos y reintentos de reembolso, un cobro por transacción. Evidencia: `payment/service/ChargeMaintenanceJob.java`.
- [x] 2.6 (A) REST: cobro del pagador, pago simulado, webhook firmado, bandeja y reembolso. Evidencia: `payment/rest/PaymentResource.java`, `payment/rest/AdminPaymentResource.java`.

## 3. Servicios cobrados

- [x] 3.1 (A) Informe registral en `AWAITING_PAYMENT` hasta el pago; sin proveedor, la opción no se ofrece. Evidencia: `vehicle/service/RegistryRequestService.java`, `vehicle/service/RegistryRequestPayments.java`, `vehicle/service/VehicleService.java` (tarifa oculta).
- [x] 3.2 (A) Certificación en `AWAITING_PAYMENT` hasta el pago; al pagarse, análisis remoto con las fotos actuales o espera de la cita. Evidencia: `inspection/service/InspectionRequestService.java` (`create`, `submitRemote`, bloqueo `PAYMENT_NOT_AVAILABLE` en `options`), `inspection/service/InspectionPayments.java`, `inspection/domain/Inspection.java`.

## 4. Frontend

- [x] 4.1 (A) Tipos y hooks (`Charge`, `useCharge` con consulta cada 3 s mientras espera, `useSandboxComplete`, `useAdminCharges`, `useRefundCharge`, `safeCheckoutUrl`). Evidencia: `packages/api/src/payments.ts`, `packages/api/src/types.ts`.
- [x] 4.2 (A) Página de pago del portal y redirección desde la certificación y la venta. Evidencia: `apps/portal-cliente/src/pages/payments/PaymentPage.tsx`, `pages/certify/CertificationPage.tsx`, `pages/sell/RegistryStep.tsx`, `App.tsx`.
- [x] 4.3 (A) Bandeja de cobros del backoffice; reembolso solo para el `ADMIN`. Evidencia: `apps/backoffice/src/pages/PaymentsPage.tsx`, `apps/backoffice/src/App.tsx`.
- [x] 4.4 (A) Textos en español e inglés (`payment`, `chargeStatus`, `chargePurpose`, `errors.PAYMENT_*`, `backoffice.payments`, estados `AWAITING_PAYMENT`). Evidencia: `packages/i18n/src/locales/es.ts`, `en.ts`.

## 5. Pruebas

- [x] 5.1 (A) Reglas de dinero: pago exacto, evento repetido, otro monto u otra moneda, pago tardío, servicio no disponible, rechazo, reintento de reembolso, conciliación, otro proveedor, vencimiento y reembolso del `ADMIN`. Evidencia: `payment/ChargeServiceTest.java` (12 pruebas).
- [x] 5.2 (A) Firma del `sandbox`: válida, cuerpo alterado y firma ausente. Evidencia: `payment/SandboxPaymentGatewayTest.java` (4).
- [x] 5.3 (A) REST: webhook de otro proveedor, sin firma y firmado; lectura sin sesión; reembolso negado al `SELLER` y al `BACKOFFICE`; motivo obligatorio. Evidencia: `payment/rest/PaymentResourceTest.java` (7).
- [x] 5.4 (A) Inspección y solicitud del informe: nada sin pago, pago de otro cobro, cancelación y liberación. Evidencia: `inspection/service/InspectionPaymentsTest.java` (6), `vehicle/domain/RegistryRequestPaymentTest.java` (3).
- [x] 5.5 (A) PostgreSQL real: cada estado y resultado de los enums cabe en los CHECK; monto cero, pago sin fecha, cobro vivo duplicado y evento repetido son rechazados. Evidencia: `common/persistence/PostgresIntegrationTest.java` (`chargesFollowTheMoneyRulesInTheDatabase`).
- [x] 5.6 (A) Enums sincronizados con el frontend (`CHARGE_STATUSES`, `CHARGE_PURPOSES`, `REGISTRY_REQUEST_STATUSES`, `INSPECTION_STATUSES`). Evidencia: `common/domain/FrontendEnumSyncTest.java`; `packages/api/src/payments.test.ts` (URL de pago segura).
- [x] 5.7 (A) Corrida completa del 2026-12-12: `mvn -B verify` con PostgreSQL 16, 692 pruebas, 0 fallos y 0 omitidas; frontend `typecheck`, `test` (38) y `build`.

## 6. Pendiente del agente (depende de puertas)

- [ ] 6.1 (A) Adaptador del proveedor real (tras 0.2).
- [ ] 6.2 (A) Comprobante electrónico por cobro y nota de crédito por reembolso (tras 0.7).
- [ ] 6.3 (A) Correo con el recibo del pago (no hay proveedor de notificaciones; el módulo `notification` solo registra).
