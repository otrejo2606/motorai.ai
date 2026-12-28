# Tasks · add-captacion-mercado

Migración **V62**. Base: `feat/catalogo-vehiculos`.

## 0. Puertas del dueño
- [ ] 0.1 (B) Servidor SMTP y remitente (`MOTORIA_MAIL_*`); secreto `MOTORIA_LISTING_AVAILABILITY_SECRET`.
- [ ] 0.2 (B) Fin de la campaña de bienvenida (`MOTORIA_PROMOTION_WELCOME_UNTIL`) y máximo de referidos por mes.
- [ ] 0.3 (B) WhatsApp Business API para recordatorios por WhatsApp (fuera de este cambio).
- [ ] 0.4 (B) Términos del programa de referidos y aviso de correos en la política de privacidad.

## 1. Backend
- [x] 1.1 V62 y estado PAUSED.
- [x] 1.2 Notificaciones: bandeja, preferencias, correo.
- [x] 1.3 Vigencia: recordatorios, pausa, reactivar, vendido por, enlace de un clic.
- [x] 1.4 Favoritos, cambio de precio, bajó de precio, vistas.
- [x] 1.5 Alertas de búsqueda.
- [x] 1.6 Estadísticas del vendedor.
- [x] 1.7 Importar texto y CSV de agencias.
- [x] 1.8 Referidos y créditos; destacados de bienvenida y certificación.
- [x] 1.9 Resúmenes semanales para redes.

## 2. Frontend
- [x] 2.1 Portal: notificaciones, Mis anuncios (vigencia, precio, estadísticas), favoritos, alertas, referidos,
  importar, CSV de agencias, página del enlace de un clic, créditos en Destacar.
- [x] 2.2 Backoffice: resúmenes; anuncios pausados.

## 3. Pruebas y demo
- [x] 3.1 Backend `mvn test`; frontend typecheck, vitest y build.
- [x] 3.2 Recorrido en el demo y capítulo en el video.
