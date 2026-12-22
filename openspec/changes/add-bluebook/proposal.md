# add-bluebook: guía de precios de vehículos usados («¿Cuánto vale su carro?»)

## Por qué
Quien vende o compra un carro usado en Costa Rica no tiene una referencia de precio abierta y explicada. Motoria ya
calcula un precio justo por anuncio y ya guarda precios de referencia con su fuente; falta una guía pública por marca,
modelo y año, y falta acumular historia: hoy el sistema solo conoce el mercado «de este momento».

## Qué cambia
- **Historia propia desde hoy.** Una instantánea diaria del mercado por marca + modelo + año (+ categoría): anuncios
  activos, precio mediano, promedio, p10 y p90 en colones, kilometraje mediano, vendidos en el periodo, último precio
  publicado mediano de los vendidos y días publicados. Además, la trayectoria de precio de cada anuncio (interna).
- **API pública agregada** `GET /bluebook?make=&model=&year=` (más `/bluebook/years` y `/bluebook/models`): promedio,
  mediana, rango p10–p90, kilometraje típico, anuncios usados, tendencia a 30 y 90 días, origen del dato y nivel de
  muestra. Por debajo del mínimo configurable no hay cifra («datos insuficientes» con lo que sí se sabe).
- **Portal**: `/guia-de-precios` con selectores marca → modelo → año, y páginas indexables por modelo y por año con
  metadatos, migas y entrada en el sitemap solo si hay muestra suficiente. Enlaces desde el menú, el pie y la ficha.
- **Backoffice**: vista de cobertura (qué modelos y años alcanzan la muestra) y, para ADMIN, volver a tomar la
  instantánea de hoy.
- **Semilla demo** ficticia (`deploy/demo/seed/bluebook.sql`), marcada `demo`.

## Estrategia de datos
1. **Se acumula desde hoy** con los anuncios publicados y vendidos en Motoria. No se reconstruye historia anterior.
2. **Fuentes externas solo por convenio o licencia**, o por la importación de precios de referencia del backoffice,
   que exige fuente y fecha y se muestra aparte de las cifras de anuncios. El nombre de la fuente queda en el
   backoffice: al público se le muestra como «Precio de referencia Motoria», con la nota de método (anuncios
   publicados en Motoria y referencias de mercado de anuncios públicos de terceros), sin contarlas como anuncios
   de Motoria.
3. **No se extraen datos de otros portales sin permiso** (ni scraping ni copias manuales): es un riesgo legal y de
   calidad, y la guía dice de dónde sale cada cifra.
4. La guía es **una referencia, no un avalúo**; el valor fiscal es interno y no interviene ni se muestra.

## Impacto
- Backend: módulo nuevo `ai.motoria.bluebook`, puertos en `common.port`, migración `V120__bluebook.sql`, páginas SEO.
- Frontend: página nueva del portal, hooks en `@motoria/api`, textos en `bluebook.es.ts`/`bluebook.en.ts`, página de
  cobertura en el backoffice, regla de nginx para robots.
- Configuración nueva: `motoria.bluebook.*` y `motoria.rate-limit.daily.bluebook` (ver design.md).
