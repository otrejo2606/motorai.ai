# Diseño

## Datos
- `bluebook.market_snapshot`: una fila por país, día, marca, modelo, año y categoría (única). `model_year = 0` es el
  resumen de todos los años del modelo. Guarda conteos, mediana, promedio, p10, p90 (colones), kilometraje mediano,
  cuántos precios venían en dólares y con qué tipo de cambio, y las cifras de vendidos del periodo. `demo` marca las
  filas de la semilla.
- `bluebook.snapshot_run`: una fila por país y día; es lo que hace idempotente al trabajo.
- `listing.listing_price_history`: una fila por anuncio y día cuando cambian precio, moneda o estado. Interna.
- Claves de marca y modelo: el código de catálogo o, si el anuncio no lo tiene, el slug del texto (las mismas
  expresiones de la búsqueda, `ListingSearchSql.MAKE_KEY/MODEL_KEY`).

## Trabajo diario
- `BluebookSnapshotJob`: cron `motoria.bluebook.job.cron` (06:40, zona `America/Costa_Rica`, después de la carga del
  tipo de cambio del BCCR) y una recuperación periódica que toma la de hoy si falta (arranques tardíos).
- Idempotente: bloqueo consultivo de Postgres por país y fila en `snapshot_run`; si el día ya está, no hace nada. La
  ejecución manual (ADMIN) borra y vuelve a escribir las filas del día.
- Un día perdido no se reconstruye: no hay forma honesta de saber qué estaba publicado. La tendencia tolera huecos de
  hasta 10 días al buscar el punto de hace 30 o 90 días.

## Cálculo
- Población: anuncios publicados, usados, con precio (> 0, no «precio a convenir»). Dólares a colones con el tipo de
  cambio de referencia vigente (`CurrencyConversionPort`).
- Atípicos: con muestra suficiente se descartan los precios fuera de [mediana ÷ factor, mediana × factor] (factor 4) y
  se informa cuántos.
- Cifras públicas **en vivo** sobre los anuncios publicados; tendencia y vendidos, de las instantáneas.
- Redondeo público: precios a ₡1 000 y kilometraje a 1 000 km.
- Estados: `OK`, `REFERENCE_ONLY` (sin muestra pero con precios de referencia vigentes; al público va un solo
  agregado «Precio de referencia Motoria» con su fecha y la nota de método, sin el nombre de la fuente, que solo
  se ve en el backoffice) e
  `INSUFFICIENT_DATA`. Nivel de muestra LOW/MEDIUM/HIGH según umbrales configurables.
- Vendidos: solo si hay al menos `min-sold-sample`. «Precio de cierre» es el último precio publicado al marcarse
  vendido; el precio real de la compraventa (venta asistida, notaría) queda para una fase posterior.

## Privacidad
La respuesta pública no lleva ids, placas, vendedores, ubicaciones ni valor fiscal. Los puntos de la dispersión van
redondeados y sin identificador. La cuota diaria existente (`@DailyQuota("bluebook")`) limita el raspado.

## SEO
`/seo/guia-de-precios[/{marca}/{modelo}[/{año}]]` da HTML a los robots (nginx), y el sitemap incluye solo los grupos
con muestra suficiente. En la SPA, las páginas sin cifra llevan `noindex`.

## Configuración
| Propiedad | Variable | Por defecto |
|---|---|---|
| `motoria.bluebook.jobs.enabled` | `MOTORIA_BLUEBOOK_JOBS_ENABLED` | `true` |
| `motoria.bluebook.job.cron` | `MOTORIA_BLUEBOOK_JOB_CRON` | 06:40 diario |
| `motoria.bluebook.min-sample` | `MOTORIA_BLUEBOOK_MIN_SAMPLE` | 5 |
| `motoria.bluebook.sample.medium` / `sample.high` | `MOTORIA_BLUEBOOK_SAMPLE_MEDIUM` / `MOTORIA_BLUEBOOK_SAMPLE_HIGH` | 15 / 40 |
| `motoria.bluebook.sold-period-days` | `MOTORIA_BLUEBOOK_SOLD_PERIOD_DAYS` | 90 |
| `motoria.bluebook.min-sold-sample` | `MOTORIA_BLUEBOOK_MIN_SOLD_SAMPLE` | 3 |
| `motoria.bluebook.outlier-factor` | `MOTORIA_BLUEBOOK_OUTLIER_FACTOR` | 4 |
| `motoria.rate-limit.daily.bluebook` | `MOTORIA_QUOTA_BLUEBOOK` | 600 |

## Alternativas descartadas
- **Recopilar anuncios históricos de otros portales**: sin permiso no; con convenio o licencia entrarían por la
  importación de precios de referencia, con fuente y fecha.
- **Servir las cifras desde la instantánea**: quedarían hasta un día atrás y no coincidirían con «Ver anuncios».
- **Librería de gráficas**: la tendencia es un SVG propio y la dispersión reutiliza la del Informe Motoria.
