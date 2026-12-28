# Trámite notarial externo: traspaso de un vehículo que no se vendió en Motoria

## Por qué
El dueño preguntó: «¿Puede un notario llevar el proceso de otro vehículo en Motoria?». Hasta hoy no: un expediente (`notary.transfer_request`) solo nacía de un anuncio de Motoria con una cita cumplida, y lo asignaba el backoffice. Un notario aliado no podía usar el módulo para un traspaso que le llegó por fuera, aunque el flujo (documentos, borrador, aceptación con código, gastos, firma y Registro) es el mismo.

## Qué cambia
- **Trámite externo.** Un notario aliado **aprobado y vigente** abre un expediente sin anuncio: placa, marca, modelo y año (con el autocompletar del catálogo), precio declarado y moneda, quién paga los gastos y las dos partes (nombre, tipo y número de identificación, correo y teléfono). El expediente queda asignado al notario que lo abrió.
- **Invitación de las partes.** Cada parte recibe un correo de Motoria con un enlace personal y el notario recibe los enlaces **una sola vez** para compartirlos por su propio medio. La parte entra con su cuenta de Motoria (o la crea), ve quién la invita y a qué, **autoriza compartir sus datos con esa notaría** (el consentimiento de traspasos que ya existe, con su versión) y queda vinculada como vendedor o comprador. Desde ahí sigue el flujo existente, sin duplicarlo.
- **Seguridad del enlace.** Token aleatorio de 256 bits, guardado solo como SHA-256, con vencimiento y de un solo uso; viaja en el fragmento de la dirección y en el cuerpo de la petición, nunca en la ruta. Reenvíos limitados; un enlace nuevo invalida el anterior.
- **Autorización.** El expediente externo solo lo ven su notario, las partes vinculadas y el backoffice. Para cualquier otro, 404. Se revisó y se probó el aislamiento entre notarios en **todas** las operaciones de `/notary/cases` y `/notary/transfers`, también para los expedientes existentes.
- **Datos personales (Ley 8968).** El número de identificación declarado se guarda cifrado, con huella con clave y últimos 4 dígitos (igual que `ProtectedIdNumber`). El notario declara que las partes lo autorizaron; cada parte consiente por su cuenta al vincularse y puede revocar. Al cancelar, los datos de quien nunca entró se eliminan.
- **Sin sello de Motoria.** Motoria no verificó nada de un vehículo externo: las verificaciones automáticas no corren, quedan pendientes para la notaría, y todas las pantallas dicen «Vehículo sin sello ni certificación de Motoria».
- **Gastos.** No existe hoy una comisión de plataforma por expediente: el externo paga los mismos gastos, con la misma fórmula y el mismo cobro. No se agrega ninguna tarifa nueva (ver design D8).
- **Backoffice.** La bandeja de traspasos muestra el origen y filtra por él; un externo se puede cancelar pero no reasignar.
- **Demo.** Expediente externo TR-2026-0143 (Toyota Corolla 2018, placa DEMO471) con una parte vinculada y otra pendiente; personas y placa ficticias.

## Qué no cambia / no incluye
- El rol `NOTARY` de Keycloak sigue asignándose a mano: el proyecto **no tiene** cliente de administración de Keycloak y no se inventó una integración con credenciales (queda en `add-inscripcion-notarios` 0.5).
- Partes que son personas jurídicas, más de un vendedor o comprador, y apoderados: fuera de alcance.
- Ninguna consulta nueva a terceros (Registro Nacional, Hacienda, DNN, BCCR).

## Impacto
- Backend: `notary` (dominio, servicios, REST), `common/port` (`ExternalInvitationPort`), `notification` (`InvitationMailer`); migración **V124**; propiedades `motoria.notary.external.*`.
- Frontend: `@motoria/api` (`notaryCase.ts`, `appointments.ts`), portal (`/notary/cases/new`, `/transfers/invite`, bandeja y expediente del notario, «Mis traspasos», revisión de la parte), backoffice (bandeja de traspasos y detalle del expediente), i18n es/en.
- Pruebas: dominio, servicio, recursos, vistas, aislamiento entre notarios, componentes; prueba PostgreSQL del módulo escrita (no ejecutada: requiere Docker).
