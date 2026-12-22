# Tarjetas TIVE de ejemplo (add-lectura-tive-dekra)

Tarjetas de inspección técnica vehicular (TIVE) **100 % ficticias** para probar la lectura en la demo: placas,
VIN, números de TIVE y estaciones son inventados (los VIN empiezan por `9ZZTVE`). No provienen de ninguna tarjeta
real. Son la copia en texto (como la daría un OCR o el texto de un PDF) de una tarjeta; la foto es un PNG mínimo.

| Archivo | Qué prueba |
|---|---|
| 01-favorable.txt | Favorable, sin defectos; etiquetas y valores en la misma línea, km con punto de miles |
| 02-favorable-leves.txt | Favorable con defectos leves; cada valor en la línea siguiente a su etiqueta y un defecto partido en varias líneas |
| 03-desfavorable-grave.txt | Desfavorable con un defecto GRAVE y fecha máxima de reinspección («Requiere nueva inspección DEKRA») |
| 04-muy-grave.txt | Desfavorable con un defecto MUY GRAVE (suspende el sello por riesgo mecánico) y servicio de reinspección |
| 05-incoherente.txt | Texto en mayúsculas con ruido de OCR: placa «CL 505505», VIN con «I» en vez de «1», odómetro actual menor que el anterior, tarjeta vencida y «Favorable» con un defecto grave (validaciones en ERROR) |
| 06-foto-tive.png | Foto (se lee con IA; en demo el stub devuelve una tarjeta ficticia «favorable con defectos leves» de placa TVE900) |

Cómo probar: como vendedor, en «Vender» → paso «Equipamiento» (datos declarados y RTV) o en «Mis anuncios» →
«Tarjeta TIVE», suba uno de estos archivos, revise la vista previa y envíela. Como analista, en el backoffice →
«Tarjetas TIVE», abra la tarjeta, corrija si hace falta y confirme. Para que la placa y el VIN coincidan, use un
anuncio cuyo vehículo tenga esa placa o corrija los datos en la revisión.
