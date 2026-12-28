# Tareas · add-mi-garaje

- [x] V78: esquema `garage` (`car`, `report`, `reminder_consent`, `reminder`) con CHECK de placa, año, kilometraje y estado del seguro; tipo de aviso `GARAGE_REMINDER`
- [x] Dominio: `GarageCar`, `GaragePlate`, `GarageReport`, `ReminderConsent`, `GarageReminder`, `InsuranceStatus`
- [x] Puertos: `VerificationReportPort.listDeliveredByPlate`, `InspectionHistoryPort`, `WhatsAppNoticePort` (plantilla `INSURANCE_RENEWAL`), `InsuranceContactStatsPort`
- [x] Servicio: registrar, editar, quitar, seguro declarado, permiso, guardar verificación, quitar informe, borrar todo; vinculación automática de informes
- [x] Job diario idempotente con aviso en la bandeja y WhatsApp (solo registro con plantillas apagadas)
- [x] REST `/me/garage/**` y `/backoffice/garage/**` (BACKOFFICE, ADMIN)
- [x] Portal: `/mi-garaje` móvil primero, estado vacío, selectores del catálogo, acciones (corredora con origen `MI_GARAJE`, verificar, publicar), permiso y borrado; menú de cuenta, navegación principal y portada; «Guardar en Mi Garaje» en `/mis-verificaciones`; `?placa=` en `/verificar` y `/sell`
- [x] Backoffice: `/garage` con conteos, filtro, lista paginada y «Marcar verificada»
- [x] i18n es/en y sincronía de enums (`GARAGE_INSURANCE_STATUSES`, `GARAGE_REPORT_KINDS`, `NOTIFICATION_TYPES`)
- [x] Seed del demo: carro de comprador@motoria.demo con seguro a 25 días, permiso y aviso
- [x] Pruebas: dominio, servicio, aviso e idempotencia, backoffice, REST, adaptador de WhatsApp (backend); reglas puras, página y formulario (vitest); V78 y seed aplicados en PostgreSQL 16
- [ ] Aprobación de la plantilla `motoria_garaje_seguro` en Meta antes de encender `MOTORIA_WHATSAPP_NOTIFICATIONS_ENABLED`
- [ ] Revisión legal del texto del permiso de avisos (versión 2026-12)
- [ ] Que la corredora confirme el estado de cada solicitud y entregue el documento para verificar pólizas (convenio)
- [ ] Meses 4 a 12: comparaciones de la corredora, citas de mantenimiento, marchamo y revisión técnica, historial, valor y republicar
