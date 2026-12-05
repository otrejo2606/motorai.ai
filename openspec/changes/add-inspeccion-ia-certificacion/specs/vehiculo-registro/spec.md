## ADDED Requirements

### Requirement: Diferencias observadas en las fotos
El sistema DEBE (SHALL) registrar como diferencia del vehículo, con fuente `PHOTO_OBSERVED` y la inspección de origen, todo VIN o color leído en las fotos de una inspección que no coincida con la ficha registral, conservando siempre el valor registral.

#### Scenario: Color repintado
- **WHEN** la inspección lee el color azul en un vehículo registrado como blanco
- **THEN** el sistema registra la diferencia `COLOR` con el valor registral, el observado, la fuente `PHOTO_OBSERVED` y la inspección, y la ficha sigue mostrando el color registral
