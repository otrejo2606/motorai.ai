# Propuesta · add-que-carro-me-alcanza

## Por qué
La comparación con otro portal de autos (docs/COMPARATIVA_TRATTOAUTOS_2026-12-28.md, punto 0 de la sección 3) dejó
como primera mejora el camino inverso del financiamiento: partir del presupuesto y llegar a los carros. Hoy
`/financiamiento` va solo del carro al crédito: sin carro elegido pide un precio o manda a `/search` sin filtrar
(«Elegir un carro»). El backend ya calcula `maxPayment` y `maxLoan` por producto con el perfil financiero
(`DebtCapacity`, `CreditSimulator.capacity`), pero solo dentro de una comparación con precio y solo para las ofertas que
califican: no hay forma de pedir «¿cuánto me prestan?» sin un carro, y el portal no usa esos datos.

Capacidad del roadmap (design.md de define-plataforma-motoria): «Precalificación de crédito para bancos» (comparador
de crédito y estudio crediticio, add-comparador-credito y add-estudio-crediticio).

## Qué cambia
- **Backend, un endpoint público nuevo** `POST /financing/affordability` (`@PermitAll`, como
  `/financing/comparisons`; lo limita `RateLimitingFilter` como a todo endpoint): con moneda, prima, plazo y cuota,
  devuelve el precio máximo del carro que financia el mejor producto ofrecido (activo, de banco activo y vigente), con
  su préstamo, cuota, tasa, banco y producto. Sin cuota y con sesión y perfil financiero, la cuota es la capacidad de
  pago del perfil (`DebtCapacity.maxPayment`, la misma del comparador). Sin cuota y sin perfil no calcula nada (dice
  `NONE` y si hay perfil). Lógica pura nueva `Affordability` (dominio) con los límites del producto: plazo, monto mínimo
  y máximo y prima mínima.
- **Portal, `/financiamiento` sin carro**: sección «¿Qué carro me alcanza?» bajo el comparador, con ancla desde el
  aviso «sin carro». Con perfil: «Según su perfil financiero puede pagar hasta ₡X al mes» y «Le alcanza para carros de
  hasta ₡Y» (prima + préstamo máximo del mejor banco); puede escribir otra cuota. Sin sesión o sin perfil: usa la cuota
  de la mejor oferta del comparador de arriba. La prima, el plazo y la moneda siempre salen del comparador: no se
  vuelven a pedir. Debajo, solos, los carros publicados desde el más barato hasta ese precio, cada uno con su cuota
  estimada, y «Ver todos», que abre `/search` con `currency` y `maxPrice` ya puestos.
- **Búsqueda**: chip «Dentro de mi presupuesto» para quien ya calculó (presupuesto de la pestaña en
  `sessionStorage`): aplica el tope y, aplicado, reemplaza la etiqueta del chip de precio.
- **Antigüedad del vehículo** (pedido del dueño: los bancos no financian carros muy viejos): la respuesta trae
  `minModelYear`, el año más antiguo que financia el producto elegido con ese plazo (`maxVehicleAgeYears`), y la fila y
  «Ver todos» solo muestran carros de ese año en adelante (`yearFrom`). En la ficha del vehículo, «Ver opciones de
  financiamiento» se inactiva, con el motivo, si ningún producto financia su año ni con su plazo más corto.
- i18n español e inglés en un módulo nuevo (`affordability.es.ts`, `affordability.en.ts`) y dos textos nuevos
  (`affordability.cars.fromYear`, `ronda2.aside.financeTooOld`).

## Fuera de alcance
- Ordenar la fila por precio justo: el orden es del más barato al tope (decisión del dueño); el veredicto se ve en
  el chip de cada tarjeta.
- El seguro: sin carro no se puede aplicar; el comparador lo aplica al elegir un carro.
- Guardar el presupuesto en el servidor o entre pestañas.
- Cambiar el comparador de crédito con carro (`/listings/:id/financing`).

## Por verificar
- Que los bancos acepten la prima mínima como porcentaje del precio también en el camino inverso (es como la aplica
  hoy `LoanProduct.issues`).
