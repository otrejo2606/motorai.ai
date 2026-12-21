# Design: Mi Garaje básico

## D1. Alcance (primeros 90 días)

Solo lo del Plan maestro para el piloto: vehículo, informe fechado, vencimiento del seguro, permiso para recordatorios y aviso 30 días antes. Quedan para después (meses 4 a 12): comparaciones preparadas por la corredora, citas de mantenimiento, alertas de marchamo y revisión técnica con fechas validadas, historial de servicio, valor estimado, crédito y republicar desde el garaje. Mi Garaje no publica nada ni crea vehículos en el módulo `vehicle`: guarda su propia ficha mínima.

## D2. Datos mínimos y placa

`garage.car`: dueño, país, placa, `plate_key`, códigos y nombres de marca y modelo, año, apodo y kilometraje opcionales, y el seguro declarado. La placa sigue la regla de la orden de verificación (`normalizePlate` del portal: mayúsculas, letras, números y guiones, 3 a 12, al menos un número). `plate_key` quita los guiones: es la clave para encontrar la misma placa en las órdenes de verificación (que guardan guiones) y en las inspecciones (el módulo `vehicle` guarda solo letras y números). Una placa por persona (`UNIQUE (owner_id, plate_key)`). Máximo `motoria.garage.max-cars` (10) carros por persona.

Marca y modelo: los selectores del catálogo como en «Vender mi carro» (`useCatalogMakes`/`useCatalogModels`, opción «No está en la lista»). El backend valida los códigos con `CatalogPort.checkSelection` y guarda el nombre del catálogo; el texto escrito se guarda tal cual (no crea pendientes del catálogo: no es un anuncio). Marca, modelo y año son obligatorios al registrar; al guardar desde una verificación se toman del registro si existen.

## D3. Informes fechados

`garage.report` guarda solo la referencia: tipo (`VERIFICATION` o `INSPECTION`), id de origen, código `VER-XXXXX` o nivel de certificación, fecha y quién lo agregó (`AUTO` o `USER`). El informe sigue en su módulo con sus reglas de acceso: el enlace es `/mis-verificaciones/{id}/informe` o `/inspections/{id}/report`.

Vinculación automática (al registrar el carro, al cambiar la placa y cada vez que la persona abre su garaje), solo con datos de esa persona:

- `VerificationReportPort.listDeliveredByPlate(persona, clave)`: órdenes entregadas que ella pidió.
- `InspectionHistoryPort.completedOfSeller(persona, clave)`: inspecciones `COMPLETED` de anuncios que ella publicó con esa placa (el vendedor es el dueño del anuncio); el nivel final dice si hubo certificación.

Si la persona quita un informe, la fila queda marcada (`removed_at`) para no volver a vincularlo; «Guardar en Mi Garaje» lo restaura. Cambiar la placa borra los informes del carro y vincula los de la placa nueva.

## D4. Seguro: declarado o verificado

| Estado | Quién | Qué se muestra |
|---|---|---|
| sin fecha | — | «Aún no ha registrado el vencimiento» |
| `DECLARED` | El propietario escribe la fecha (y la aseguradora opcional) | «Vence el … · declarado por usted» y la aclaración de que Motoria no la verificó |
| `VERIFIED` | Backoffice: número de póliza, inicio y fin de vigencia, documento revisado | «Vigente hasta el … · póliza verificada» solo mientras no venza |

CHECK en V78: `DECLARED` sin número ni fecha de verificación; `VERIFIED` con número, inicio anterior al fin, fecha y autor de la verificación. Cualquier cambio del propietario vuelve a `DECLARED` y borra lo verificado. La fecha declarada debe estar entre un año atrás y tres años adelante (`GARAGE_INSURANCE_DATE`).

## D5. Permiso para recordatorios

`garage.reminder_consent`, una fila por persona: `granted`, versión del texto aceptado (`motoria.garage.reminders.consent-version`), fecha de aceptación y de retiro. Aceptar exige la versión vigente del texto (`GARAGE_CONSENT_VERSION` si cambió). Retirar no borra la fila (evidencia), pero «Borrar todo mi garaje» sí la borra. El permiso de WhatsApp es otro: lo da la persona por número en el canal de WhatsApp (add-whatsapp-asistente D8, se retira con BAJA).

## D6. Aviso diario e idempotencia

`GarageJobs` corre una vez al día (`motoria.garage.reminders.cron`, 08:30 de Costa Rica). Busca carros con vencimiento entre hoy y hoy + `days-before` (30), dueño con permiso y sin aviso para esa fecha; cada carro va en su propia transacción (`REQUIRES_NEW`) y vuelve a comprobar todo. Por carro:

1. `garage.reminder` (`UNIQUE (car_id, kind, due_on)`): un aviso por carro y fecha de vencimiento. Si la persona cambia la fecha, la nueva fecha tiene su propio aviso.
2. Aviso `GARAGE_REMINDER` en la bandeja (`NotificationPort`, con correo si la persona lo tiene activo), enlace `/mi-garaje`.
3. `WhatsAppNoticePort.send(persona, INSURANCE_RENEWAL, «el seguro de … vence el …»)`: el adaptador de `messaging` reutiliza el envío proactivo de D8 (solo conversaciones de la persona con consentimiento). Con `motoria.whatsapp.notifications.enabled=false` no sale nada y el resultado queda `DISABLED`. Resultados: `SENT`, `DISABLED`, `NO_CONSENT`, `FAILED` (el aviso de la bandeja se mantiene).

El aviso de la bandeja no se mapea en `ProactiveNotifier.templateFor`, para que WhatsApp no se envíe dos veces.

## D7. Corredora de seguros desde el garaje

Cada carro muestra «Solicitar contacto de {corredora}» con `InsuranceContactButton` (origen `MI_GARAJE`, vehículo escrito a mano: placa, marca, modelo y año). El consentimiento, el teléfono y el registro de la solicitud son los de add-respaldo-aliados (D13); el garaje no guarda nada de esa solicitud. El backoffice cuenta estas solicitudes con `InsuranceContactStatsPort.countInsuranceContacts("MI_GARAJE")`.

## D8. Puntos de entrada

Navegación principal: «Comprar», «Verificar», «Mi Garaje»…; menú de cuenta (grupo «Compras»); portada: bloque «Mi Garaje» después de la banda de «Verificar otro carro». `/verificar?placa=` y `/sell?placa=` prellenan la placa (antes no aceptaban prellenado).

## D9. Backoffice

`/backoffice/garage/summary` y `/backoffice/garage/cars?filter=ALL|WITH_INSURANCE|DECLARED|VERIFIED` (roles `BACKOFFICE`, `ADMIN`), de solo lectura, con el nombre del propietario (para ubicar la póliza) y sin teléfono ni correo. Única escritura: `POST /backoffice/garage/cars/{id}/insurance/verify` con `documentReviewed=true` obligatorio (`GARAGE_INSURANCE_DOCUMENT_REQUIRED`).

## D10. Datos personales (Ley 8968)

Datos mínimos y finalidad explicada en la página («Para qué usamos estos datos»). Borrar un carro borra sus informes guardados y avisos (FK `ON DELETE CASCADE` y borrado explícito); «Borrar todo mi garaje» borra además el permiso. Los informes siguen en sus módulos. Los registros (`Log`) no llevan placas, nombres ni teléfonos.
