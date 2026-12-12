## ADDED Requirements

### Requirement: Catálogo canónico compartido con OMNIA y NEXUS
El sistema DEBE (SHALL) mantener un catálogo de fabricantes, WMI, marcas, modelos y versiones con los mismos códigos canónicos que OMNIA y NEXUS (marca `TOYOTA`, modelo `TOYOTA.COROLLA`, versión `TOYOTA.COROLLA.2024.LE-1-8L-CVT`), calculados con la misma regla de normalización, con la fuente de cada entrada (`NHTSA_VPIC` o `MOTORIA`) y su auditoría. El sistema NO DEBE (MUST NOT) borrar entradas ni cambiar el código de una entrada al cambiar su nombre.

#### Scenario: Mismo código que OMNIA
- **WHEN** se normaliza el nombre «Mercedes-Benz» o «Land Rover»
- **THEN** el código es `MERCEDES-BENZ` o `LAND-ROVER`, igual al que calcula `VehicleCatalogCodes` de OMNIA

#### Scenario: Cambio de nombre
- **WHEN** un `ADMIN` cambia el nombre de un modelo
- **THEN** el modelo conserva su código y los anuncios que lo usan no cambian

#### Scenario: Desactivar
- **WHEN** un `ADMIN` desactiva una marca
- **THEN** la marca deja de aparecer en las listas públicas y sigue en la base con `active = false`

### Requirement: Listas públicas dependientes
El sistema DEBE (SHALL) publicar sin sesión las marcas activas, los modelos activos de una marca y las versiones activas de un modelo, opcionalmente solo las vendidas en un año, con caché que se vacía con cada escritura del `ADMIN`. Los nombres de marca y modelo NO DEBEN (MUST NOT) traducirse.

#### Scenario: Versiones por año
- **WHEN** el portal pide las versiones de `TOYOTA.COROLLA` para el año 2020
- **THEN** el sistema devuelve solo las versiones activas cuyo rango de años incluye 2020

### Requirement: Mantenimiento del catálogo por el ADMIN
El sistema DEBE (SHALL) permitir solo al rol `ADMIN` crear marcas, modelos y versiones con fuente `MOTORIA`, cambiar su nombre, desactivarlas o reactivarlas, e importar versiones desde un CSV con encabezado fijo, validando cada línea con las mismas reglas que el alta manual, informando línea, campo y motivo de cada error, omitiendo las versiones que ya existen y ofreciendo una revisión sin cargar.

#### Scenario: CSV con errores
- **WHEN** el `ADMIN` importa un CSV con una línea de año inválido y otra con un modelo inexistente
- **THEN** el sistema carga las demás líneas e informa las dos con su número de línea, campo y código (`INVALID`, `MODEL_NOT_FOUND`)

#### Scenario: Rol sin permiso
- **WHEN** un usuario con rol `BACKOFFICE` intenta crear una marca
- **THEN** el sistema responde 403

### Requirement: Bandeja de nombres pendientes
El sistema DEBE (SHALL) registrar como pendiente cada nombre de marca, modelo o versión que llega del registro o del vendedor y no casa con el catálogo ni con un alias aprobado, con su texto original, el código propuesto, el padre, el año, el origen (`REGISTRY` o `SELLER`) y los anuncios que lo usan; y permitir al `ADMIN` aprobarlo como entrada nueva (`APPROVED`), asociarlo a un código existente del mismo nivel (`MAPPED`) o rechazarlo (`REJECTED`), guardando quién y cuándo decidió. Una decisión NO DEBE (MUST NOT) tomarse dos veces.

#### Scenario: Mismo texto en dos anuncios
- **WHEN** dos anuncios traen la marca «Chery» que no está en el catálogo
- **THEN** hay un solo pendiente `CHERY` con uso 2

#### Scenario: Asociar
- **WHEN** el `ADMIN` asocia el pendiente de modelo `TOYOTA.COROLLA-CROSS-XLE` a `TOYOTA.COROLLA-CROSS`
- **THEN** el pendiente queda `MAPPED` con ese código y el próximo emparejamiento de ese texto da `TOYOTA.COROLLA-CROSS` sin crear un pendiente

### Requirement: Actualización desde vPIC preparada
El sistema DEBE (SHALL) tener un puerto para una actualización futura del catálogo desde NHTSA vPIC; mientras el dueño no lo autorice, el adaptador NO DEBE (MUST NOT) llamar a servicios externos.

#### Scenario: Sin implementación
- **WHEN** se consulta el puerto de vPIC
- **THEN** el adaptador vacío no devuelve modelos y no hace llamadas de red
