# Tasks · add-integracion-omniabrain

Base: `feat/catalogo-vehiculos`. Migración `V76__integracion_omniabrain.sql`.

## 0. Puertas del dueño
- [ ] 0.1 (B) Documentación de integración de OmniaBrain: webhooks entrantes y salientes, firma, eventos, contratos, cargos, enlaces de pago, comprobantes y tickets.
- [ ] 0.2 (B) Motoria inscrita en Hacienda como emisor, con su certificado de firma cargado en OmniaBrain.
- [ ] 0.3 (B) Medio de cobro conectado a OmniaBrain (tarjeta y SINPE Móvil).
- [ ] 0.4 (B) Catálogo de servicios y planes con códigos CABYS y su IVA.

## 1. Backend
- [x] 1.1 Módulo `integration/omniabrain`: `OmniaBrainPort`, adaptador manual y adaptador real (`http` genérico y configurable; el mapeo final espera la puerta 0.1).
- [x] 1.2 Bandeja de salida transaccional, firma HMAC, reintentos y conciliación diaria.
- [x] 1.3 Endpoint de webhooks: firma, ventana de tiempo, idempotencia y bitácora.
- [x] 1.4 Adaptador de OmniaBrain para el puerto de pagos de `add-cobros-motoria`, con comprobante y nota de crédito.
- [x] 1.5 Derechos de agencias según el estado del contrato (suspendida o terminada: sin anuncios nuevos; límite de anuncios del plan). Pendiente: qué pasa con los anuncios vigentes al terminar el periodo pagado.
- [x] 1.6 Eventos de uso facturable (destacados y verificaciones pagadas por agencias con contrato) y de atribución. Pendiente: contactos calificados por convenio.
- [x] 1.7 Casos de avería con ticket en OmniaBrain (`add-respaldo-aliados` D4).

## 2. Frontend
- [x] 2.1 Enlace al comprobante electrónico en «Mis pagos».
- [ ] 2.2 Panel de agencia: plan, estado del contrato y detalle de facturación.
- [x] 2.3 Backoffice: estado de la integración, eventos pendientes y alertas de conciliación.

## 3. Pruebas y demo
- [x] 3.1 Pruebas de firma, idempotencia, reintentos, estados y derechos.
- [x] 3.2 Demo con un simulador de OmniaBrain que responde webhooks de prueba.

## 4. Al llegar la documentación de OmniaBrain (puerta 0.1)
- [ ] 4.1 Mapear eventos, rutas, cabeceras y esquema de firma del adaptador `http` (`OmniaBrainSignature`, `motoria.omniabrain.http.*`).
- [ ] 4.2 Prueba de contrato contra el ambiente de pruebas de OmniaBrain; luego `MOTORIA_OMNIABRAIN_ADAPTER=http` y `MOTORIA_PAYMENT_PROVIDER=omniabrain`.
- [ ] 4.3 Consulta del detalle de facturación mensual para el panel de agencia (2.2).
