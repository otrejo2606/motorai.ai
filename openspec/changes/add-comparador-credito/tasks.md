# Tasks · add-comparador-credito

Migración **V97**. Base: `feat/catalogo-vehiculos`.

## 0. Puertas del dueño
- [ ] 0.1 (B) Confirmar con Hacienda y el Registro Nacional el impuesto de traspaso (2,5 % sobre el mayor entre precio y valor fiscal) y los derechos de registro y timbres (hoy estimación: ₡20 000 + ₡10 000).
- [ ] 0.2 (B) Confirmar con un notario el IVA sobre honorarios (13 %) y si usará el arancel de referencia.
- [ ] 0.3 (B) Valores vigentes de TBP, Prime y SOFR y quién los actualiza (sembrados el 17 dic 2026, a confirmar).
- [ ] 0.4 (B) Que cada banco confirme sus condiciones publicadas (periodo fijo, referencia, traspaso, seguro, multa, opción de compra, vigencia).

## 1. Backend
- [x] 1.1 V97: columnas nuevas de `loan_product`, `reference_rate` y `transfer_tariff`.
- [x] 1.2 Validaciones en `ProductRequest` y CHECK.
- [x] 1.3 `LoanCostEstimate` (fase fija/variable, residual) y `LoanComparison` (motivos, corrección, orden, ahorro).
- [x] 1.4 `TransferTariff` y `TransferCostEstimator` (tramos, mínimo, IVA, impuesto, registro y timbres; versiones).
- [x] 1.5 `POST /financing/comparisons`; backoffice de referencias y tarifa.
- [x] 1.6 Pruebas: calificación y motivos, cuota, costo total con y sin traspaso, orden, ahorro, moneda, tarifa, permisos.

## 2. Frontend
- [x] 2.1 Tipos, hooks y lógica pura (estado en la URL, etiquetas, barra) con Vitest.
- [x] 2.2 Formulario del producto con los campos nuevos (portal del banco y backoffice).
- [x] 2.3 Comparador del mockup (escritorio y celular), detalle con tabla por año y solicitud al banco elegido.
- [x] 2.4 Backoffice: tasas de referencia y tarifa del traspaso.

## 3. Demo
- [x] 3.1 Semilla: condiciones con variedad y un producto que exige 30 % de prima.
