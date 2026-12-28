# Integración con OmniaBrain: contratos, facturación, cobro y reclamos

## Why

Motoria crece: a los anuncios y la certificación se suman seguros, garantías, financiamiento, suscripciones de agencias y convenios con aseguradoras, talleres, bancos y notarías. Todo eso genera trabajo administrativo que la plataforma no tiene:
- contratos con vigencia y renovación;
- facturación electrónica de Hacienda;
- cobro único y mensual;
- cuentas por cobrar y por pagar;
- liquidaciones a aliados;
- conciliación y contabilidad;
- mesa de servicio para reclamos.

OmniaBrain, la plataforma de gestión del grupo, ya resuelve todo esto. Decisión del dueño (2026-12-20): los contratos, la facturación electrónica, el cobro y la facturación mensual por contrato se trasladan a OmniaBrain, igual que la operación de reclamos.

## What Changes

- **OmniaBrain es el sistema de registro de lo administrativo:**
  - clientes;
  - contratos y planes;
  - facturación electrónica;
  - cobro y cobranza;
  - cuentas por cobrar y por pagar;
  - liquidaciones y contabilidad;
  - tickets de reclamos.
- **Motoria sigue siendo el sistema de registro del producto:**
  - vehículos, anuncios, informes y certificaciones;
  - solicitudes a aliados con atribución;
  - casos de avería vistos por el comprador;
  - consentimientos.
- **Puerto nuevo `OmniaBrainPort`**, con webhooks firmados en ambos sentidos, idempotencia, bandeja de salida (outbox), reintentos y conciliación diaria. Un adaptador manual funciona mientras llega la documentación de integración.
- **Ajustes a otros cambios:**
  - `add-cobros-motoria`: la puerta 0.7 de facturación electrónica se resuelve con OmniaBrain, y el cobro se puede hacer con un adaptador de OmniaBrain para el puerto de pagos existente;
  - `add-respaldo-aliados`: la liquidación, la conciliación y los reclamos se operan en OmniaBrain.

## Impact

- Backend:
  - módulo `integration/omniabrain`: puerto, adaptadores, outbox y recepción de webhooks;
  - eventos de cobro, uso, atribución, contrato y caso;
  - derechos (entitlements) de agencias según el estado del contrato.
- Backoffice: vista de solo lectura del estado del contrato, de las facturas y del estado de la integración, con alertas.
- Sin cambios para el comprador, salvo el enlace al comprobante electrónico de cada pago.
