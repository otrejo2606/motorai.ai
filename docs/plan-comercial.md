# Plan comercial de Motoria (propuesta para decidir)

Estado: **borrador del 14 dic 2026**. Las cifras son una propuesta para que el dueño las ajuste; las del sistema se
cambian por configuración, sin tocar código. Montos en colones, **antes de IVA** salvo que se diga otra cosa.

Cubre las puertas pendientes `0.3` de `add-cobros-motoria` (montos) y la liquidación de aliados de `red-aliados`.

## 1. Regla de oro

Motoria no compra carros: gana por **servicios que verifican y cierran la venta**. Cada tarifa cubre su costo directo
(aliado, informe, IA, analista), la comisión de la pasarela (~3,5 %) y deja margen. Nada se presta antes de cobrarse
(ya está así en el sistema).

## 2. El traspaso: el notario NO nos paga comisión

El arancel de honorarios de abogacía y notariado (Decreto 41457-JP, con base en el artículo 166 del Código Notarial)
dice que los honorarios son del notario y que **no puede compartirlos con quien no sea notario**. Además el notario
debe cobrar según el arancel, sin negociarlo. Un esquema en que el notario le devuelve a Motoria un porcentaje de sus
honorarios expone al notario a sanción disciplinaria y a Motoria a perder la red de notarios.

Por eso, lo que ya dice el design (D2.3) es lo correcto:

| Concepto | Quién lo cobra | Cuánto | A quién va |
|---|---|---|---|
| Honorarios notariales | El notario, directo a las partes | Según el arancel | 100 % al notario |
| Impuesto de traspaso y timbres | Hacienda y Registro | Según la ley, sobre el mayor entre precio y valor fiscal | Al Estado (Motoria solo calcula y muestra) |
| **Tarifa de servicio de traspaso digital** | **Motoria** | **₡35 000** (₡39 550 con IVA) | Motoria |

Lo que la tarifa de Motoria paga: expediente digital, verificación de identidades y del vehículo, consulta registral,
agenda, seguimiento hasta la inscripción y soporte. Por defecto se divide en partes iguales entre comprador y vendedor
(configurable, ya existe "quién paga cada concepto").

Qué sí se le puede pedir al notario (**a validar con abogado** antes de firmar):

- Una **suscripción fija** por usar la plataforma (por ejemplo ₡25 000/mes), que **no dependa** del número de
  traspasos ni de sus honorarios. Si depende del volumen, se parece a compartir honorarios.
- Requisitos para estar en la red: firma digital, póliza vigente, tiempos de respuesta.

## 3. Lo que se cobra al cliente

| Servicio | Paga | Precio (sin IVA) | Con IVA | Costo directo | Margen por unidad |
|---|---|---|---|---|---|
| Publicación básica | — | Gratis | — | — | — |
| Anuncio destacado 7 días | Vendedor | ₡9 900 | ₡11 187 | Pasarela | ~₡9 200 (93 %) |
| Fotos profesionales en aliado | Vendedor | ₡12 000 | ₡13 560 | Aliado ₡7 000 | ₡4 525 (38 %) |
| Certificación remota (fotos del vendedor + IA + analista) | Vendedor | ₡25 000 | ₡28 250 | IA y analista ~₡2 500 | ₡21 511 (86 %) |
| Certificación en aliado (fotos + revisión mecánica + OBD + IA) | Vendedor | ₡45 000 | ₡50 850 | Aliado ₡24 000 + ₡2 500 | ₡16 720 (37 %) |
| Informe registral "que Motoria lo obtenga" | Vendedor | ₡6 991 | **₡7 900** | Informe ~₡4 000 + operador ~₡700 | ₡2 015 (29 %) |
| Traspaso digital | Comprador y vendedor | ₡35 000 | ₡39 550 | Operación ~₡4 000 | ₡29 616 (85 %) |
| Citas en punto seguro | — | Gratis | — | Aliado ₡2 500 por cita realizada | Se paga con el traspaso |

La certificación la paga **el vendedor**: es quien gana vendiendo más rápido y a mejor precio. El comprador recibe el
informe gratis; eso es lo que atrae compradores. (Puerta 0.8 abierta: devolverle al vendedor parte de la certificación
si vende por Motoria con traspaso digital, para empujar el cierre dentro de la plataforma.)

El informe registral se cobra **casi al costo**: el Registro lo vende por menos de ₡4 000 y el vendedor siempre puede
subir el suyo gratis. "Que Motoria lo obtenga" es solo comodidad (el operador lo compra, la IA lo lee y el analista lo
confirma); el negocio no está ahí sino en lo que destraba: certificación, confianza del comprador y traspaso.
Propuesta: **incluido sin cargo** en la certificación en aliado.

Los montos de certificación e informe están en el demo (`MOTORIA_INSPECTION_FEE_REMOTE=25000`,
`MOTORIA_INSPECTION_FEE_PARTNER=45000`, `MOTORIA_REGISTRY_REQUEST_FEE=7900`).

## 4. Lo que se le paga a los aliados (talleres y autolavados)

Pago **fijo por servicio realizado** (no porcentaje): el aliado sabe cuánto gana y Motoria protege su margen si
cambia el precio al público.

| Servicio del aliado | Tiempo aprox. | Pago al aliado (sin IVA) | Condición |
|---|---|---|---|
| Sesión de fotos guiada (14 tomas del protocolo) | 20 min | **₡7 000** | Fotos aceptadas por el control de calidad |
| Fotos + revisión mecánica con lista y lector OBD (certificación en aliado) | 60 min | **₡24 000** | Lista completa y fotos aceptadas |
| Punto seguro: recibir una cita comprador-vendedor | 30–60 min de espacio | **₡2 500** por cita realizada | Las dos partes marcaron llegada |
| Lavado antes de las fotos | — | Lo cobra el aliado directo al vendedor | Motoria no participa |

Calidad (ya medida por el sistema: fotos rechazadas, tiempos, reclamos):

- **Bono +10 %** en el periodo si el aliado tiene menos de 5 % de fotos rechazadas y ningún reclamo.
- **Descuento −20 %** del servicio si se repiten las fotos por culpa del aliado; con reincidencia, se suspenden las
  citas nuevas (ya está en la spec).

Liquidación **quincenal**: Motoria envía el estado de cuenta y el aliado emite su factura electrónica a Motoria. El
aliado gana además el tráfico: el vendedor y el comprador llegan a su local (lavado, repuestos, reparaciones de lo
que encontró la revisión).

## 5. Escenario de un mes (ejemplo: 1 500 anuncios nuevos)

Supuestos: 10 % destaca, 10 % pide fotos en aliado, 20 % certifica (60 % en aliado), 15 % pide el informe, 6 % cierra
con traspaso digital y 400 citas realizadas.

| Línea | Unidades | Ingreso | Pago a aliados | Otros costos directos* | Contribución |
|---|---|---|---|---|---|
| Anuncio destacado | 150 | ₡1 485 000 | — | ₡103 732 | ₡1 381 268 |
| Fotos en aliado | 150 | ₡1 800 000 | ₡1 050 000 | ₡71 190 | ₡678 810 |
| Certificación remota | 120 | ₡3 000 000 | — | ₡418 650 | ₡2 581 350 |
| Certificación en aliado | 180 | ₡8 100 000 | ₡4 320 000 | ₡770 355 | ₡3 009 645 |
| Informe registral | 225 | ₡1 572 975 | — | ₡1 119 600 | ₡453 375 |
| Traspaso digital | 90 | ₡3 150 000 | — | ₡484 582 | ₡2 665 418 |
| Citas en punto seguro | 400 | — | ₡1 000 000 | — | −₡1 000 000 |
| **Total** | | **₡19 107 975** | **₡6 370 000** | **₡2 968 109** | **₡9 769 866** |

\* Pasarela (3,5 % del cobro con IVA), IA, tiempo del analista, costo del informe.

La contribución (~₡9,8 M, ~USD 19 500 al mes) debe cubrir los costos fijos: equipo, nube, soporte y mercadeo.
Seguros (NEXUS Broker), crédito bancario y la API de datos para bancos y aseguradoras son ingresos adicionales que
dependen de convenios todavía sin cifras.

## 6. Decisiones que faltan

1. Aprobar o cambiar las tarifas de la sección 3 (puerta 0.3 de `add-cobros-motoria`).
2. Abogado: confirmar que la suscripción fija del notario no choca con el artículo 166 ni con los Lineamientos de la
   Dirección Nacional de Notariado; y la base legal de la tarifa de traspaso.
3. Confirmar el costo exacto del informe registral en rnpdigital.com (dato del dueño: menos de ₡4 000).
4. Contrato modelo con aliados: pago por servicio, bono y descuento, liquidación quincenal, factura electrónica.
5. Proveedor de pagos (puerta 0.2) y facturación electrónica de Hacienda (puerta 0.7), obligatoria antes de cobrar.
6. Política de reembolso (puerta 0.4) y si la certificación se devuelve en parte al vender por Motoria (puerta 0.8).

## Fuentes

- Arancel de honorarios por servicios profesionales de abogacía y notariado, Decreto 41457-JP:
  https://www.abogados.or.cr/normativaCAB/arancel2019.pdf y
  https://sinalevi.go.cr/ResultadosNormativa/Informacion?param1=88156&param2=145178&param3=1
- Comentario al artículo 167 del Código Notarial (Lineamientos, honorarios no negociables):
  https://vlex.co.cr/vid/comentario-articulo-167-codigo-1025830137
- Requisitos de traspaso del Registro Nacional (impuesto y timbres):
  https://www.rnpdigital.com/Requisitos%20para%20el%20Traspaso%20de%20Vehiculos%20Exonerados.pdf
- Design D2 de `openspec/changes/define-plataforma-motoria` (modelo de ingresos) y `add-cobros-motoria`.
