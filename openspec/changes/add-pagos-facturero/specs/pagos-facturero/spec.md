## ADDED Requirements

### Requirement: Cobro del anuncio con Facturero
El sistema SHALL cobrar con Facturero los servicios de `motoria.facturero.purposes` y MUST NOT enviarle cobros de otros servicios ni de otra moneda que colones.

#### Scenario: Destacado
- **WHEN** quien vende pide destacar su anuncio y `PROMOTION` está en la lista
- **THEN** se crea una pre-factura por el monto exacto de la tarifa, con IVA incluido, y recibe la página de pago

#### Scenario: Monto distinto
- **WHEN** el total que devuelve Facturero no es el del cobro
- **THEN** el cobro no se abre

### Requirement: Solo un pago verificado y del ambiente correcto activa el servicio
El sistema SHALL activar el servicio una sola vez, con un callback de firma válida y menos de 5 minutos o con la consulta a Facturero, y MUST NOT aceptar un pago de prueba con la llave de producción.

#### Scenario: Callback perdido
- **WHEN** el callback no llega y el cobro sigue pendiente
- **THEN** el job consulta a Facturero y aplica el pago

#### Scenario: Pasarela en pruebas
- **WHEN** llega un pago `SANDBOX` y la llave es de producción
- **THEN** se registra un error y el servicio no se activa

### Requirement: Comprobante y reembolso
El sistema SHALL guardar la clave del comprobante cuando recibe que Hacienda lo aceptó, aunque ese aviso llegue antes que el del pago, y SHALL pedir cada reembolso con una clave idempotente propia.

#### Scenario: Pago tardío
- **WHEN** se confirma un pago de un cobro ya cerrado
- **THEN** se pide el reembolso y se registra que falta la nota de crédito
