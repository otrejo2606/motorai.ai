# Sello «Motoria Trust Verified»

Parte de la rama `feat/catalogo-vehiculos`. Convierte en regla del sistema el sello que el portal ya promete en «Verificar un carro» («aparece solo cuando las tres revisiones están completas y vigentes y no hay alertas críticas abiertas»).

## Why

Hoy un anuncio muestra por separado la titularidad verificada (F1) y el nivel de certificación (F2), cada uno con su propia vigencia. El comprador no tiene una señal única que diga «este carro tiene las tres revisiones al día y nada grave». Además, un nivel de certificación puede seguir visible aunque la consulta registral tenga meses, y un gravamen nuevo no se refleja junto al certificado.

## What Changes

- **Regla del sello**: se otorga solo si las tres revisiones están completas y vigentes y no hay alertas críticas:
  - consulta registral (Registro Nacional / Credid) vigente **7 días**;
  - inspección con IA vigente **30 días**, siempre detrás de un certificado vigente;
  - revisión mecánica de un taller aliado (inspección `PARTNER` con nivel `PARTNER_INSPECTED` o más) vigente **30 días**.
- **Alertas críticas** (con las enumeraciones existentes): impedimentos registrales que bloquean el traspaso (`TransferBlockPolicy`: prenda, embargo, anotación, colisión), alertas de inspección `HIGH`, de fraude o bloqueantes (`AlertCode`), y daños `SEVERE` o `STRUCTURAL`. Lo demás que cuenta (alertas `LOW`/`MEDIUM`, daños `MINOR`/`MODERATE`) son **observaciones menores**, siempre visibles junto al sello.
- **Vencimiento automático**: el anuncio guarda la evidencia (fecha y vencimiento de cada revisión, alertas, observaciones) y el sello se **calcula al leer**; una tarea programada refresca la evidencia y avisa al vendedor una sola vez cuando el sello deja de estar activo.
- **Duraciones configurables** (`motoria.trust-seal.*`, por defecto 7/30/30 días).
- **API**: bloque `trustSeal` en el resumen y el detalle del anuncio y en la verificación pública del certificado; `POST /backoffice/listings/{id}/trust-seal/refresh`.
- **Portal**: distintivo (lima como relleno, texto petróleo, borde jade) con tooltip del vencimiento en la tarjeta; el detalle muestra las tres revisiones con sus fechas y las observaciones. **Backoffice**: estado del sello en la bandeja y en la revisión del anuncio, con «Recalcular sello».

### Ampliación 2026-12-21 (Plan maestro, secciones 3, 4 y 9)

- **Suspensión del sello** (design D7): estado `SUSPENDED`, distinto de vencido (`EXPIRED`) y de no obtenido (`INCOMPLETE`), con motivo: VIN que no coincide entre Registro, anuncio e inspección; riesgo mecánico crítico marcado por el taller; impedimento registral (gravamen, embargo, anotación, colisión, titularidad que no coincide); daño nuevo después de la última revisión (reportado por el backoffice o hallado por una inspección nueva); u otra alerta crítica. Reemplaza a `BLOCKED`. Mientras está suspendido no se muestra el sello y el caso entra a la cola **«Sellos suspendidos»** del backoffice. Vuelve solo cuando una revisión limpia el motivo o cuando el backoffice levanta la suspensión con una nota; lo levantado queda visible como observación.
- Un rayón u observación documentada **no** quita el sello: sigue visible como observación (ámbar).
- El texto del sello dice que **describe la evidencia a una fecha** y no garantiza el estado futuro ni la ausencia de accidentes.
- **Informe y ficha con colores con significado** (design D8): cada módulo (Registro, Carrocería con IA, Inspección mecánica y, cuando aplique, Cierre notarial) muestra fecha y fuente (IA, persona, taller, Registro vía proveedor). Verde solo para revisión completa sin observaciones, ámbar para observaciones, rojo para alertas críticas y gris para pendiente, siempre con texto. Tokens ámbar con contraste AA en `packages/ui`.
- **Portada** (design D9): titular «Conozca el carro antes de comprarlo.» (en «usted»), mismo acceso para «Ver carros» y «Verificar otro carro», y Mi Garaje como tercer punto de entrada. Metadatos SEO/OG de la portada al día.

## Impact

- Specs: capacidad nueva `sello-trust-verified`.
- Código: `listing` (dominio del sello, servicio, tarea, puerto `ListingTrustSealPort`), `inspection` (puerto `TrustSealEvidencePort`, `SealFindingPolicy`), `certification` (respuesta pública), `notification` (tipo `TRUST_SEAL_EXPIRED`), paquetes `api`, `ui`, `i18n` y ambos portales.
- Base de datos: **V72** (columnas `seal_*` en `listing.listing`, índice parcial de candidatos y tipo de aviso) y **V80** (suspensión: `seal_suspended_at`, `seal_suspension_reasons`, `seal_waived`, nota y autor de la reactivación y del reporte de daño; índice parcial de la cola).
- API nueva: `GET /backoffice/listings/trust-seals/suspended`, `POST /backoffice/listings/{id}/trust-seal/damage-report`, `POST /backoffice/listings/{id}/trust-seal/lift`. Portal backoffice: `/trust-seals`.
- Sin cambios de comportamiento para anuncios sin certificado: su sello queda `INCOMPLETE` y no se muestra.
