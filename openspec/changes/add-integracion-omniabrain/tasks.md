# Tasks · add-integracion-omniabrain

Base: `feat/catalogo-vehiculos`. Migración por asignar.

## 0. Puertas del dueño
- [ ] 0.1 (B) Documentación de integración de OmniaBrain: webhooks entrantes y salientes, firma, eventos, contratos, cargos, enlaces de pago, comprobantes y tickets.
- [ ] 0.2 (B) Motoria inscrita en Hacienda como emisor, con su certificado de firma cargado en OmniaBrain.
- [ ] 0.3 (B) Medio de cobro conectado a OmniaBrain (tarjeta y SINPE Móvil).
- [ ] 0.4 (B) Catálogo de servicios y planes con códigos CABYS y su IVA.

## 1. Backend
- [ ] 1.1 Módulo `integration/omniabrain`: `OmniaBrainPort`, adaptador manual y adaptador real.
- [ ] 1.2 Bandeja de salida transaccional, firma HMAC, reintentos y conciliación diaria.
- [ ] 1.3 Endpoint de webhooks: firma, ventana de tiempo, idempotencia y bitácora.
- [ ] 1.4 Adaptador de OmniaBrain para el puerto de pagos de `add-cobros-motoria`, con comprobante y nota de crédito.
- [ ] 1.5 Derechos de agencias según el estado del contrato.
- [ ] 1.6 Eventos de uso facturable y de atribución.
- [ ] 1.7 Casos de avería con ticket en OmniaBrain (`add-respaldo-aliados` D4).

## 2. Frontend
- [ ] 2.1 Enlace al comprobante electrónico en «Mis pagos».
- [ ] 2.2 Panel de agencia: plan, estado del contrato y detalle de facturación.
- [ ] 2.3 Backoffice: estado de la integración, eventos pendientes y alertas de conciliación.

## 3. Pruebas y demo
- [ ] 3.1 Pruebas de firma, idempotencia, reintentos, estados y derechos.
- [ ] 3.2 Demo con un simulador de OmniaBrain que responde webhooks de prueba.
