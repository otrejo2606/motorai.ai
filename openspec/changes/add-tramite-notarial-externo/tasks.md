# Tareas

## 1. Backend
- [x] 1.1 Migración V124: `origin` con CHECK de coherencia, columnas del vehículo declarado, partes anulables con CHECK de partes vinculadas, índice único de expediente externo abierto por notario y placa, tabla `notary.transfer_party_invite`.
- [x] 1.2 Dominio: `TransferRequest.external`, `linkParty`, `partiesLinked`; `TransferPartyInvite` (enviar, reenviar con límite, vincular una vez, vencer).
- [x] 1.3 `ExternalCaseService`: abrir, reenviar, cancelar, vista previa y aceptación con consentimiento; token con hash; número de identificación protegido.
- [x] 1.4 REST: `POST /notary/cases/external`, `/notary/cases/{id}/invites/{party}/resend`, `/notary/cases/{id}/cancel`, `POST /transfer-invites/preview|accept`; filtro `origin` en `/backoffice/transfers`.
- [x] 1.5 Vistas, verificaciones, borrador, avisos y retención toleran el expediente externo y la parte sin cuenta.
- [x] 1.6 Correo de invitación por `ExternalInvitationPort` (después de confirmar la transacción; sin dirección ni enlace en logs).
- [x] 1.7 Propiedades `motoria.notary.external.enabled|invite-ttl|invite-max-sends|max-open-per-notary`.

## 2. Frontend
- [x] 2.1 `@motoria/api`: tipos y llamadas (origen, invitaciones, abrir, reenviar, cancelar, vista previa y aceptar).
- [x] 2.2 Portal del notario: botón «Nuevo trámite externo», formulario con autocompletar del catálogo y validación visible, enlaces mostrados una vez, origen en la bandeja, estado de invitaciones, enlace nuevo y cancelación en el expediente.
- [x] 2.3 Portal de la parte: `/transfers/invite` (token del fragmento, iniciar sesión o crear cuenta, consentimiento, aceptar); aviso de trámite externo en «Mis traspasos» y en la revisión.
- [x] 2.4 Backoffice: origen y filtro en la bandeja, sin reasignación para externos; aviso e invitaciones en el detalle.
- [x] 2.5 i18n es (trato de usted) y en, con las mismas claves; mensajes de los códigos de error nuevos.

## 3. Aislamiento y pruebas
- [x] 3.1 Notario A contra expediente de notario B en todas las operaciones de `/notary/cases` y `/notary/transfers`, para expedientes `LISTING` y `EXTERNAL` (`NotaryIsolationTest`): 404 idéntico al de un expediente inexistente, sin tocar colaboradores.
- [x] 3.2 Corregido: la bandeja del notario exige inscripción vigente.
- [x] 3.3 Servicio y recursos: creación, invitación, vinculación, token vencido, reutilizado por otra cuenta, cuenta del notario, misma cuenta en ambas partes, identidad que no coincide, límite de reenvíos, notario ajeno, parte ajena, roles y validación.
- [x] 3.4 Componentes: formulario, bandeja, expediente externo, invitación, bandeja del backoffice.
- [ ] 3.5 Prueba PostgreSQL (`postgres/NotaryPostgresTest`, perfil `-Pit-postgres`): **escrita y compilada, no ejecutada** (requiere Docker; correr `backend/scripts/it-postgres.sh`). Cubre también la tarea 3.7 de `add-inscripcion-notarios`.

## 4. Demo
- [x] 4.1 Expediente externo TR-2026-0143 (Toyota Corolla 2018, placa DEMO471): vendedor vinculado, comprador con invitación pendiente. Datos ficticios; el número cifrado del seed es un marcador (se muestra enmascarado).

## 5. Pendientes
- [ ] 5.1 (dueño / legal) Validar el texto de la declaración del notario, el del correo de invitación y el del aviso «sin sello»: por confirmar.
- [ ] 5.2 (dueño) Decidir si el trámite externo paga una tarifa de plataforma; si sí, propiedad de configuración con monto aprobado (design D8).
- [ ] 5.3 (código) Partes que son personas jurídicas (cédula jurídica, personería, apoderado) y más de un vendedor o comprador.
- [ ] 5.4 (código) Avisar al notario si la placa declarada tiene un anuncio activo en Motoria (hoy no se cruza).
- [ ] 5.5 (código) Purga periódica de invitaciones vencidas y nunca vinculadas de expedientes abiertos.
- [ ] 5.6 (código) Rol `NOTARY` automático: requiere un cliente de administración de Keycloak que el proyecto no tiene (`add-inscripcion-notarios` 0.5).
- [ ] 5.7 (operación) Probar la entrega real del correo de invitación con el proveedor de correo de producción.
