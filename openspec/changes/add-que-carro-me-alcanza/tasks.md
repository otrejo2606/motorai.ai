# Tareas · add-que-carro-me-alcanza

## A. Backend: precio máximo según el presupuesto

- [x] Lógica pura `Affordability.forProduct`: plazo del producto, `maxLoan`, tope `maxAmount`, prima mínima y
      `minAmount` — `backend/src/main/java/ai/motoria/financing/domain/Affordability.java:36`, `:44`, `:50`, `:55`
- [x] DTO `AffordabilityRequest` (validación como `ComparisonRequest`), `Basis` y `AffordabilityView` —
      `backend/src/main/java/ai/motoria/financing/dto/AffordabilityViews.java:23`, `:31`, `:47`
- [x] Servicio: base `PAYMENT`/`PROFILE`/`NONE`, productos ofrecidos y vigentes, capacidad del perfil con
      `DebtCapacity.maxPayment`, mejor producto por precio y tasa, conversión con `ExchangeRate` —
      `backend/src/main/java/ai/motoria/financing/service/AffordabilityService.java:58`, `:65`, `:80`, `:81`, `:88`,
      `:120`, `:129`
- [x] Endpoint público `POST /financing/affordability` con `@PermitAll` y `@Valid @NotNull`, como
      `CreditComparisonResource`; sin cambios en `RateLimitingFilter` (limita por cliente y endpoint a todos) ni en el
      gateway (no hay rutas de `/financing` en `deploy/`) —
      `backend/src/main/java/ai/motoria/financing/rest/AffordabilityResource.java:21`, `:23`
- [x] Pruebas de dominio — `backend/src/test/java/ai/motoria/financing/domain/AffordabilityTest.java:27`, `:35`, `:44`,
      `:51`, `:59`
- [x] Pruebas del servicio (mejor producto, dólares, perfil, `NONE`, plazo fuera de rango) —
      `backend/src/test/java/ai/motoria/financing/service/AffordabilityServiceTest.java:67`, `:81`, `:91`, `:109`, `:119`
- [x] Prueba del recurso (público y validación), patrón de `CreditComparisonResourceTest` (Redis y JWT simulados),
      cuerpos en bloques de texto sin escapes — `backend/src/test/java/ai/motoria/financing/rest/AffordabilityResourceTest.java:54`

## B. Cliente de la API

- [x] Tipos, `useAffordability`, `priceInCurrency`, `estimatedMonthlyPayment` (reutiliza `monthlyPayment` de
      `partsFit.ts`), `affordableListings` y `affordabilityRequestReady` —
      `frontend/packages/api/src/affordability.ts:13`, `:22`, `:61`, `:75`, `:89`, `:97`, `:106`; fila de 12 del más
      barato al tope, sin reordenar por precio justo (decisión del dueño) — `:51`, `:89`
- [x] Pruebas — `frontend/packages/api/src/affordability.test.ts:20`, `:28`, `:41`, `:54`
- [x] Exportar el módulo (sin nombres repetidos en el paquete) — `frontend/packages/api/src/index.ts:38`

## C. Portal: sección «¿Qué carro me alcanza?»

- [x] Presupuesto de la pestaña en `sessionStorage` y `matchesBudget` —
      `frontend/apps/portal-cliente/src/pages/credit/savedBudget.ts:8`, `:32`, `:52`, `:61`
- [x] Sección con perfil, sin perfil y sin sesión; guarda el presupuesto; carros del rango, solos y del más barato al
      tope (`PRICE_ASC`), con cuota estimada y «Ver todos» — `frontend/apps/portal-cliente/src/pages/credit/AffordabilitySection.tsx:31`,
      `:35`, `:83`, `:140`, `:207`, `:256`
- [x] Sin volver a pedir lo que el comparador ya tiene (pedido del dueño): prima en monto, plazo, moneda y cuota de la
      mejor oferta que califica salen del comparador; la sección no tiene campos de prima ni de plazo y la cuota es
      opcional — `frontend/apps/portal-cliente/src/pages/credit/comparatorBudget.ts:7`, `:21`;
      `AffordabilitySection.tsx:111`, `:183`; la cuota sugerida no se guarda como escrita — `AffordabilitySection.tsx:146`;
      cuotas de productos en dólares convertidas a la moneda del comparador y solo ofertas de la comparación vigente —
      `comparatorBudget.ts:21`, `CreditSimulatorPage.tsx:697`; pruebas — `comparatorBudget.test.ts:8`, `:21`, `:36`
- [x] Estilos, incluido el enlace con ancla — `frontend/apps/portal-cliente/src/pages/credit/affordability.css:17`
- [x] Montar la sección en `/financiamiento` sin carro, con el presupuesto del comparador, y enlace `#que-me-alcanza`
      desde el aviso «sin carro» — `frontend/apps/portal-cliente/src/pages/credit/CreditSimulatorPage.tsx:40`, `:41`,
      `:528`, `:697`
- [x] Pruebas de la sección (sin precio arriba solo pide la cuota; con precio arriba no pide nada y usa la cuota de la
      mejor oferta; perfil; sin perfil; ningún banco) — `frontend/apps/portal-cliente/src/pages/credit/AffordabilitySection.test.tsx:129`,
      `:162`, `:174`, `:187`, `:196`; del presupuesto guardado — `frontend/apps/portal-cliente/src/pages/credit/savedBudget.test.ts:10`,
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

## F. Entrega

- [x] Mensaje de commit — `D:/build/tmp/motoria-commit-que-carro-me-alcanza.txt`
- [x] Cuerpo del PR — `D:/build/tmp/motoria-pr-que-carro-me-alcanza.md`
