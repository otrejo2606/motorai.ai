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

## Impact

- Specs: capacidad nueva `sello-trust-verified`.
- Código: `listing` (dominio del sello, servicio, tarea, puerto `ListingTrustSealPort`), `inspection` (puerto `TrustSealEvidencePort`, `SealFindingPolicy`), `certification` (respuesta pública), `notification` (tipo `TRUST_SEAL_EXPIRED`), paquetes `api`, `ui`, `i18n` y ambos portales.
- Base de datos: **V72** (columnas `seal_*` en `listing.listing`, índice parcial de candidatos y tipo de aviso).
- Sin cambios de comportamiento para anuncios sin certificado: su sello queda `INCOMPLETE` y no se muestra.
