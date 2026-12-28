# Tareas · add-plan-maestro-comercial

- [x] V79: secuencia y `public_code` del anuncio (relleno de los existentes), `contact_whatsapp`, clics en `listing_view_daily`, `messaging.conversation.listing_id` y enlace `LISTING`, propósito de cobro `ASSISTED_SALE`, esquema `assisted_sale`
- [x] Código `MOT-NNNN` en la ficha, «Mis anuncios», estadísticas y «Compartir informe»; códigos de solicitudes a aliados siempre con una letra
- [x] «Escribir al vendedor» por redirección del backend (número privado) y contacto actual sin WhatsApp; «Pedir verificación» al WhatsApp de Motoria o a `/verificar?anuncio=`
- [x] Clics de salida deduplicados por visitante y día; totales de 30 días en las estadísticas; edición del WhatsApp del anuncio
- [x] Asistente: código de anuncio, enlace a la conversación y niveles con la placa conocida
- [x] Precios del piloto en `application.properties` y `deploy/demo/docker-compose.yml`; variables en `deploy/prod/.env.example`
- [x] Catálogo de planes de agencia, `GET /agency-plans`, página `/agencias`, límite del contrato de OmniaBrain por plan y precio en el backoffice
- [x] Venta asistida: condiciones versionadas, solicitud y cancelación del vendedor, calculadora, backoffice `/assisted-sales` (compradores, cierre, cobro, cancelación con motivo)
- [x] Pruebas: cálculo de la comisión, entidad y servicio de venta asistida, recursos REST, catálogo de planes, contrato con plan, clasificador y asistente, contacto del anuncio; vitest de las ayudas y de los botones
- [ ] **Dueño**: configurar `VITE_MOTORIA_WHATSAPP` en el portal del demo (sin él «Pedir verificación» lleva a `/verificar`)
- [ ] **Dueño / legal**: revisar el texto de las condiciones de la venta asistida antes de publicar una versión nueva
- [ ] Confirmar el tipo de cambio del destacado (₡505 por USD) antes de cobrar en producción
