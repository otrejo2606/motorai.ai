# Tareas

## 1. Historia
- [x] 1.1 Migración `V120__bluebook.sql` (instantáneas, corridas, trayectoria de precio por anuncio)
- [x] 1.2 Puertos `ListingBluebookPort`, `ReferencePricePort`, `BluebookSeoPort` y sus adaptadores
- [x] 1.3 Trabajo diario idempotente con recuperación (zona `America/Costa_Rica`)

## 2. API
- [x] 2.1 `GET /bluebook`, `/bluebook/years`, `/bluebook/models` (público, cuota diaria, sin datos identificables)
- [x] 2.2 Mínimo de muestra configurable y estados OK / REFERENCE_ONLY / INSUFFICIENT_DATA
- [x] 2.3 Tendencia a 30 y 90 días desde las instantáneas
- [x] 2.4 Backoffice: `GET /backoffice/bluebook/coverage` y `POST /backoffice/bluebook/snapshots` (ADMIN, auditado)

## 3. Portal
- [x] 3.1 Página `/guia-de-precios` con selectores, cifras, barra de rango, dispersión, tendencia y kilometraje
- [x] 3.2 Páginas por modelo y por año con metadatos, migas, sitemap y HTML para robots
- [x] 3.3 Enlaces en el menú, el pie y la ficha del anuncio
- [x] 3.4 Textos ES («usted») y EN en archivos de locale propios

## 4. Backoffice
- [x] 4.1 Vista de cobertura y botón «Tomar la instantánea de hoy» (ADMIN)

## 5. Datos y pruebas
- [x] 5.1 Semilla demo ficticia `deploy/demo/seed/bluebook.sql`
- [x] 5.2 Pruebas de agregación, normalización de moneda, mínimos, anonimato, idempotencia y tendencia
- [x] 5.3 Pruebas de la página del portal

## Pendiente (fuera de este cambio)
- [ ] Precio de cierre real desde venta asistida y notaría
- [ ] Segmentar por versión, transmisión o combustible cuando la muestra lo permita
- [ ] Convenios o licencias con fuentes externas (entrarían por la importación de precios de referencia)
- [ ] Prueba de la página de cobertura del backoffice
