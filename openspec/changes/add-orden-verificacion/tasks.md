# Tareas · add-orden-verificacion

- [x] V73: esquema `verification`, tabla `verification_order` con CHECK de estados, consentimiento, entrega y token; propósito `VERIFICATION_ORDER`; tipo de aviso `VERIFICATION_ORDER`
- [x] Dominio: `VerificationOrder` (máquina de estados), `VerificationPlate`, `VerificationCodes` (`VER-XXXXX`), `ReportTokens`
- [x] Cobro: `VerificationPayments` (`onPaid`/`onUnpaid`), `ChargePort.refundPaid` para la devolución
- [x] Servicio: crear (precio de configuración, consentimiento, límite de órdenes sin pagar), listar, cancelar, compartir, informe; bandeja del backoffice
- [x] Registro con `VehicleRegistryPort.checkForVerification` (reutiliza `run` con propósito `ANALYST`); aliados con `PartnerSchedulingPort`
- [x] REST: `/verification-orders`, `/verification-reports/{token}` (noindex, no-store), `/backoffice/verification-orders`
- [x] Portal: formulario real en `/verificar` (WhatsApp como alternativa), `/mis-verificaciones`, `/informe/:token`, regreso del pago
- [x] Backoffice: bandeja y detalle con acciones; reembolso solo `ADMIN`
- [x] i18n es/en, cobertura y sincronía de enums; `robots.txt` y rutas privadas
- [x] Pruebas: máquina de estados, pago y reembolso, consentimiento, precio, token y vencimiento (backend); ayudas del portal (vitest)
- [ ] Inspección con IA sobre fotos que no son de un anuncio de Motoria (design D8)
- [ ] Reserva de la cita con el aliado desde la orden
- [ ] Revisión legal del texto de autorización del propietario y facturación electrónica del cobro
