# Tareas · add-sello-trust-verified

- [x] V72: columnas `seal_*` en `listing.listing`, CHECK de fechas, índice parcial de candidatos y tipo de aviso `TRUST_SEAL_EXPIRED`
- [x] Dominio: `TrustSealPolicy`, `TrustSealStamp`, `TrustSealEvidence`, `TrustSeal`, `TrustSealStatus`; evidencia en `Listing` y cálculo al leer
- [x] `SealFindingPolicy` y puerto `TrustSealEvidencePort` (inspection): IA, mecánica, críticos y observaciones
- [x] `TrustSealService` (registro + inspecciones detrás de un certificado vigente) y aviso único al vendedor
- [x] `TrustSealJob` cada hora; duraciones configurables (`motoria.trust-seal.*`)
- [x] API: `trustSeal` en resumen y detalle del anuncio, en la verificación pública del certificado; refresco en el backoffice
- [x] Portal: distintivo con tooltip en la tarjeta, panel con las tres revisiones en el detalle
- [x] Backoffice: estado en la bandeja de anuncios, panel y «Recalcular sello» en la revisión
- [x] i18n es/en, cobertura de enums y sincronía `TRUST_SEAL_STATUSES`
- [x] Pruebas: cada vencimiento, revisión faltante, alerta crítica, observación menor, aviso único (backend) y ayudas del portal (vitest)
- [ ] Renovación de la consulta registral cada 7 días (decisión del dueño sobre quién paga la consulta; ver design D7)
- [ ] Robo como alerta crítica cuando el registro lo exponga
