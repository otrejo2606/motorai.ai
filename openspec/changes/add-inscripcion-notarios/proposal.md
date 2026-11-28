# Inscripción de notarios aliados

## Why

El traspaso notarial de `define-plataforma-motoria` (capacidad `traspaso-notarial`, módulo `notary`, fase F5 de su design) exige asignar cada expediente a un **notario aliado habilitado y al día ante la Dirección Nacional de Notariado** (requirement «Notario aliado con fe pública»). Hoy Motoria no tiene cómo saber quién es notario ni si sigue habilitado: no hay registro de notarios, de su carné del Colegio de Abogados y Abogadas de Costa Rica, de su habilitación de la DNN, de su firma digital ni de su póliza. El dueño pidió que las notarías que quieran trabajar con Motoria se inscriban con esos datos y que un administrador los verifique antes de recibir citas.

Este cambio construye la inscripción y la verificación. No asigna expedientes todavía: deja la regla `isAssignable(fecha)` y el puerto `NotaryAssignmentPort` para el cambio de citas y compraventa.

## What Changes

- **Autoinscripción en el portal** («Trabaje con Motoria como notario», ruta `/notary`): cualquier usuario autenticado llena un asistente de 7 pasos (datos personales, Colegio, DNN y firma digital, notaría, póliza, documentos, revisión y envío), guarda borradores (`DRAFT`) y envía la solicitud (`PENDING`) cuando está completa.
- **Datos que se declaran**:
  - persona: nombre, tipo y número de identificación (cédula o DIMEX), correo y teléfono profesionales;
  - abogado: carné del Colegio, fecha de incorporación, declaración de estar al día, fecha y vigencia de la constancia;
  - notario: código de inscripción ante la DNN, fecha de habilitación, vencimiento de la constancia, declaración de no tener suspensión;
  - firma digital certificada (BCCR): sí o no y vencimiento del certificado;
  - notaría: nombre comercial, provincia, cantón, distrito, dirección, teléfono, horario, modalidad (oficina, domicilio, punto seguro de Motoria), escritura digital por la Ventanilla Digital y provincias que atiende;
  - **póliza de responsabilidad civil**: aseguradora (con sugerencias abiertas de aseguradoras de la SUGESE), número, monto y moneda (CRC o USD) y vigencia;
  - consentimientos: tratamiento de datos (Ley 8968) y términos para notarios aliados, con fecha y versión del texto.
- **Documentos obligatorios** (módulo `media`, clase nueva `NOTARY_DOCUMENT`, PDF, JPG o PNG): constancia de la DNN, certificación del Colegio, carné (frente), documento de identidad y **copia de la póliza o certificado de cobertura**. Cada uno con su revisión (pendiente, aceptado o rechazado con motivo) y carga con barra de progreso.
- **Revisión en el backoffice** (cola «Notarios», solo `ADMIN`): filtros por estado y por alerta de vencimiento; detalle con verificación manual por certificación (Colegio, DNN, firma digital, póliza: quién y cuándo), revisión por documento, enlaces a las consultas públicas y decisiones: aprobar (`ACTIVE`), pedir correcciones (`CHANGES_REQUESTED`), rechazar (`REJECTED`, motivo obligatorio), suspender (`SUSPENDED`, motivo) y reactivar.
- **Vigencias**: si vence la habilitación de la DNN, la constancia del Colegio, el certificado de firma digital o la póliza, el notario deja de ser asignable y el backoffice lo muestra en alerta; alerta previa cuando falten 30 días o menos (configurable). Un job diario marca los vencidos y publica `notary.credentials.lapsed`.
- **Nada se verifica automáticamente**: todo es «declarado por el notario, verificado por Motoria».
- **Eventos** por el outbox: `notary.application.submitted`, `notary.approved`, `notary.rejected`, `notary.changes.requested`, `notary.suspended`, `notary.reinstated` y `notary.credentials.lapsed`.
- **Revocación de consentimientos** (coherente con «Consentimientos granulares» de `identidad-cumplimiento`): el notario puede retirar en cualquier estado el consentimiento de la Ley 8968 o los términos, con advertencia previa. La revocación queda registrada con fecha, versión y usuario, y sin consentimientos el notario no es asignable ni aprobable y aparece en alerta en el backoffice. Se gestionan en la página del notario, no en `/consents`.
- **Firma digital** sin documento adjunto: el administrador la verifica en la consulta pública de certificados del BCCR (enlace configurable).
- **Migración V12** (rango de F1, esquema propio `notary`).

## Impact

- Specs: delta de `traspaso-notarial` (detalla el requirement «Notario aliado con fe pública»).
- Backend: módulo nuevo `notary` (dominio, repositorio, servicio, DTO, mapper, REST, eventos, excepciones), `common/security/PersonalDataCipher`, `common/port/NotaryAssignmentPort`, `common/event/EventType` (eventos `notary.*`), `media` (clase `NOTARY_DOCUMENT` y páginas de PDF para el analista), `db/migration/V12__notary.sql`, `application.properties` (`motoria.notary.*`, `motoria.media.max-size.notary-document`), pruebas.
- Frontend: `@motoria/api` (`notary.ts`, `NOTARY_DOCUMENT`), portal (`pages/notary/*`, ruta y menú), backoffice (`NotariesPage`, `NotaryDetailPage`, ruta y menú de ADMIN, URLs de las consultas públicas), `@motoria/i18n` (bloque `notary`, es y en).
- Sin variables de entorno nuevas en el backend: la cédula se cifra con la llave existente `MOTORIA_USER_CRYPTO_KEY` y se compara con `MOTORIA_IDENTITY_HASH_KEY`. En el backoffice, opcionales `VITE_DNN_LOOKUP_URL`, `VITE_BAR_LOOKUP_URL` y `VITE_SIGNATURE_LOOKUP_URL`.
- Por verificar con documento (puertas del dueño en tasks): requisitos de la DNN y del Colegio, formato del código de la DNN, si se exige a los notarios garantía de fidelidad o fondo de garantía notarial aparte de la póliza, textos legales de consentimiento y términos, lista de aseguradoras de la SUGESE y asignación del rol `NOTARY` en Keycloak.
