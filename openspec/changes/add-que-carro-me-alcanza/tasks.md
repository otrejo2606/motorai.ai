# Tareas · add-que-carro-me-alcanza

## A. Backend: precio máximo según el presupuesto

- [x] Lógica pura `Affordability.forProduct`: plazo del producto, `maxLoan`, tope `maxAmount`, prima mínima y
      `minAmount` — `backend/src/main/java/ai/motoria/financing/domain/Affordability.java:50`, `:57`, `:58`, `:63`, `:69`
- [x] DTO `AffordabilityRequest` (validación como `ComparisonRequest`), `Basis` y `AffordabilityView` —
      `backend/src/main/java/ai/motoria/financing/dto/AffordabilityViews.java:23`, `:31`, `:49`
- [x] Servicio: base `PAYMENT`/`PROFILE`/`NONE`, productos ofrecidos y vigentes, capacidad del perfil con
      `DebtCapacity.maxPayment`, mejor producto por precio y tasa, conversión con `ExchangeRate` —
      `backend/src/main/java/ai/motoria/financing/service/AffordabilityService.java:58`, `:63`, `:80`, `:84`, `:88`,
      `:121`, `:130`
- [x] Endpoint público `POST /financing/affordability` con `@PermitAll` y `@Valid @NotNull`, como
      `CreditComparisonResource`; sin cambios en `RateLimitingFilter` (limita por cliente y endpoint a todos) ni en el
      gateway (no hay rutas de `/financing` en `deploy/`) —
      `backend/src/main/java/ai/motoria/financing/rest/AffordabilityResource.java:21`, `:23`
- [x] Pruebas de dominio — `backend/src/test/java/ai/motoria/financing/domain/AffordabilityTest.java:27`, `:35`, `:44`,
      `:51`, `:59`
- [x] Pruebas del servicio (mejor producto, dólares, perfil, `NONE`, plazo fuera de rango) —
      `backend/src/test/java/ai/motoria/financing/service/AffordabilityServiceTest.java:66`, `:93`, `:103`, `:121`, `:131`
- [x] Prueba del recurso (público y validación), patrón de `CreditComparisonResourceTest` (Redis y JWT simulados),
      cuerpos en bloques de texto sin escapes — `backend/src/test/java/ai/motoria/financing/rest/AffordabilityResourceTest.java:54`

## B. Cliente de la API

- [x] Tipos, `useAffordability`, `priceInCurrency`, `estimatedMonthlyPayment` (reutiliza `monthlyPayment` de
      `partsFit.ts`), `affordableListings` y `affordabilityRequestReady` —
      `frontend/packages/api/src/affordability.ts:13`, `:22`, `:63`, `:77`, `:91`, `:118`, `:127`; fila de 12 del más
      barato al tope, sin reordenar por precio justo (decisión del dueño) — `:53`, `:91`
- [x] Pruebas — `frontend/packages/api/src/affordability.test.ts:21`, `:29`, `:42`, `:55`
- [x] Exportar el módulo (sin nombres repetidos en el paquete) — `frontend/packages/api/src/index.ts:38`

## C. Portal: sección «¿Qué carro me alcanza?»

- [x] Presupuesto de la pestaña en `sessionStorage` y `matchesBudget` —
      `frontend/apps/portal-cliente/src/pages/credit/savedBudget.ts:8`, `:32`, `:52`, `:61`
- [x] Sección con perfil, sin perfil y sin sesión; guarda el presupuesto; carros del rango, solos y del más barato al
      tope (`PRICE_ASC`), con cuota estimada y «Ver todos» — `frontend/apps/portal-cliente/src/pages/credit/AffordabilitySection.tsx:34`,
      `:38`, `:96`, `:153`, `:220`, `:269`
- [x] Sin volver a pedir lo que el comparador ya tiene (pedido del dueño): prima en monto, plazo, moneda y cuota de la
      mejor oferta que califica salen del comparador; la sección no tiene campos de prima ni de plazo y la cuota es
      opcional — `frontend/apps/portal-cliente/src/pages/credit/comparatorBudget.ts:7`, `:21`;
      `AffordabilitySection.tsx:124`, `:196`; la cuota sugerida no se guarda como escrita — `AffordabilitySection.tsx:159`;
      cuotas de productos en dólares convertidas a la moneda del comparador y solo ofertas de la comparación vigente —
      `comparatorBudget.ts:21`, `CreditSimulatorPage.tsx:697`; pruebas — `comparatorBudget.test.ts:8`, `:21`, `:36`
- [x] Estilos, incluido el enlace con ancla — `frontend/apps/portal-cliente/src/pages/credit/affordability.css:17`
- [x] Montar la sección en `/financiamiento` sin carro, con el presupuesto del comparador, y enlace `#que-me-alcanza`
      desde el aviso «sin carro» — `frontend/apps/portal-cliente/src/pages/credit/CreditSimulatorPage.tsx:40`, `:41`,
      `:528`, `:697`
- [x] Pruebas de la sección (sin precio arriba solo pide la cuota; con precio arriba no pide nada y usa la cuota de la
      mejor oferta; perfil; sin perfil; ningún banco) — `frontend/apps/portal-cliente/src/pages/credit/AffordabilitySection.test.tsx:129`,
      `:164`, `:180`, `:193`, `:202`; del presupuesto guardado — `frontend/apps/portal-cliente/src/pages/credit/savedBudget.test.ts:10`,
      `:16`, `:25`
- [x] Prueba de la página: la sección y su ancla aparecen sin carro y no con carro —
      `frontend/apps/portal-cliente/src/pages/credit/CreditSimulatorPage.test.tsx:218`

## D. Búsqueda: chip «Dentro de mi presupuesto»

- [x] Chip rápido que aplica moneda y tope sin mínimo, y lo quita — `frontend/apps/portal-cliente/src/pages/search/SearchFilters.tsx:42`,
      `:575`, `:586`
- [x] Etiqueta del chip de precio cuando coincide con el presupuesto —
      `frontend/apps/portal-cliente/src/pages/search/SearchPage.tsx:44`, `:177`
- [x] Pruebas del chip — `frontend/apps/portal-cliente/src/pages/search/SearchPage.test.tsx:290`, `:297`

## E. i18n

- [x] Módulo español e inglés con la misma forma (`LocaleShape<typeof affordabilityEs>`) —
      `frontend/packages/i18n/src/locales/affordability.es.ts`, `frontend/packages/i18n/src/locales/affordability.en.ts`
- [x] Registrar `affordability` — `frontend/packages/i18n/src/locales/es.ts:5`, `:34`; `frontend/packages/i18n/src/locales/en.ts:3`, `:33`

## G. Antigüedad del vehículo (pedido del dueño)

- [x] Año modelo más antiguo que financia el producto elegido —
      `backend/src/main/java/ai/motoria/financing/domain/Affordability.java:39`;
      `backend/src/main/java/ai/motoria/financing/dto/AffordabilityViews.java:53`;
      `backend/src/main/java/ai/motoria/financing/service/AffordabilityService.java:117`
- [x] Pruebas Java — `backend/src/test/java/ai/motoria/financing/domain/AffordabilityTest.java:71`;
      `backend/src/test/java/ai/motoria/financing/service/AffordabilityServiceTest.java:82`
- [x] Cliente: `minModelYear` y `financeableByAge` — `frontend/packages/api/src/affordability.ts:46`, `:104`; prueba —
      `frontend/packages/api/src/affordability.test.ts:64`
- [x] Fila y «Ver todos» con `yearFrom` y aviso de años —
      `frontend/apps/portal-cliente/src/pages/credit/AffordabilitySection.tsx:34`, `:42`, `:57`;
      `frontend/apps/portal-cliente/src/pages/credit/affordability.css:98`; prueba —
      `frontend/apps/portal-cliente/src/pages/credit/AffordabilitySection.test.tsx:164`
- [x] Ficha: «Ver opciones de financiamiento» inactivo con el motivo si ningún banco financia el año —
      `frontend/apps/portal-cliente/src/pages/listing/ListingAside.tsx:31`, `:42`, `:125`, `:140`; pruebas —
      `frontend/apps/portal-cliente/src/pages/ListingDetailPage.test.tsx:198`, `:208`
- [x] Textos — `frontend/packages/i18n/src/locales/affordability.es.ts:35` (y `.en.ts`),
      `frontend/packages/i18n/src/locales/ronda2.es.ts:15` (y `.en.ts`)

## F. Entrega

- [x] Mensaje de commit — `D:/build/tmp/motoria-commit-que-carro-me-alcanza.txt`; antigüedad — `D:/build/tmp/motoria-commit-antiguedad.txt`
- [x] Cuerpo del PR — `D:/build/tmp/motoria-pr-que-carro-me-alcanza.md`
