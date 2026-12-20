# Design: sello Motoria Trust Verified

## D1. Alcance

El sello es una señal de lectura sobre datos que ya existen: la consulta registral del módulo `vehicle`, las inspecciones y alertas de `inspection` y el certificado que `certification` copia al anuncio. No crea revisiones nuevas ni cobra; quien quiera renovarlo usa los flujos existentes (consulta registral, certificación remota o con aliado).

## D2. Regla

| Revisión | Fuente | Vigencia por defecto |
|---|---|---|
| Consulta registral | `VehicleSnapshot.registryCheckedAt` con estado `REGISTRY_VERIFIED` | 7 días (`motoria.trust-seal.registry-validity`) |
| Inspección con IA | Última inspección `COMPLETED` con nivel certificado (ambas modalidades corren el análisis), solo si el anuncio tiene un certificado vigente | 30 días (`motoria.trust-seal.ai-validity`) |
| Revisión mecánica | Última inspección `PARTNER` `COMPLETED` con nivel ≥ `PARTNER_INSPECTED` | 30 días (`motoria.trust-seal.mechanical-validity`) |

`TrustSealPolicy.evaluate` devuelve, en este orden: `BLOCKED` si hay alguna alerta crítica; `INCOMPLETE` si falta alguna revisión; `EXPIRED` si alguna venció; `ACTIVE` en otro caso. `validUntil` es el primer vencimiento mientras está activo. Las duraciones deben ser positivas (se valida al construirlas).

## D3. Evidencia guardada y cálculo al leer

El anuncio guarda `seal_registry_at/until`, `seal_ai_at/until`, `seal_mechanical_at/until`, `seal_critical`, `seal_observations` y `seal_evaluated_at` (V72). El mapper calcula el sello con `Instant.now()` en cada lectura, así que un sello vencido desaparece en el instante exacto aunque la tarea no haya corrido. La vigencia se fija al refrescar la evidencia: un cambio de configuración aplica en el siguiente refresco.

`TrustSealJob` (cada hora por defecto, `motoria.trust-seal.job.every`) recorre por id los anuncios publicados con certificado o con evidencia previa (índice parcial) y refresca uno por transacción. `seal_granted_until` recuerda si el sello estaba activo: cuando deja de estarlo, se avisa al vendedor (`TRUST_SEAL_EXPIRED`) una sola vez. El backoffice puede refrescar un anuncio al momento.

Se eligió evidencia en el anuncio y no una consulta entre módulos al leer porque la búsqueda pública arma cientos de resúmenes por página: el cálculo no debe salir del registro del anuncio.

## D4. Crítico y observación

`SealFindingPolicy` (inspection) clasifica las alertas y daños de las dos inspecciones consideradas: crítico si la alerta es `HIGH`, señal de fraude o bloqueante, o si el daño es `SEVERE`/`STRUCTURAL`; observación en otro caso. Las descartadas por el analista no cuentan. En el registro, `transferBlocked` produce códigos `REGISTRY_<tipo>` (prenda, embargo, anotación, colisión). El robo no se reporta hoy en los datos del registro (Credid): queda pendiente cuando el proveedor lo exponga.

Códigos: `REGISTRY_*`, `ALERT_<AlertCode>`, `DAMAGE_<DamageSeverity>`; el portal los traduce con las etiquetas existentes.

## D5. Exposición

- `ListingSummaryResponse.trustSeal` y `ListingResponse.trustSeal`: estado, vencimiento, las tres revisiones (fecha, vencimiento, vigente) y observaciones. `criticalReasons` solo para el dueño y el backoffice (null para el público); el público ve el estado `BLOCKED` sin detalles.
- `CertificationVerificationResponse.trustSeal`: estado y vencimientos, sin datos personales.
- Portal: distintivo con la paleta de marca (relleno lima `#C6F632`, texto petróleo `#132C38`, borde jade `#007F75`), `title` y `aria-label` con el vencimiento; el portal vuelve a comparar la fecha para páginas abiertas mucho tiempo.

## D6. Seguridad y datos

Sin datos personales nuevos. El refresco del backoffice requiere `BACKOFFICE` o `ADMIN`. Las alertas críticas de la inspección no se publican (A01, minimización Ley 8968).

## D7. Pendiente

Renovar la consulta registral cada 7 días cuesta una consulta pagada por anuncio; la reutilización actual de datos del registro (`agreement-max-age`, 90 días) no fuerza una consulta nueva. Falta decidir (dueño) si la renovación la paga el vendedor o se automatiza para anuncios con sello.
