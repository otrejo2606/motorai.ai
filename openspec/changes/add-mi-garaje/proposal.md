# «Mi Garaje» básico

Parte de la rama `feat/catalogo-vehiculos`. Plan maestro (Ramón, diciembre de 2026), «Mi Garaje durante el primer año», primeros 90 días: «Permitir que alguien registre su carro sin publicarlo. Guardar el informe y el vencimiento del seguro. Probar un aviso voluntario 30 días antes de renovar y medir cuántos usuarios piden hablar con GSI». La decisión pendiente para Mar propone lanzar con «Verificar otro carro» y «Mi Garaje» como puntos de entrada.

## Why

Hoy una persona solo vuelve a Motoria para comprar o vender. Ana (la compradora del Plan maestro) revisa un carro, lo compra y no tiene dónde guardar el informe ni quién le recuerde la renovación del seguro. Mi Garaje es la razón para volver durante los años que tenga el carro y el canal para medir cuántos propietarios piden asesoría a la corredora (GSI) para renovar. «Qué mostraría Mi Garaje»: en el piloto bastan el vehículo, el informe fechado, el vencimiento del seguro y el permiso para recibir recordatorios. Solo se muestra una póliza como vigente después de verificar las fechas y el documento emitido.

## What Changes

- **Módulo nuevo `garage`** (esquema `garage`): el propietario con sesión registra gratis su carro sin publicarlo (placa normalizada con la misma regla de la orden de verificación, marca y modelo del catálogo o escritos si no están en la lista, año, apodo y kilometraje opcionales). Varios carros por persona (máximo configurable, 10). Editar y quitar.
- **Informes fechados**: se vinculan solos los que ya existen para esa placa y esa persona: órdenes `VER-XXXXX` entregadas que pidió y las inspecciones completadas (con su nivel de certificación) de los anuncios que publicó con esa placa. Fecha, tipo y enlace al informe (que conserva las reglas de acceso de su módulo). Desde `/mis-verificaciones`, «Guardar en Mi Garaje» con un clic (si no hay carro con esa placa, se registra con lo que dice el registro).
- **Seguro**: el propietario registra la fecha de vencimiento de su póliza y la aseguradora (texto libre, opcional). Se muestra «declarado por usted», nunca «vigente». Estado `DECLARED` / `VERIFIED`: solo el backoffice marca `VERIFIED` con número de póliza, fechas y la revisión del documento emitido; cualquier cambio del propietario vuelve a `DECLARED`.
- **Permiso para recordatorios** (Ley 8968): casilla explícita, con la versión del texto y la fecha de aceptación; se puede retirar.
- **Job diario**: 30 días antes del vencimiento (configurable) crea el aviso `GARAGE_REMINDER` en la bandeja de notificaciones y, si la persona autorizó avisos por WhatsApp, deja la plantilla `INSURANCE_RENEWAL` en `messaging` (puerto nuevo `WhatsAppNoticePort`); con las plantillas proactivas apagadas solo se registra. Idempotente: un aviso por carro y fecha de vencimiento.
- **Acciones por carro**: «Solicitar contacto de {corredora}» (componente `InsuranceContactButton` con origen `MI_GARAJE`, de add-respaldo-aliados), «Verificar este carro» (`/verificar?placa=`) y «Publicarlo» (`/sell?placa=`); ambos flujos aceptan ahora la placa prellenada.
- **Portal**: `/mi-garaje` (móvil primero, estado vacío con «Registrar mi carro»), enlace en el menú de cuenta y en la navegación principal, y una entrada destacada en la portada junto a «Verificar otro carro».
- **Backoffice**: `/garage`, de solo lectura, con conteos (carros, propietarios, con vencimiento, con permiso de avisos, avisos enviados y por WhatsApp, contactos con la corredora desde el garaje, pólizas verificadas) y lista paginada; acción «Marcar verificada» (BACKOFFICE o ADMIN).
- **Datos personales**: datos mínimos, finalidad explicada en la página, borrar un carro borra su historial y «Borrar todo mi garaje» borra también el permiso.

## Impact

- Specs: capacidad nueva `mi-garaje`.
- Código: módulo `garage`; puertos nuevos `InspectionHistoryPort` (inspection), `WhatsAppNoticePort` (messaging), `InsuranceContactStatsPort` (coverage) y `VerificationReportPort.listDeliveredByPlate` (verification); tipo de aviso `GARAGE_REMINDER`; plantilla `INSURANCE_RENEWAL`; paquetes `api` e `i18n` y ambos portales.
- Base de datos: **V78** (esquema `garage` y tipo de aviso).
- API nueva: `GET|DELETE /me/garage`, `POST /me/garage/cars`, `PUT|DELETE /me/garage/cars/{id}`, `PUT|DELETE /me/garage/cars/{id}/insurance`, `DELETE /me/garage/cars/{id}/reports/{reportId}`, `POST /me/garage/verifications/{orderId}`, `PUT /me/garage/reminder-consent`, `GET /backoffice/garage/summary`, `GET /backoffice/garage/cars`, `POST /backoffice/garage/cars/{id}/insurance/verify`.
- Configuración nueva: `motoria.garage.*` (`MOTORIA_GARAGE_MAX_CARS`, `MOTORIA_GARAGE_REMINDER_DAYS`, `MOTORIA_GARAGE_REMINDER_CRON`, `MOTORIA_GARAGE_JOBS_ENABLED`) y `MOTORIA_WHATSAPP_TEMPLATE_INSURANCE_RENEWAL`.
- Demo: un carro en el garaje de `comprador@motoria.demo` con el seguro venciendo en 25 días, permiso aceptado y el aviso ya en su bandeja.
