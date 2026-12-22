# Semillas locales (no versionadas)

Todo archivo `*.sql` que se coloque en esta carpeta se carga solo al levantar la demo, después de las semillas
ficticias (servicio `seed-local` de `docker-compose.yml`). Los `.sql` de esta carpeta están en `.gitignore`.

Uso previsto: datos reales o de terceros que no deben entrar al repositorio, por ejemplo
`precios-referencia-mercado.sql` (precios de referencia de mercado para la guía de precios y el precio justo).

- Los archivos deben ser idempotentes (`ON CONFLICT DO NOTHING`), porque se ejecutan en cada arranque.
- En producción el mismo archivo se carga una vez con `psql -v ON_ERROR_STOP=1 -f archivo.sql` contra la base,
  o por «Precios de referencia → Importar» del backoffice con el CSV equivalente.
