# Reportes de escáner de ejemplo (add-lectura-obd)

Archivos genéricos e inventados para probar "Importar reporte del escáner" en la captura del taller aliado.
No provienen de ningún escáner ni marca real; los VIN son de ejemplo.

| Archivo | Qué prueba |
|---|---|
| 01-columnas.csv | CSV con columnas (módulo, código, descripción, estado) |
| 02-otro-orden.csv | CSV con las columnas en otro orden, en inglés y en minúscula |
| 03-escaner-mano.txt | Escáner de mano: VIN, odómetro y secciones "almacenados"/"pendientes" |
| 04-pegado-desordenado.txt | Texto pegado: "p0 301", "P-0301", sufijos UDS, repetidos y falsos positivos |
| 05-english-report.txt | Reporte en inglés con millas y secciones confirmed/pending/permanent |
| 06-multimodulo.txt | Escaneo por módulos ECM/TCM/ABS/SRS con un código crítico |
| 07-falsos-positivos.txt | Sin códigos: números de parte, hex, fechas y voltajes no se toman |
| 08-obd1-destello.txt | Vehículo OBD-I: códigos de destello de 2 dígitos |
| 09-foto-escaner.png | Imagen (se lee con IA; en demo el stub devuelve P0301 y P0420 de muestra) |
