# Tareas · add-tipo-cambio-bccr

- [x] V109: `fx.daily_rate` (fecha única, compra, venta, fuente, nota, `loaded_at`) y `fx.load_run`
- [x] Puerto `ExchangeRateSource` y `BccrIndicatorsClient` (URL configurable, XML seguro, timeouts, reintentos, sin
      registrar el token)
- [x] `LoadPlan` (huecos en una consulta por rango), `RateHistory` (vigente, variaciones, serie), `ExchangeRateLoader`
      y `ExchangeRateJob` (cron en hora de Costa Rica, relleno al arrancar, sin credenciales solo log)
- [x] `ExchangeRatePort` en financiamiento, venta asistida, gama alta y simulador de seguros, con respaldo configurado
- [x] REST: `GET /exchange-rates/current` (cacheable), `/backoffice/exchange-rates` (estado, `POST /load`,
      `POST /manual`, auditados)
- [x] Portal: equivalente y fluctuación a 30 días en la ficha del anuncio; texto de ejemplo para la fuente DEMO
- [x] Backoffice: página «Tipo de cambio»
- [x] i18n es/en (usted) y código `FX_RATE_INVALID`
- [x] Demo: `seed/tipo-cambio.sql` (90 días, fuente DEMO) en el servicio seed
- [x] Producción: `MOTORIA_BCCR_*` en `.env.example`, `docker-compose.yml` y `check-env.sh`; README de producción
- [x] Pruebas: parser (XXE, vacía, error), cliente contra servidor HTTP falso, plan de cargas, historial, cargador
      (sin credenciales, huecos, fallas), servicio (respaldo, caché, manual), recursos (401/403), vitest
- [ ] Usuario: registrarse en el BCCR y poner `MOTORIA_BCCR_EMAIL` / `MOTORIA_BCCR_TOKEN`
- [ ] Usuario: verificar con la documentación oficial del BCCR la URL y el formato del servicio (sitio renovado en
      noviembre de 2025)
- [ ] Opcional: mini gráfico de 30 días en la ficha (la serie ya viene en el endpoint)
