# Design: «¿Qué carro me alcanza?»

## D1. Por qué hace falta un endpoint (backend mínimo)

- `maxLoan` existe solo dentro de `CreditSimulator.capacity`, que corre en la simulación (exige `listingId`) y en la
  comparación (exige precio, y solo para las ofertas que califican: con un precio de sondeo, las que no califican por
  monto no traen capacidad). No hay forma de obtenerlo sin carro.
- Calcularlo en el portal con `GET /financing/products` y `GET /me/financial-profile` obligaría a copiar en
  TypeScript `DebtCapacity.maxPayment`, la conversión del perfil a la moneda de cada producto, la vigencia
  (`isValidOn`) y los límites de cada producto. Se prefirió un endpoint que reutiliza el dominio existente.
- Alcance del backend, todo en archivos nuevos: `domain/Affordability` (puro), `dto/AffordabilityViews`,
  `service/AffordabilityService`, `rest/AffordabilityResource`. No hay migración, ni cambio de esquema, ni código de
  error nuevo, ni cambio en `CreditComparisonService`.

## D2. `POST /financing/affordability`

- `@PermitAll` a nivel de clase, como `CreditComparisonResource`; `RateLimitingFilter` limita por cliente y endpoint
  también a los anónimos, sin cupo diario (igual que la comparación). No consulta el CIC ni guarda nada.
- Entrada `AffordabilityRequest`: `currency` (`CRC|USD`), `downPayment` (≥ 0, obligatoria), `termMonths` (1 a 120) y
  `monthlyPayment` (> 0, opcional). Validación con Bean Validation: 400 como en la comparación.
- Base de la cuota (`Basis`): `PAYMENT` si llega `monthlyPayment`; si no, `PROFILE` con sesión y perfil financiero
  (`BuyerProfileService.profileOf`); si no, `NONE` y no se recorren los productos. La respuesta siempre dice
  `signedIn` y `hasProfile`, así el portal sabe si pedir la cuota.
- Productos: `LoanProductRepository.offered()` (activos de bancos activos) filtrados por `isValidOn(hoy en Costa
  Rica)`, lo mismo que la comparación. Para cada uno, en su moneda: cuota = la escrita convertida con
  `ExchangeRate.convert`, o `DebtCapacity.maxPayment(presupuesto del perfil convertido, maxDebtRatioPct del producto)`
  (la misma conversión que `CreditComparisonService.budget`); prima convertida igual.
- `Affordability.forProduct` (puro): vacío si el plazo está fuera de `[minTermMonths, maxTermMonths]` o la cuota no es
  positiva. Préstamo = `Amortization.maxLoan(cuota, annualRate, plazo)`, tope `maxAmount`. Precio = prima + préstamo,
  tope `prima × 100 / minDownPaymentPct` (la prima mínima es un porcentaje del precio, como en `LoanProduct.issues`).
  El préstamo efectivo es precio − prima; vacío si no llega a `minAmount` o no es positivo. Cuota del préstamo
  efectivo con `Amortization.payment`. La antigüedad del vehículo no se aplica: no hay carro.
- Tasa: `annualRate` de cada producto, la tasa inicial con la que la comparación calcula la primera cuota
  (`LoanComparison.evaluation` pasa `product.getAnnualRate()` a `LoanCostEstimate`). No se inventa una tasa de
  referencia: la «mejor tasa» es la del producto ganador.
- Mejor producto: el de mayor precio máximo en la moneda pedida (convertido y truncado a la unidad); a igual precio, el
  de menor tasa. Sin ninguno, la respuesta trae los campos del producto nulos (y la cuota tope si fue escrita).
- Respuesta `AffordabilityView`: precio máximo, préstamo, cuota tope (`maxMonthlyPayment`, la escrita o la capacidad
  del perfil para el producto ganador), cuota del préstamo, tasa, producto, banco, moneda del producto, tipo de cambio
  (`ExchangeRate.colonesPerDollar()`, el mismo de la comparación) y productos considerados.

## D3. Moneda y tope en colones

- El presupuesto va en la moneda del portal (`appConfig.currency`, CRC en Costa Rica). El backend convierte a la moneda
  de cada producto y vuelve con el tipo de cambio de referencia del comparador (BCCR del día o el configurado).
- La búsqueda ya compara un tope en una moneda contra anuncios en CRC y USD: `currency` es la moneda de
  `minPrice/maxPrice` y el filtro usa las columnas normalizadas `price_crc`/`price_usd` (V122, `ListingFilter`,
  `ListingSearchSql`). El portal solo manda `currency` y `maxPrice`; no convierte anuncios para filtrar.
- La búsqueda ya excluye «Precio a consultar» cuando hay filtro de precio (`AND NOT l.price_on_request`) y lo ordena al
  final; el portal además descarta todo anuncio sin precio público antes de mostrarlo.
- La cuota estimada de cada carro convierte el precio del anuncio a la moneda del presupuesto con `toCurrency` y el
  `exchangeRate` de la respuesta.

## D4. Cuota estimada sin una consulta por carro

- `estimatedMonthlyPayment` (nuevo, `packages/api/src/affordability.ts`) reutiliza `monthlyPayment` de
  `packages/api/src/partsFit.ts` (sistema francés, redondeo a la unidad), la única función de cuota del portal: el
  comparador calcula sus cuotas en el backend. Préstamo = precio convertido − prima; tasa y plazo del producto
  ganador. Si la prima cubre el precio, «La prima cubre el precio».

## D5. Carros del presupuesto

- Decisión del dueño: los carros salen solos, desde el más barato hasta el tope. `useListings` con
  `emptySearch(moneda)`, `maxPrice` y `sort: PRICE_ASC`, 24 anuncios (`AFFORDABLE_FETCH_SIZE`); `affordableListings`
  quita los que no tienen precio público y muestra 12 en el orden de la búsqueda. El precio justo no cambia el orden:
  se ve en el chip de cada `ListingCard`, que se reutiliza sin cambios, con la cuota debajo.
- «Ver todos»: `/search?` + `serializeSearch` del mismo estado (`currency`, `maxPrice`, `sort=PRICE_ASC`).
- Antigüedad: con `minModelYear` de la respuesta (ver D9) el estado lleva además `yearFrom`, en la fila y en «Ver
  todos».

## D9. Antigüedad del vehículo

- Regla única, la de `LoanProduct.issues`: edad al terminar = año actual (Costa Rica) − año modelo + ⌈plazo/12⌉, y no
  puede pasar de `maxVehicleAgeYears`.
- «¿Qué carro me alcanza?»: `Affordability.minModelYear(maxEdad, plazo, año)` = año + ⌈plazo/12⌉ − maxEdad (null sin
  límite) para el producto elegido, en `AffordabilityView.minModelYear`. Se usa el del producto ganador (el que
  financia el carro más caro); otro producto con tope menor podría admitir carros más viejos, y esos se ven al elegir el
  carro en el comparador.
- Ficha del vehículo: `ListingAside` ya pide la comparación del anuncio para la «cuota desde»; `useListingCredit` usa
  sus ofertas (`maxVehicleAgeYears`, `minTermMonths`) con `financeableByAge` y, si ninguna admite el año ni con su plazo
  más corto, cambia el enlace por un botón inactivo con el motivo (`aria-describedby`). Sin año, sin ofertas o sin
  respuesta no se bloquea. Solo se usa la comparación de ese anuncio (`listingId`), no la anterior que se sigue
  mostrando mientras carga. Sin consultas nuevas.

## D6. Formulario y estado

- Sección `AffordabilitySection` dentro del artículo del comparador, después de la cuadrícula, solo sin carro elegido
  (`/financiamiento`); id `que-me-alcanza` con enlace desde el aviso «sin carro». No usa la URL: `update()` del
  comparador reescribe los parámetros desde su estado y borraría los propios.
- Decisión del dueño: no se vuelve a pedir lo que el comparador de arriba ya tiene. `comparatorBudget`
  (`comparatorBudget.ts`) arma con su estado la moneda, la prima en monto (precio escrito × prima %; 0 sin precio), el
  plazo y la cuota más baja de sus ofertas que califican, y la página se lo pasa a la sección. La sección no tiene
  campos de prima ni de plazo: muestra «Prima de … y plazo de … meses, del comparador de arriba».
- Cuota: con sesión, primero consulta sin cuota; si responde `PROFILE` usa la capacidad del perfil y ofrece «Escribir
  otra cuota». Si no hay perfil o no hay sesión, usa la cuota de la mejor oferta del comparador («Usamos la cuota de la
  mejor oferta de arriba») y el campo de cuota es opcional, para probar otra. Solo sin cuota sugerida (sin precio en
  el comparador o sin ofertas que califiquen) y sin perfil hay que escribirla. Las cuotas de cada oferta vienen en la
  moneda de su producto: se convierten a la moneda del comparador con su tipo de cambio antes de elegir la más baja, y
  solo se usan las ofertas de la comparación vigente (no las de un resultado anterior que se sigue mostrando). Espera de 350 ms, como el comparador; resultado anterior atenuado mientras llega el nuevo.
- `sessionStorage` (`motoria.budget`, solo la pestaña): moneda, precio máximo, prima, plazo y la cuota solo si la
  persona la escribió (nunca datos del perfil ni la cuota sugerida). Restaura la cuota escrita y alimenta el chip de la
  búsqueda.

## D7. Chip «Dentro de mi presupuesto» en la búsqueda

- Se incluye porque es barato: con un presupuesto guardado, `QuickChips` muestra el chip; al pulsarlo aplica
  `currency` y `maxPrice` del presupuesto y quita `minPrice`; pulsado de nuevo quita el tope. Cuando la búsqueda
  coincide con el presupuesto (`matchesBudget`), el chip activo del precio dice «Dentro de mi presupuesto · hasta ₡X»
  en vez del rango. Sin presupuesto guardado no aparece nada. No cambia `searchState` ni la URL.

## D8. Pruebas

- Java: `AffordabilityTest` (dominio, valores exactos con tasa 0 y la inversa con 12 %), `AffordabilityServiceTest`
  (mejor producto, conversión USD, perfil, `NONE`, plazo fuera de rango) y `AffordabilityResourceTest` (público y
  validación).
- Vitest: `affordability.test.ts` (conversión, cuota con `monthlyPayment`, fila del más barato al tope sin precio a consultar, cuándo consultar),
  `savedBudget.test.ts`, `comparatorBudget.test.ts` (prima en monto, cuota más baja que califica, conversión de una
  cuota en dólares, sin precio) y `AffordabilitySection.test.tsx` (sin precio arriba solo pide la cuota y usa la prima
  y el plazo del comparador, con carros y «Ver todos»; con precio arriba no pide nada y usa la cuota de la mejor
  oferta; con perfil; con sesión sin perfil; sin producto que financie).
