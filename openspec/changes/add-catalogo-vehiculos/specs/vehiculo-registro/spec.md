## ADDED Requirements

### Requirement: Marca sugerida por el VIN
El sistema DEBE (SHALL) deducir del WMI del VIN (posiciones 1 a 3, o 1 a 3 más 12 a 14 para fabricantes de bajo volumen) el fabricante, su país y sus marcas del catálogo, para sugerir la marca cuando no hay una elegida y avisar cuando la elegida no es de ese fabricante. Un VIN desconocido, inválido o inconsistente NO DEBE (MUST NOT) bloquear el anuncio.

#### Scenario: VIN de un fabricante con una sola marca
- **WHEN** el VIN del vehículo empieza con un WMI de un fabricante que tiene una sola marca en el catálogo y el texto de marca no casa
- **THEN** el pendiente de marca lleva esa marca como sugerencia

#### Scenario: Marca inconsistente
- **WHEN** el vendedor elige una marca que no es del fabricante del VIN
- **THEN** el portal muestra un aviso y permite guardar y publicar

### Requirement: Códigos del catálogo desde el registro
El sistema DEBE (SHALL) emparejar con el catálogo la marca, el modelo y el estilo que devuelve el registro, y cuando casan, sus códigos DEBEN reemplazar la elección previa del vendedor en ese nivel, conservando el texto del registro en el anuncio.

#### Scenario: Registro consultado después de la elección
- **WHEN** el vendedor eligió un modelo y después la consulta al registro devuelve un modelo que casa con otro código
- **THEN** el anuncio queda con el código que casó con el registro
