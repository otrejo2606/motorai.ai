# Diseño · add-tipo-cambio-bccr

## D1. Proveedor detrás de un puerto
`ExchangeRateSource` (`name`, `configured`, `fetch(from, to)`) aísla al BCCR. La implementación actual,
`BccrIndicatorsClient`, llama dos veces (indicadores 317 y 318) a
`{motoria.fx.bccr.url}/ObtenerIndicadoresEconomicosXML?Indicador=&FechaInicio=dd/MM/yyyy&FechaFinal=dd/MM/yyyy&Nombre=&SubNiveles=N&CorreoElectronico=&Token=`
y une por fecha (un día con solo una de las dos tasas espera a la siguiente carga).

**Verificar antes de producción**: el BCCR renovó su sitio en noviembre de 2025; la URL y el formato se confirman con
la documentación oficial. La respuesta esperada es un `<string>` cuyo texto es otro XML escapado
(`Datos_de_INGC011_CAT_INDICADORECONOMIC` con filas `INGC011_CAT_INDICADORECONOMIC`: `COD_INDICADORINTERNO`,
`DES_FECHA`, `NUM_VALOR`); también se acepta el documento sin envoltorio. Un texto plano dentro de `<string>` es un
error del servicio (token inválido). Si el BCCR publica otra API, se agrega otra implementación del puerto.

Seguridad: DOCTYPE prohibido en el documento externo y en el interno (XXE y expansión de entidades), sin redirecciones,
timeouts de 5 s (conexión) y 10 s (respuesta), hasta 3 intentos solo con errores de red, 5xx o 429. La URL lleva el
token: nunca se registra ni entra en un mensaje de error (solo el nombre de la clase de la excepción).

## D2. Tasa de referencia: la venta
Para convertir precios se usa el tipo de cambio de referencia de **venta** (318): es el que paga quien compra dólares
para un carro con precio en dólares, el que publican los bancos para el público y el que la prensa reporta como «el
tipo de cambio». Configurable con `motoria.fx.reference-side=SELL|BUY`.

## D3. Tasa vigente, huecos y variaciones
La tasa vigente en una fecha es la de esa fecha o, si falta (fin de semana, feriado, BCCR caído), la última anterior.
Las variaciones a 1, 7 y 30 días comparan la vigente hoy con la vigente N días antes; la serie de 30 días lleva un punto
por día (hacia adelante en los huecos). Una tasa vigente con más de 4 días se marca `stale`.

## D4. Cargas
- Ventana: los últimos 90 días hasta hoy (`motoria.fx.backfill-days`).
- `SCHEDULE` (cron `0 20 6,18 * * ?`, America/Costa_Rica): desde el primer día que falte hasta mañana (el BCCR
  publica la tasa del día siguiente por la tarde).
- `CATCH_UP` (30 s después de arrancar y cada 6 h): solo si falta algún día hasta hoy; así un reinicio antes de la
  publicación de mañana no llama.
- `MANUAL` («Cargar ahora»): siempre, al menos hoy y mañana.
- Upsert por fecha con `ON CONFLICT DO UPDATE ... WHERE` algo cambió: idempotente entre corridas e instancias. La
  llamada al BCCR va fuera de la transacción. Cada intento con llamada queda en `fx.load_run` (sin credenciales).
- Sin correo o token el job no llama y lo registra en el log; no falla el arranque. «Cargar ahora» deja un intento
  `SKIPPED` para que el backoffice vea por qué no pasó nada.

## D5. Fuentes
`BCCR` reemplaza `MANUAL` y `DEMO` de la misma fecha (el dato oficial manda). `MANUAL` lo registra el backoffice si el
BCCR falla (rango plausible ₡100–₡2000, compra ≤ venta, fecha entre hace un año y mañana). `DEMO` solo lo carga la
semilla del demo, con `ON CONFLICT DO NOTHING`, y el portal lo presenta como «Tipo de cambio de ejemplo (demo)».

## D6. Consumidores y respaldo
`ExchangeRatePort.colonesPerDollarOr(respaldo)`: financiamiento (`ExchangeRate`), venta asistida
(`AssistedSaleSettings`), gama alta (`SegmentService`) y simulador de seguros (`CoverageSettings`) usan la tasa diaria
y su valor configurado solo si no hay ninguna tasa (o si la base no responde: la vista queda vacía 60 s). La vista se
guarda 5 minutos en memoria. `motoria.fx.daily-rate.enabled=false` vuelve a los valores configurados.
Lo ya guardado no cambia: `AssistedSale.exchangeRate`, `CreditCommission.exchangeRate` y las líneas de liquidación
conservan la tasa del momento.

## D7. Fluctuación en la ficha
Precio en dólares: `≈ ₡(precio × tasa de hoy) hoy · ₡X menos/más que hace 30 días por el tipo de cambio`, con
X = precio × (tasa de hoy − tasa de hace 30 días): mismo precio, otra tasa, así que no se mezcla con «Bajó de precio».
Precio en colones: `≈ $ hoy` sin frase de fluctuación (el precio no cambió; decir que «en dólares» cambió confunde).
Siempre la fecha y la fuente: «Tipo de cambio de referencia del BCCR del …, venta», «… (registrado por Motoria)» o
«Tipo de cambio de ejemplo (demo)…», y que el monto es aproximado.
