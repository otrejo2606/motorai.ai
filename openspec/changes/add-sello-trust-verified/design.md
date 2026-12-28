# Design: sello Motoria Trust Verified

## D1. Alcance

El sello es una señal de lectura sobre datos que ya existen: la consulta registral del módulo `vehicle`, las inspecciones y alertas de `inspection` y el certificado que `certification` copia al anuncio. No crea revisiones nuevas ni cobra; quien quiera renovarlo usa los flujos existentes (consulta registral, certificación remota o con aliado).

## D2. Regla

| Revisión | Fuente | Vigencia por defecto |
|---|---|---|
| Consulta registral | `VehicleSnapshot.registryCheckedAt` con estado `REGISTRY_VERIFIED` | 7 días (`motoria.trust-seal.registry-validity`) |
| Inspección con IA | Última inspección `COMPLETED` con nivel certificado (ambas modalidades corren el análisis), solo si el anuncio tiene un certificado vigente | 30 días (`motoria.trust-seal.ai-validity`) |
| Revisión mecánica | Última inspección `PARTNER` `COMPLETED` con nivel ≥ `PARTNER_INSPECTED` | 30 días (`motoria.trust-seal.mechanical-validity`) |

`TrustSealPolicy.evaluate` devuelve, en este orden: `SUSPENDED` si hay alguna alerta crítica no levantada (D7; antes `BLOCKED`); `INCOMPLETE` si falta alguna revisión; `EXPIRED` si alguna venció; `ACTIVE` en otro caso. `validUntil` es el primer vencimiento mientras está activo. Las duraciones deben ser positivas (se valida al construirlas).

## D3. Evidencia guardada y cálculo al leer

El anuncio guarda `seal_registry_at/until`, `seal_ai_at/until`, `seal_mechanical_at/until`, `seal_critical`, `seal_observations` y `seal_evaluated_at` (V72). El mapper calcula el sello con `Instant.now()` en cada lectura, así que un sello vencido desaparece en el instante exacto aunque la tarea no haya corrido. La vigencia se fija al refrescar la evidencia: un cambio de configuración aplica en el siguiente refresco.

`TrustSealJob` (cada hora por defecto, `motoria.trust-seal.job.every`) recorre por id los anuncios publicados con certificado o con evidencia previa (índice parcial) y refresca uno por transacción. `seal_granted_until` recuerda si el sello estaba activo: cuando deja de estarlo, se avisa al vendedor (`TRUST_SEAL_EXPIRED`) una sola vez. El backoffice puede refrescar un anuncio al momento.

Se eligió evidencia en el anuncio y no una consulta entre módulos al leer porque la búsqueda pública arma cientos de resúmenes por página: el cálculo no debe salir del registro del anuncio.

## D4. Crítico y observación

`SealFindingPolicy` (inspection) clasifica las alertas y daños de las dos inspecciones consideradas: crítico si la alerta es `HIGH`, señal de fraude o bloqueante, o si el daño es `SEVERE`/`STRUCTURAL`; observación en otro caso. Las descartadas por el analista no cuentan. En el registro, `transferBlocked` produce códigos `REGISTRY_<tipo>` (prenda, embargo, anotación, colisión). El robo no se reporta hoy en los datos del registro (Credid): queda pendiente cuando el proveedor lo exponga.

Códigos: `REGISTRY_*`, `ALERT_<AlertCode>`, `DAMAGE_<DamageSeverity>`; el portal los traduce con las etiquetas existentes.

## D5. Exposición

- `ListingSummaryResponse.trustSeal` y `ListingResponse.trustSeal`: estado, vencimiento, las tres revisiones (fecha, vencimiento, vigente) y observaciones. `criticalReasons` solo para el dueño y el backoffice (null para el público); el público ve el estado `SUSPENDED` con los motivos en lenguaje claro, sin los códigos (D7).
- `CertificationVerificationResponse.trustSeal`: estado y vencimientos, sin datos personales.
- Portal: distintivo con la paleta de marca (relleno lima `#C6F632`, texto petróleo `#132C38`, borde jade `#007F75`), `title` y `aria-label` con el vencimiento; el portal vuelve a comparar la fecha para páginas abiertas mucho tiempo.

## D6. Seguridad y datos

Sin datos personales nuevos. El refresco del backoffice requiere `BACKOFFICE` o `ADMIN`. Las alertas críticas de la inspección no se publican (A01, minimización Ley 8968).

## D7. Suspensión del sello (2026-12-21)

Plan maestro, sección 3: «Ante VIN inconsistente, riesgo mecánico crítico o impedimento registral, suspender el sello y derivar a revisión profesional. Ante un daño nuevo, suspender y actualizar.»

**Estado.** `SUSPENDED` reemplaza a `BLOCKED` y es distinto de `EXPIRED` (vencido) y de `INCOMPLETE` (no obtenido). Tiene prioridad sobre ambos.

**Motivos** (`TrustSealSuspensionReason`), derivados de cada código crítico de la evidencia:

| Motivo | Códigos | Fuente |
|---|---|---|
| `VIN_MISMATCH` | `ALERT_VIN_MISMATCH` (inspección: el VIN leído no es el del Registro), `LISTING_VIN_MISMATCH` (foto del VIN del anuncio contra el Registro, `PhotoAnomaly.VIN_MISMATCH`) | última inspección de cada modalidad; fotos del anuncio |
| `MECHANICAL_RISK` | `MECHANICAL_<código>`: alerta o daño crítico de la última inspección en taller y `MECHANICAL_CHECKLIST_<ítem>` cuando falla un punto de la lista que limita el nivel (`FailEffect.CAP_LEVEL`: frenos, dirección...) | taller |
| `REGISTRY_IMPEDIMENT` | `REGISTRY_<tipo>` (prenda, embargo, anotación, colisión) y `REGISTRY_OWNER_MISMATCH` (quien vende no es el titular) | Registro vía proveedor |
| `NEW_DAMAGE` | `NEW_DAMAGE_<PANEL>.<TIPO>`: daño que la última inspección de una modalidad reporta y la anterior de la misma modalidad no; `NEW_DAMAGE_REPORTED`: daño reportado por el backoffice, pendiente hasta que se decida una inspección posterior al reporte | inspecciones; backoffice |
| `CRITICAL_ALERT` | cualquier otro crítico de la última inspección remota (fraude, daño severo o estructural) | IA |

A diferencia de la evidencia de fechas (que exige certificado vigente), los motivos se leen de la **última inspección completada de cada modalidad, cualquiera sea su nivel**: una inspección con VIN distinto nunca se certifica, pero debe suspender el sello. Solo la última de cada modalidad cuenta: una revisión nueva reemplaza a la anterior. Los daños se comparan solo dentro de la misma modalidad (IA contra IA, taller contra taller) para que la primera revisión en taller no se lea como «daño nuevo» frente a la remota.

**Persistencia** (V80). Al refrescar, `Listing.applyTrustSeal` abre la suspensión (guarda `seal_suspended_at` y los motivos) si hay críticos abiertos, la conserva con su fecha original mientras sigan, y la cierra cuando ya no hay ninguno. Abrirla devuelve `true` una sola vez: se registra en bitácora y se avisa al vendedor (`TRUST_SEAL_EXPIRED` con título «Sello … suspendido» y los motivos en lenguaje claro).

**Derivación.** No existe una cola genérica de tareas en el backoffice, así que la cola de revisión profesional es la vista **«Sellos suspendidos»** (`/trust-seals`, `GET /backoffice/listings/trust-seals/suspended`, la más antigua primero), que además aparece en el inicio del backoffice entre las bandejas pendientes.

**Reactivación.** Vuelve sola cuando una revisión limpia el motivo: una consulta registral sin gravamen, una inspección nueva sin el riesgo, el analista que descarta la alerta, o una inspección posterior al reporte de daño. El backoffice también puede levantarla con una **nota obligatoria** (`POST …/trust-seal/lift`): los códigos de ese momento pasan a `seal_waived`, dejan de suspender y se muestran como observaciones; si un código levantado desaparece de la evidencia, deja de estar levantado (si vuelve, suspende otra vez). Un código crítico nuevo suspende de nuevo. El backoffice reporta un daño con `POST …/trust-seal/damage-report` (nota obligatoria). Se guardan autor y fecha de ambas acciones.

**Lo que no suspende.** Un rayón u otra observación documentada (`DAMAGE_MINOR`, `DAMAGE_MODERATE`, alertas `LOW`/`MEDIUM`) no quita el sello: se muestra en ámbar junto a él.

**Exposición.** El público ve el estado, los motivos (sin códigos) y la fecha de inicio; el vendedor y el backoffice ven además los códigos y lo que hizo el backoffice. El texto del sello aclara que describe la evidencia a una fecha y no garantiza el estado futuro ni la ausencia de accidentes.

## D8. Módulos con fecha, fuente y color con significado

Plan maestro, sección 9: «En la ficha final, agregar fecha y fuente por módulo, distinguir observaciones en ámbar y reservar el verde para revisiones completas. Acompañar cada color con texto.»

`packages/api/src/reviewModules.ts` arma los módulos (Registro, Carrocería con IA, Inspección mecánica; `notary` queda en el modelo para el cierre notarial cuando haya datos de un traspaso en la vista) y `ReviewModules` (`packages/ui`) los dibuja:

| Tono | Color | Texto |
|---|---|---|
| `complete` | verde jade | «Revisión completa, sin observaciones» |
| `observation` | ámbar | «Con observaciones» (p. ej. «Puerta delantera derecha: Rayón · Leve · detectado por IA · revisado el … · Ver foto») |
| `critical` | rojo | «Alerta crítica» |
| `pending` | gris | «Pendiente» y por qué (sin evidencia, vencida, no incluida en el nivel, sin datos del Registro) |

Cada módulo dice la fecha (y vigencia), la fuente (IA, persona del equipo Motoria, taller aliado con su nombre, Registro Nacional vía proveedor, notaría) y, en cada hallazgo, quién lo vio (detectado por IA / confirmado por una persona / reportado por el taller). Lleva icono y texto además del color.

- **Ficha del anuncio**: fechas y vigencias del sello; los daños con foto salen del informe de la inspección certificada (público mientras el certificado está vigente). Los motivos de suspensión pintan de rojo el módulo al que pertenecen.
- **Informe de inspección** (`/inspections/:id/report`): contraste de VIN y placa con el Registro, daños por panel con foto y lista de chequeo del taller.
- **Informe compartible** (`/informe/:token`): Registro con los datos del proveedor; carrocería y mecánica con el informe de la inspección si se puede leer y, si no, con el resumen de la persona que revisó, con el tono del veredicto.

**Tokens** (`packages/ui/src/styles.css`): `--m-color-amber` `#b86e00` (borde, 3,7:1 sobre su fondo), `--m-color-amber-text` `#7a4a00` (6,9:1 sobre `--m-color-amber-soft` `#fff4e0`, 7,5:1 sobre blanco), `--m-color-amber-fill` `#f5b83d` con `--m-color-amber-on-fill` `#3a2a08` (7,8:1); en oscuro `#ffd27a` sobre `#33290f` (10,1:1). Tokens `--m-review-*` para verde, rojo y gris con contraste AA (≥ 5,7:1).

## D9. Portada

Plan maestro, sección 9: «Conocé el carro antes de comprarlo.» En el portal se escribe en «usted»: **«Conozca el carro antes de comprarlo.»** La portada da el mismo acceso, con el mismo tamaño, a «Ver carros» (busco opciones) y «Verificar otro carro» (ya encontré uno); Mi Garaje es el tercer punto de entrada (¿ya tiene carro?). El bloque de Mi Garaje de más abajo se mantiene (explica el producto) y no se agrega otro. La línea secundaria menciona «verificado, y con seguro y garantía con aliados» y, mientras `partnersLive` sea falso, «con aliados en negociación», como la sección de respaldo. Título y descripción de la portada (`seo.homeTitle`, `seo.homeDescription`) y `og:title`/`og:description` de `index.html` usan el nuevo mensaje. Revisado en 390 px y 1366 px contra el build de Vite, sin desbordes.

## D10. Pendiente

Renovar la consulta registral cada 7 días cuesta una consulta pagada por anuncio; la reutilización actual de datos del registro (`agreement-max-age`, 90 días) no fuerza una consulta nueva. Falta decidir (dueño) si la renovación la paga el vendedor o se automatiza para anuncios con sello.
