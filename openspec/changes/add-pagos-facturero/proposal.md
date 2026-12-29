# Cobro del anuncio destacado con Facturero

## Why

Decisión del dueño (2026-12-29): usar el CyberSource de Facturero CR para cobrar el anuncio y emitir a la vez el comprobante electrónico, con un callback genérico que Facturero ofrece a cualquier cliente.

## What Changes

- **Proveedor `facturero`** para los servicios de `MOTORIA_FACTURERO_PURPOSES` (`PROMOTION`, `LISTING_PUBLICATION`), junto al proveedor general, que sigue cobrando lo demás. Vacía: ningún cobro cambia.
- El cobro crea una pre-factura `CHECKOUT` en Facturero; el comprador paga allá, vuelve a la página del cobro y Facturero emite el tiquete.
- El pago se confirma con el callback firmado o, si se pierde, con la conciliación existente.
- Los reembolsos usan la llave de API de Facturero, con la clave idempotente de cada reembolso.

## Impact

- Backend: `payment` (`integration/facturero`, `PaymentGateways`, `ChargeService`), `ChargePort.available(purpose)`, `promotion` y `listing`. Sin migración.
- Portal: al volver de pagar se avisa que no se pague de nuevo, y el comprobante se anuncia para cuando Hacienda lo acepte (es y en).
- Requiere `feat/callbacks-clientes` y `fix/pago-sin-verificar` de `facturero-cr-api` desplegadas.
