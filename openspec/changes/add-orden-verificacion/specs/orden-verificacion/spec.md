## ADDED Requirements

### Requirement: Orden de verificación
El sistema DEBE (SHALL) permitir que una persona con sesión pida la verificación de un vehículo por placa, con enlace opcional del anuncio en otro sitio, nivel `BASIC` o `FULL` y datos de contacto, y DEBE (MUST) asignar un código `VER-XXXXX` único.

#### Scenario: Orden básica
- **WHEN** una persona pide el expediente digital de la placa «bcd 123» con su nombre y teléfono
- **THEN** la orden se crea con la placa `BCD123`, nivel `BASIC`, estado `PENDING_PAYMENT` y un código `VER-XXXXX`

#### Scenario: Evaluación completa sin autorización
- **WHEN** la persona pide la evaluación completa sin declarar la autorización del propietario
- **THEN** el sistema rechaza la orden con `VERIFICATION_OWNER_CONSENT_REQUIRED`

#### Scenario: Enlace inválido
- **WHEN** el enlace del anuncio no empieza con http:// o https://
- **THEN** el sistema rechaza la orden con `VERIFICATION_INVALID_LINK`

### Requirement: Pago antes del servicio
El sistema DEBE (SHALL) cobrar el precio configurado con el flujo de cobros de Motoria antes de iniciar la verificación y NO DEBE (MUST NOT) aceptar un precio enviado por el cliente.

#### Scenario: Pago confirmado
- **WHEN** el proveedor confirma el pago del cobro de la orden
- **THEN** la orden pasa a `PAID` y entra a la bandeja del backoffice

#### Scenario: Pago no completado
- **WHEN** el cobro vence o se rechaza
- **THEN** la orden pasa a `CANCELLED` y no se presta el servicio

#### Scenario: Pago tardío de una orden cancelada
- **WHEN** llega el pago de una orden que la persona canceló
- **THEN** el servicio no se presta y el pago se reembolsa

#### Scenario: Precio distinto
- **WHEN** el precio aceptado no coincide con el configurado
- **THEN** el sistema rechaza la orden con `VERIFICATION_PRICE_MISMATCH` y no abre ningún cobro

#### Scenario: Sin proveedor de pago
- **WHEN** no hay proveedor de pago configurado
- **THEN** el portal no ofrece la orden y el backend responde `VERIFICATION_NOT_AVAILABLE`

### Requirement: Procesamiento en el backoffice
El backoffice DEBE (SHALL) tomar las órdenes pagadas, consultar el registro con el módulo de vehículos, asignar un taller aliado en `FULL`, registrar los resultados y entregar el informe solo cuando esté completo.

#### Scenario: Entrega incompleta
- **WHEN** el operador intenta entregar sin consulta registral con datos o sin conclusión
- **THEN** el sistema responde `VERIFICATION_NOT_DELIVERABLE` con lo que falta

#### Scenario: Evaluación completa
- **WHEN** la orden `FULL` tiene aliado, revisión mecánica, registro, revisión visual y conclusión
- **THEN** la orden pasa a `DELIVERED` y se avisa a la persona

#### Scenario: Esperar al propietario
- **WHEN** el operador asignó el aliado de una orden `FULL` en proceso
- **THEN** puede pasarla a `WAITING_OWNER` y volver a `IN_PROGRESS` cuando el propietario lleva el vehículo

#### Scenario: No se puede entregar
- **WHEN** el `ADMIN` devuelve el pago de una orden pagada con un motivo
- **THEN** la orden pasa a `REFUNDED`, el cobro se reembolsa y se avisa a la persona

### Requirement: Informe compartible
El sistema DEBE (SHALL) permitir compartir el informe entregado mediante un enlace con un token imposible de adivinar y con vencimiento, y DEBE (MUST) responder igual a un token inválido, desconocido, desactivado o vencido.

#### Scenario: Compartir
- **WHEN** la persona crea un enlace para su informe entregado
- **THEN** recibe `/informe/{token}` vigente 30 días y solo se guarda la huella del token

#### Scenario: Enlace nuevo
- **WHEN** la persona crea un segundo enlace
- **THEN** el primero deja de funcionar

#### Scenario: Enlace vencido
- **WHEN** alguien abre un enlace vencido o desactivado
- **THEN** el sistema responde 404 sin revelar si el informe existe

#### Scenario: Sin indexación
- **WHEN** un buscador visita `/informe/{token}`
- **THEN** la respuesta lleva `noindex` y no se guarda en caché

### Requirement: Mis verificaciones
El portal DEBE (SHALL) listar las órdenes de la persona con su estado y avance, permitir pagar o cancelar una orden pendiente y ver y compartir el informe entregado.

#### Scenario: Orden ajena
- **WHEN** una persona consulta la orden de otra
- **THEN** el sistema responde 404
