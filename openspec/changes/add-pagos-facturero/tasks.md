# Tasks

Marcas: (A) agente, (B) dueño.

## 1. Backend
- [x] 1.1 (A) `FactureroSettings` y `FactureroPaymentGateway`: cobro, callback, consulta y reembolso
- [x] 1.2 (A) `PaymentGateway.takes`/`dedicated`, `PaymentGateways.forPurpose` y validación al arrancar
- [x] 1.3 (A) `ChargePort.available(purpose)` en `PromotionService` y `ListingService`
- [x] 1.4 (A) `ChargeService`: vencimiento del enlace, clave del comprobante y mensajes sin cobro (`ping`)

## 2. Configuración y documentación
- [x] 2.1 (A) `application.properties`, `docker-compose.yml`, `.env.example`, `check-env.sh` y README de producción

- [x] 2.2 (A) Portal: `payment.waitingOrPay` y textos de `myPayments` en es y en

## 3. Pruebas
- [x] 3.1 (A) Escritas: `FactureroPaymentGatewayTest`, casos nuevos en `PaymentGatewaysTest` y `ChargeServiceTest`
- [ ] 3.2 (B) CI en verde
- [ ] 3.3 (B) Recorrido real con la llave `test_`: pago, callback, regreso, tiquete y reembolso

## 4. Gestiones
- [ ] 4.1 (B) Desplegar en Facturero `feat/callbacks-clientes` y `fix/pago-sin-verificar` antes de llenar `MOTORIA_FACTURERO_PURPOSES`
- [ ] 4.2 (B) Motoria como emisor en Facturero, con Hacienda y CyberSource de pruebas y luego de producción
- [ ] 4.3 (B) Código CAByS e IVA incluido, confirmados por el contador
