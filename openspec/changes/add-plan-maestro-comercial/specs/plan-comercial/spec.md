## ADDED Requirements

### Requirement: Código público del anuncio
El sistema DEBE (SHALL) asignar a cada anuncio un código `MOT-NNNN` único y estable, y NO DEBE (MUST NOT) derivarlo de la placa ni del vendedor.

#### Scenario: Anuncio nuevo
- **WHEN** se crea un anuncio
- **THEN** recibe el siguiente código de la secuencia y nunca cambia

#### Scenario: Compartir informe
- **WHEN** un visitante comparte el informe del anuncio
- **THEN** el texto incluye el código

### Requirement: Contacto con el vendedor sin publicar su número
El sistema DEBE (SHALL) llevar al comprador al WhatsApp del vendedor por una redirección del backend con un texto que incluye el carro y el código, y NO DEBE (MUST NOT) incluir el número en las respuestas públicas.

#### Scenario: Vendedor con WhatsApp
- **WHEN** un visitante abre «Escribir al vendedor» de un anuncio publicado con número
- **THEN** recibe 302 a `wa.me` con el texto editable y el clic se cuenta una vez por visitante y día

#### Scenario: Vendedor sin WhatsApp
- **WHEN** el anuncio no tiene número
- **THEN** la ficha mantiene el contacto actual (agendar cita) y la redirección responde 404 `LISTING_NO_WHATSAPP`

### Requirement: Pedir verificación desde el anuncio
El sistema DEBE (SHALL) abrir el WhatsApp de Motoria con «Quiero verificar el {carro} {código}» y, sin número configurado, llevar a `/verificar` con el código del anuncio, sin poner la placa en la URL.

#### Scenario: Código en el chat
- **WHEN** un cliente escribe `MOT-2587` de un anuncio publicado
- **THEN** el asistente enlaza la conversación al anuncio y ofrece los niveles de verificación sin pedir la placa

#### Scenario: Sin WhatsApp de Motoria
- **WHEN** `VITE_MOTORIA_WHATSAPP` está vacío
- **THEN** el botón lleva a `/verificar?anuncio=MOT-2587` y la orden toma la placa del anuncio

### Requirement: Precios configurables
El sistema DEBE (SHALL) leer los precios del anuncio, destacado, verificación y planes de agencia desde la configuración y NO DEBE (MUST NOT) escribirlos en la interfaz.

#### Scenario: Plan de agencia en el contrato
- **WHEN** OmniaBrain informa un contrato con el plan `AGENCIA-25`
- **THEN** el límite de anuncios activos de la agencia es 25

#### Scenario: Más de 100 anuncios
- **WHEN** un visitante abre `/agencias`
- **THEN** ve los planes configurados y «Más de 100: cotización»

### Requirement: Venta asistida con comisión solo al cierre
El sistema DEBE (SHALL) calcular la comisión de la venta asistida solo con un cierre confirmado con un comprador atribuible, aplicando las condiciones aceptadas, y NO DEBE (MUST NOT) cobrar sin cierre confirmado.

#### Scenario: Cálculo para un particular
- **WHEN** se cierra en USD 20 000 con un comprador presentado hace 10 días
- **THEN** la comisión es USD 200

#### Scenario: Con verificación pagada
- **WHEN** el vendedor ya pagó una verificación de ese carro
- **THEN** la comisión es USD 171

#### Scenario: Venta directa
- **WHEN** el comprador no fue presentado por Motoria o cerró fuera de la ventana de atribución
- **THEN** la comisión es 0 y no se emite cobro

#### Scenario: Cancelación
- **WHEN** el personal cancela una solicitud sin motivo
- **THEN** el sistema responde 400 y la solicitud sigue abierta

#### Scenario: Condiciones nuevas
- **WHEN** el vendedor acepta una versión de condiciones distinta de la vigente
- **THEN** la solicitud se rechaza con `ASSISTED_SALE_TERMS_CHANGED`
