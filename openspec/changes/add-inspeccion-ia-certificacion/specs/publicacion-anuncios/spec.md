## MODIFIED Requirements

### Requirement: Nivel de confianza visible
El sistema DEBE (SHALL) mostrar en cada anuncio su nivel de confianza registral (`NONE` o `REGISTRY_VERIFIED`, con la fecha de consulta) y, si tiene certificado vigente, su nivel de certificación (`AI_INSPECTED`, `PARTNER_INSPECTED` o `MOTORIA_CERTIFIED`) con su vigencia y el enlace al informe; un certificado vencido o revocado NO DEBE (MUST NOT) mostrarse.

#### Scenario: Anuncio sin inspección
- **WHEN** un comprador ve un anuncio que solo tiene datos registrales
- **THEN** el anuncio muestra "Datos registrales verificados" sin sello de inspección

#### Scenario: Anuncio certificado
- **WHEN** un comprador ve un anuncio con certificado `PARTNER_INSPECTED` vigente
- **THEN** el anuncio muestra el sello "Inspección en aliado", la fecha de vigencia y el enlace al informe

### Requirement: Búsqueda y filtros
El sistema DEBE (SHALL) permitir buscar por marca, modelo, año, precio, kilometraje, provincia, combustible, transmisión, nivel de confianza registral y nivel mínimo de certificación vigente, y ordenar por relevancia (primero el nivel de certificación vigente), precio o año. El orden por precio justo queda para F3.

#### Scenario: Filtrar solo certificados
- **WHEN** el comprador filtra por "Inspección certificada" con un nivel mínimo
- **THEN** el resultado incluye solo anuncios publicados con certificado vigente del nivel pedido o superior

#### Scenario: Conteo del filtro de certificación
- **WHEN** el comprador ya filtró por marca y abre el grupo "Inspección certificada"
- **THEN** cada nivel muestra cuántos anuncios de esa marca tienen certificado vigente de al menos ese nivel, contados sin el filtro de certificación

### Requirement: Protocolo de fotos
El sistema DEBE (SHALL) exigir un juego mínimo de fotos según un protocolo configurable (frente, trasera, laterales, cuatro esquinas, interior, tablero con el odómetro encendido, motor, llantas, VIN o número de chasis) y validar la calidad, el ángulo y el contenido de cada foto. En F2 el mismo juego DEBE (MUST) exigirse para pedir la certificación en modo `REMOTE`, la IA valida el contenido dentro de la inspección y el sistema DEBE (MUST) rechazar dentro de la inspección la foto que la IA señale como de otro vehículo.

#### Scenario: Falta la foto del odómetro
- **WHEN** el vendedor intenta pedir la certificación sin la foto del tablero con el odómetro
- **THEN** el sistema indica qué falta y no permite solicitar certificación

#### Scenario: Foto de otro vehículo
- **WHEN** la IA detecta que una foto no corresponde al vehículo
- **THEN** el sistema rechaza la foto en la inspección con `PHOTO_OTHER_VEHICLE`, lo registra como señal de riesgo y envía el caso al analista
