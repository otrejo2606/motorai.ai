## ADDED Requirements

### Requirement: Catálogo de códigos de falla por marca
El sistema DEBE (SHALL) mantener un catálogo de códigos OBD-I y OBD-II relacionado con la tabla de marcas del catálogo de vehículos y DEBE (MUST) resolver cada código por marca y año antes que por el genérico.

#### Scenario: Código de la marca
- **WHEN** el vehículo es de una marca que tiene su propia descripción del código P1300 para su año
- **THEN** la lectura usa la descripción y la gravedad de la marca

#### Scenario: Código genérico
- **WHEN** la marca no tiene el código P0420 y el vehículo es OBD-II
- **THEN** la lectura usa la descripción genérica OBD-II

#### Scenario: OBD-I sin genérico
- **WHEN** el vehículo es OBD-I y la marca no tiene el código 21
- **THEN** el código queda sin descripción del catálogo

#### Scenario: Corte por año
- **WHEN** el vehículo es de 1992 y la marca no tiene un corte propio
- **THEN** el protocolo sugerido es OBD-I, y el taller puede cambiarlo en la vista previa

### Requirement: Importación del catálogo por CSV
El sistema DEBE (SHALL) permitir solo a ADMIN importar códigos desde un CSV con vista previa, todo o nada, validando que la marca exista y permitiendo reemplazar los códigos de la misma fuente.

#### Scenario: Fila con marca desconocida
- **WHEN** una fila trae una marca que no está en el catálogo
- **THEN** no se carga ninguna fila y el informe dice «Fila N: la marca no existe en el catálogo»

#### Scenario: Reemplazo de la fuente
- **WHEN** el ADMIN importa con «reemplazar los códigos de la misma fuente»
- **THEN** los códigos activos de esa fuente que no vienen en el archivo se desactivan y los que vienen se actualizan

### Requirement: Lectura agnóstica del reporte del escáner
El sistema DEBE (SHALL) leer el reporte de cualquier escáner (PDF, CSV, TXT, texto pegado o foto) con una sola extracción genérica, sin lectores por marca ni por app, y DEBE (MUST) mostrar una vista previa que el taller confirma antes de guardar.

#### Scenario: Sufijos y repetidos
- **WHEN** el texto trae «p0 301», «P-0301», «P0301-00» y «U0100 87»
- **THEN** la vista previa muestra P0301 una sola vez con el byte de falla 00 y U0100 con el byte 87

#### Scenario: Estado por sección
- **WHEN** un código aparece bajo «Códigos pendientes»
- **THEN** su estado es pendiente

#### Scenario: Sin estado
- **WHEN** la línea del código no dice el estado
- **THEN** el estado es «Sin dato», cuenta como activo y el taller lo puede corregir

#### Scenario: Falsos positivos
- **WHEN** el reporte trae un número de parte «12345-P0420X», un color «#C0035A», una fecha y voltajes
- **THEN** no se toma ningún código

#### Scenario: Sin códigos
- **WHEN** el reporte no tiene códigos
- **THEN** la vista previa dice «No se encontraron códigos en el reporte» y solo se guarda si el taller confirma «sin códigos»

#### Scenario: Foto del escáner
- **WHEN** el taller sube una foto o un PDF escaneado
- **THEN** la lectura se pide al puerto de IA, cada código propuesto pasa las mismas validaciones de formato y se marca con origen IA

#### Scenario: Alertas de VIN y kilometraje
- **WHEN** el VIN del reporte no coincide con el del vehículo o el kilometraje difiere más de la tolerancia
- **THEN** la vista previa muestra la alerta antes de confirmar

#### Scenario: Evidencia
- **WHEN** el taller confirma
- **THEN** el archivo original queda en almacenamiento privado y el backoffice lo puede abrir con un enlace temporal

### Requirement: Gravedad y semáforo de los códigos
El sistema DEBE (SHALL) dar a cada código una gravedad (catálogo, luego reglas propias) y DEBE (MUST) suspender el sello solo con un código crítico activo.

#### Scenario: Bolsa de aire
- **WHEN** la revisión del taller tiene B0001 activo
- **THEN** el módulo mecánico queda en rojo y el sello se suspende por riesgo mecánico

#### Scenario: Fallo de encendido
- **WHEN** la revisión tiene P0301 activo
- **THEN** es una observación ámbar y el sello no se suspende

#### Scenario: Código pendiente
- **WHEN** la revisión tiene P0420 pendiente
- **THEN** es informativo y no cambia el color del módulo

### Requirement: Informe OBD impreso
El sistema DEBE (SHALL) generar un informe OBD en PDF con el mismo acceso que el informe de inspección, la gravedad en color y texto y el aviso «Las descripciones son orientativas; el diagnóstico final corresponde al taller.».

#### Scenario: Comprador
- **WHEN** un comprador abre el informe OBD de un certificado vigente
- **THEN** ve los códigos, la gravedad, el resumen y las fuentes, sin placa ni VIN

#### Scenario: Código sin catálogo
- **WHEN** un código no está en el catálogo pero el escáner traía su descripción
- **THEN** el informe muestra la descripción del escáner marcada «(del escáner)»
