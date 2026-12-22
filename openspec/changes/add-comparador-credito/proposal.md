# Comparador de crédito: condiciones que publica cada banco, costo total y solicitud al banco elegido

## Why

El dueño aprobó (diciembre 2026) un comparador de crédito con el mockup `credito.png`: el comprador ve, con su precio, su prima, su plazo y su moneda, qué productos de los bancos califican y por qué no los demás, la cuota y el **costo total** (con comisión y traspaso), y cuánto ahorra con la oferta más barata. **No hay solicitud única a todos los bancos**: Motoria compara con los datos que publica cada banco y el comprador elige un producto y solicita a ese banco (el flujo de solicitud que ya existe en `add-estudio-crediticio`). El traspaso no es un monto fijo: se estima con el arancel de referencia del Colegio de Abogados.

## What Changes

- **Datos nuevos del producto** (banco en su portal y ADMIN en el backoffice): años de tasa fija y, después, referencia (TBP, Prime, SOFR u otra) más margen; traspaso incluido; seguro con la aseguradora que elija la persona o la del banco; multa por pago anticipado (% y años); opción de compra del leasing (%); fecha de actualización de las condiciones (automática) y vigencia (las vencidas no se comparan).
- **Motor de comparación** `POST /financing/comparisons` (público; con sesión y perfil añade la capacidad de pago): entrada precio (o anuncio), prima en % o monto, plazo, moneda y orden. Para cada producto activo y vigente: califica o no y por qué (prima mínima, plazo, monto, antigüedad del carro, moneda), con la corrección sugerida y la cuota recalculada; cuota con la tasa del periodo inicial; fase variable estimada con la referencia vigente + margen; costo total; orden por costo total (defecto), cuota, tasa o prima mínima; «Ahorra» = costo más caro − más barato entre los que califican.
- **Estimador de traspaso** (servicio reutilizable `TransferCostEstimator`): honorarios por tramos (Decreto 41457-JP arts. 74 y 82, reformado por el 43704-JP-MEIC) sobre el mayor entre precio y valor fiscal, mínimo de referencia ₡60 500, IVA sobre honorarios, impuesto de traspaso, registro y timbres; versiones con vigencia y fuente administrables en el backoffice.
- **Tasas de referencia** vigentes (TBP, Prime, SOFR) administrables en el backoffice.
- **Portal**: el simulador del anuncio (`/listings/:id/financing`) y la página nueva `/financiamiento` (sin carro, con precio) pasan a ser el comparador del mockup: pasos visibles, panel con el carro, precio, prima con deslizador y atajos, plazo y moneda, resumen oscuro, banda «Ahorra», tarjetas con etiquetas, «Recalcular con X %» para los que no califican, detalle con tabla de amortización por año, condiciones y desglose del traspaso, y la solicitud a ese banco. Estado en la URL. «Financiamiento» en el menú principal.
- **Migración V97** y semilla demo con variedad.

## Impact

- Specs: delta de `precalificacion-credito`.
- Código: `financing` (dominio `LoanComparison`, `LoanCostEstimate`, `TransferTariff`, `ReferenceRate`, `ProductConditions`; servicios `CreditComparisonService`, `TransferCostEstimator`; recursos `CreditComparisonResource`, `ComparisonAdminResource`), `ProductRequest`/`ProductView` con los campos nuevos; `@motoria/api` (tipos, hooks y lógica pura), `LoanProductForm`, portal (comparador), backoffice (referencias y tarifa), i18n `creditCompare.*`.
- Reemplaza la comparativa en tabla de `add-estudio-crediticio` (`compareCreditOptions`): el orden y los totales ahora los calcula el backend. `POST /financing/simulations` queda sin uso en el portal (se conserva por compatibilidad).
