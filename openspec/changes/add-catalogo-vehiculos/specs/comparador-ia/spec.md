## ADDED Requirements

### Requirement: Precio justo por código del catálogo
El sistema DEBE (SHALL) comparar el anuncio con los comparables por código de modelo cuando ambos lo tienen y por texto cuando falta en alguno, usar los precios de referencia del mismo código de modelo o, sin código, del mismo texto, y preferir los de la misma versión cuando el anuncio la tiene; y DEBE permitir al `ADMIN` elegir marca, modelo y versión del catálogo al cargar un precio de referencia, validando que correspondan entre sí y al año.

#### Scenario: Mismo modelo escrito distinto
- **WHEN** el anuncio tiene `TOYOTA.RAV4` y un precio de referencia vigente se cargó con ese código y el texto «Rav 4»
- **THEN** el precio justo usa ese precio de referencia

#### Scenario: Comparable sin código
- **WHEN** un comparable publicado no tiene código de modelo
- **THEN** se compara con el anuncio por el texto de marca y modelo, como antes del catálogo

#### Scenario: Selección inválida en el precio de referencia
- **WHEN** el `ADMIN` envía una versión que no es del modelo elegido
- **THEN** el sistema responde `CATALOG_SELECTION_INVALID` y no guarda el precio
