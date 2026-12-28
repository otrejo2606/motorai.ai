# Comparativa con TRATTO (trattoautos.com): qué conviene incorporar a Motoria

Fecha: 2026-12-28. Fuente: lectura del sitio público (portada, /vehiculos, una ficha, /vende-tu-carro, /financiacion,
/para-concesionarios, /como-funciona, robots.txt y sitemap.xml) y revisión del código de Motoria en esta rama.

TRATTO es un marketplace **colombiano** (Medellín, precios en COP, historial contra RUNT y Fasecolda). No es
competencia directa en Costa Rica, pero resuelve bien varios puntos de confianza y de lectura rápida que Motoria
puede adoptar.

## 1. Resumen

- **En funcionalidad, Motoria es mucho más amplio.** TRATTO no tiene cuentas, alertas, búsquedas guardadas, mapa,
  guía de precios, notarios, accesorios, servicios, seguros ni idiomas. Todo su sitio gira en torno a un chat (Tracy)
  y a WhatsApp.
- **En presentación, TRATTO hace mejor tres cosas:**
  1. Pone la confianza **en la tarjeta del listado**: precio frente al mercado e historial del carro.
  2. Ordena la ficha con anclas y una barra fija de compra.
  3. Avisa con honestidad la antigüedad de los datos y si las fotos son reales.
- **Lo que vale la pena copiar es casi todo presentación** sobre datos que Motoria ya tiene: fecha de consulta al
  Registro, precio justo, comprobaciones del anuncio, único dueño, gravámenes. Es poco esfuerzo para el impacto que
  tiene.

## 2. Comparación por área

| Área | TRATTO | Motoria hoy | Brecha |
|---|---|---|---|
| Buscador de portada | Solo texto libre hacia el chat | Buscador estructurado (HeroSearch), marcas, carrocerías, destacados, cercanos | TRATTO es peor; opcional: entrada en lenguaje natural hacia /assistant |
| Filtros | 9 grupos con conteo (marca, precio por tramos, año, km, combustible, caja, «papeles») | 28 grupos con facetas en vivo, incluidos marchamo, RTV vigente, único dueño, traspaso notarial y sello | Ninguna. Motoria cubre «papeles» con TAX_PAID, INSPECTION_CURRENT, TRUST_LEVEL y NOTARIAL_TRANSFER |
| Tarjeta del listado | Precio frente a la mediana del mercado («$3,5 M por debajo»), chips de historial (reclamaciones, propietarios, peritaje), contador de fotos, origen de la foto | Recién publicado, bajó de precio, Sello Motoria, inspeccionado, «no me interesa» | **Falta el precio frente al mercado y los chips de historial** |
| Ficha: navegación | Anclas (Cuota, Historial, Ficha técnica, Agendar, Similares) y barra fija con precio y «Comprar» | Ficha muy completa pero larga; solo existe el ancla #agendar; barra de acciones solo en móvil | **Faltan anclas y la barra fija en escritorio** |
| Ficha: historial | 9 comprobaciones separadas en «Al día» y «A resolver antes de cerrar», con fecha de consulta y aviso «puede haber cambiado» | `listingChecks` (Registro, identidad, inspección, RTV, kilometraje) en estado verificado o pendiente, con fecha | **Falta agrupar en «Al día / Por resolver», sumar gravámenes y marchamo, y avisar cuando el dato es viejo** |
| Fotos | Etiqueta «Imagen de referencia» o «sin verificar», y botón para pedir fotos reales con el tablero | Captura guiada con RA y clasificador de ángulo (YOLO), pero la ficha no dice qué fotos salieron de ahí | **Diferenciador desaprovechado: marcar las fotos tomadas con captura guiada** |
| Precio | Dispersión de 40 avisos similares y mediana | FairPricePanel, comparables, guía de precios, costo de uso | Ninguna en la ficha; falta llevar el resultado a la tarjeta |
| Cuota | Cuota estimada junto al precio y simulador con tasa de referencia | «Cuota desde» en la ficha, simulador y comparador de bancos | Ninguna |
| «¿Qué carro me alcanza?» | En /financiacion se parte del presupuesto (cuota o capacidad de pago) y el sitio muestra los carros que se pueden comprar | El simulador va solo del carro al crédito. Sin carro elegido, ofrece un enlace a /search sin filtrar. El backend **ya calcula** `maxPayment` y `maxLoan` por producto bancario con el perfil financiero (`DebtCapacity`) | **Falta el camino inverso: del presupuesto a los carros que alcanzan** |
| Agendar | 3 pasos con intención: conocerlo, probarlo, cotización, pregunta u oferta | Citas en puntos seguros por horario | **Falta elegir la intención de la cita** (sobre todo «probarlo» y «hacer una oferta») |
| Privacidad | Placa enmascarada («•••••9») | Solo el último dígito público | Ninguna |
| Vender | Comisión de 2,5 % (mínimo $700.000) solo si se vende; publicar gratis | Publicación pagada y paquetes | Decisión de negocio, no de código (ver 4) |
| Concesionarios | 1 % solo sobre ventas; carga por Drive, Excel, API o MCP | Importación de inventario, atajos de agencia premium | Ninguna técnica |
| Pago protegido | Custodia, verificación del nuevo dueño en RUNT y liberación con QR | Cobros con CyberSource y traspaso con notario aliado | Opcional a futuro: custodia del dinero hasta la inscripción |
| SEO | sitemap con lastmod y robots con Disallow /api/ | sitemap con lastmod, robots, páginas para buscadores por marca, modelo y provincia | Motoria está mejor |

## 3. Qué incorporar, por prioridad

### Lote 1: poco esfuerzo, sobre datos que ya existen (recomendado primero)

0. **«¿Qué carro me alcanza?» en /financiamiento.** Cuando no hay carro elegido:
   - **Con perfil financiero:** precio máximo = prima + `maxLoan` del mejor producto (ya lo devuelve la API de
     capacidad), con su cuota y plazo.
   - **Sin perfil:** la persona escribe la cuota mensual que puede pagar, la prima y el plazo, y se calcula con la
     tasa de referencia del comparador.
   - **Resultado:** «Le alcanza para carros de hasta ₡9 800 000» y una fila con los anuncios publicados en ese rango
     (los de mejor precio justo primero), cada uno con su cuota estimada, más un enlace «Ver todos» a /search con
     `maxPrice` ya puesto.
   - También en sentido contrario: en la búsqueda, un chip «Dentro de mi presupuesto» para quien ya hizo el cálculo.

1. **Anclas en la ficha.** Una barra de secciones (Precio y cuota · Verificación · Ficha técnica · Equipamiento ·
   Agendar · Similares) que se queda pegada al desplazarse. Solo frontend.
2. **Barra fija en escritorio** con precio, «cuota desde» y la acción principal (contactar o agendar). Hoy existe
   solo en móvil (`MobileListingActions`).
3. **«Al día / Por resolver antes de cerrar».** Agrupar `listingChecks` en esas dos columnas y sumar dos puntos que
   la API ya entrega: gravámenes o anotaciones (`transferBlocked`) y marchamo al día. Cada punto pendiente con su
   explicación en lenguaje llano.
4. **Aviso de antigüedad.** Si `registryCheckedAt` tiene más de 30 días: «Consultado el 12 de noviembre: puede haber
   cambiado. Motoria lo vuelve a consultar antes del traspaso.»
5. **Chips de historial en la tarjeta**: «Único dueño», «Sin gravámenes», «Marchamo al día». Usan datos de las
   facetas actuales; hay que agregarlos al resumen del anuncio (`ListingSummaryResponse`).

### Lote 2: esfuerzo medio, alto impacto

6. **Precio justo en la tarjeta** (decidido el 2026-12-28, en curso en `add-disponibilidad-publica-precio-tarjeta`).
   El precio de referencia y el veredicto ya salen en la ficha y en el panel de la búsqueda. Ahora el veredicto se
   guarda en el anuncio y se refresca con una tarea periódica, y la tarjeta muestra «Precio justo» o «Bajo el
   mercado». Un precio por encima del mercado no lleva chip.
7. **Fotos verificadas**: guardar en cada foto si salió de la captura guiada con el ángulo validado, y mostrarlo con
   un sello en la galería y un contador «8 de 12 fotos tomadas con captura guiada» en la tarjeta. Si no hay ninguna,
   botón «Pedir fotos del tablero con el kilometraje».
8. **Disponibilidad a la vista** (decidido el 2026-12-28, en curso en el mismo cambio). El bloque para agendar la
   visita se ve de una vez en la ficha, sin botón y también sin sesión. Ya trae elegido el punto seguro más cercano y
   sus horas libres, y la sesión se pide solo al confirmar.
   Más adelante se puede sumar la intención de la cita: conocerlo, probarlo, pedir cotización o hacer una oferta.

### Lote 3: opcional

9. Entrada en lenguaje natural en la portada («¿Qué carro busca?»), que lleve al asistente que ya existe.
10. Custodia del pago hasta que el comprador quede inscrito (requiere un aliado financiero y una revisión legal).

## 4. Para decidir (negocio, no código)

- **Comisión solo si se vende** (TRATTO cobra 2,5 % con mínimo, y 1 % a concesionarios) frente a la publicación
  pagada de Motoria. Reduce la fricción de publicar, pero cambia el ingreso y obliga a saber cuándo se vendió (Motoria
  ya lo registra con «¿Se vendió por Motoria?»).

## 5. Lo que TRATTO hace mal y Motoria debe evitar

- Fotos de referencia en los destacados de la portada: le restan confianza.
- Contradicciones de ubicación: «Medellín» en el encabezado y tarjetas de otras ciudades.
- Todo depende de WhatsApp o del chat, sin otra vía visible de contacto.
- No hay reseñas, volumen de ventas, teléfono ni dirección.
- Slugs duplicados (`-1`) y textos con errores («Mínimo 40 de 5 tomas»).
