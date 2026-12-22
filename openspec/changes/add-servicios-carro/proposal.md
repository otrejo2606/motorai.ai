# Propuesta · add-servicios-carro

## Por qué
Quien compra, tiene o vende un carro en Motoria necesita servicios alrededor de él: detailing antes de las fotos,
latonería y pintura de un golpe, wrap, polarizado y PPF para el carro nuevo, la instalación de lo que compró en
Accesorios y repuestos. Hoy los busca fuera, sin precio claro para el tamaño de su carro y sin poder comparar. Motoria
ya tiene aliados verificados con agenda, pagos en línea, Mi Garaje y el informe de inspección IA: con eso puede ofrecer
servicios con precio por tamaño, reserva y pago en línea, y cotizaciones con fotos.

## Qué cambia
- **Aliados nuevos** (`PartnerKind`): `DETAILING`, `BODY_PAINT`, `WRAP`, `TINT_PPF`. Se registran y el backoffice los
  aprueba como a los demás; no necesitan ofrecer inspecciones.
- **Módulo `carservice`** (esquema `servicios`, V112): servicios con precio por tamaño del vehículo, duración, qué
  incluye, garantía y recargo opcional a domicilio; los de wrap con colores (hex y nombre) y acabados.
- **Precio por tamaño** derivado del tipo de carrocería (mapeo documentado en design.md D2), con el carro de Mi Garaje,
  el de un anuncio o el tamaño elegido a mano.
- **Reservas** en la agenda existente del aliado (misma capacidad que las inspecciones), pagadas en línea con el flujo
  de cobros (`ChargePurpose.CAR_SERVICE`). Comisión de Motoria configurable por categoría.
- **Wrap**: se pide cotización con color y acabado; nota de que el aliado indica si debe actualizarse el dato ante el
  Registro, sin asesoría legal.
- **Latonería y pintura**: el cliente sube de 3 a 6 fotos (o trae el daño y sus fotos desde su informe de inspección IA)
  y una descripción; la solicitud va a los talleres aliados cercanos a su cantón, que responden precio, plazo y
  garantía en un plazo configurable (24 h). El cliente compara y agenda con uno, pagando en línea.
- **Polarizado y PPF**: servicios normales por tamaño. Motoria NO afirma límites legales del polarizado: un texto
  informativo opcional con su fuente, vacío por defecto, lo carga el ADMIN.
- **Packs mixtos**: un kit de Accesorios (`parts.kit`) con servicios. Lo arma el ADMIN; el descuento (máx. 25 %) lo
  absorbe Motoria de su comisión y solo vale comprando el pack completo. Productos y servicios en un solo cobro, con
  la cita de cada servicio en el mismo paso; sin hora libre no se cobra. Demo: «Pack Carro Nuevo», «Pack Listo para
  Vender», «Pack 4x4 Instalado».
- **Instalación opcional** en productos instalables: «+ Instalación en <Taller> ₡X» compra el producto con la cita en
  un taller aliado.
- **Venta cruzada**: «Póngale su toque» en la ficha del anuncio, Mi Garaje (servicios del carro, recordatorio del
  cerámico, cotizar los daños del informe), «Detailing antes de las fotos» con descuento configurable para quien
  tiene un anuncio publicado.
- **Portal**: pestaña «Servicios» junto a «Accesorios y repuestos»; `/servicios` con pestañas por categoría, detalle,
  cotización con fotos, comparación, pack, «Mis servicios» y el panel del aliado (`/partner/servicios`).
- **Backoffice** «Servicios»: reservas, cotizaciones, servicios publicados (pausar/activar), parámetros (ADMIN); los
  packs mixtos en Accesorios › Kits.

## Fuera de alcance
- Liquidación y pago a los aliados de servicios (se registra comisión y monto al aliado por reserva; la liquidación
  periódica queda pendiente).
- Límites legales del polarizado: no se afirman; solo el texto opcional con fuente que cargue el ADMIN.
- Asesoría legal sobre el cambio de color ante el Registro.
