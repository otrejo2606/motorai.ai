# Respuestas reales de la NHTSA (recortadas)

Obtenidas con `curl` el 2026-12-22 de los servicios públicos gratuitos de la NHTSA (sin llave):

- `vpic-decode-1HGCM82633A004352.json`: `GET https://vpic.nhtsa.dot.gov/api/vehicles/DecodeVinValues/1HGCM82633A004352?format=json`
  (VIN de ejemplo de la documentación de la NHTSA; respuesta completa).
- `vpic-decode-check-digit-error.json`: la misma consulta con un VIN de 17 caracteres cuyo dígito verificador no
  calcula (`JTDBR32E720123456`): vPIC devuelve marca y año pero `ErrorCode` "1,8" y ningún modelo.
- `recalls-honda-accord-2003.json`: `GET https://api.nhtsa.gov/recalls/recallsByVehicle?make=HONDA&model=Accord&modelYear=2003`
  recortada a las 3 primeras campañas (`Count` conserva el total real, 24).
- `recalls-unknown-model-http400.json`: la misma consulta con un modelo inexistente: responde HTTP 400 con este cuerpo.
