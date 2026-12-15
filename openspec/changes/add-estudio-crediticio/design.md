# Diseño · add-estudio-crediticio

## D1 Bancos y operadores
`financing.bank` y `financing.bank_operator`. ADMIN registra el banco y agrega operadores por el correo de su perfil (la persona debe haber entrado una vez a Motoria y tener el rol `BANK` en Keycloak). Una persona atiende a un solo banco. El operador solo ve las solicitudes y productos de su banco; un id ajeno responde 404.

## D2 Condiciones de cada línea de crédito
`financing.loan_product`: moneda (CRC o USD), tasa anual (0 a 60 %), fija o variable, prima mínima (%), plazo mínimo y máximo (1 a 120 meses), tope de endeudamiento (% del ingreso que pueden sumar todas las cuotas), comisión de formalización (%), monto mínimo y máximo, antigüedad máxima del vehículo **al final del crédito** y meses mínimos de empleo. Las cumple o no cada simulación: `DOWN_PAYMENT_TOO_LOW`, `TERM_OUT_OF_RANGE`, `AMOUNT_TOO_LOW`, `AMOUNT_TOO_HIGH`, `VEHICLE_TOO_OLD`, `EMPLOYMENT_TOO_SHORT`. Una solicitud que no las cumple no se envía.

## D3 Perfil financiero mínimo
Ingreso neto mensual, otros ingresos, gastos mensuales (vivienda, alimentación, servicios, transporte), pagos mensuales de deudas actuales, tipo de ingreso (asalariado, independiente, pensionado, otro) y meses en el trabajo o la actividad. Nada más: ni sexo, ni edad, ni estado civil, ni nacionalidad, ni dirección. Es declarado; el banco pide los documentos (orden patronal, constancia salarial, estados de cuenta) en la formalización. Su dueño puede borrarlo; las solicitudes enviadas conservan su copia.

## D4 Cálculo
- **Cuota** por sistema francés: `P·r / (1 − (1 + r)^−n)` con `r = tasa anual / 12`; `P / n` con tasa cero. Redondeo al céntimo; la última cuota absorbe el redondeo y el saldo termina en cero.
- **Capacidad**: `cuota máxima = min(ingreso × tope − deudas actuales, ingreso − gastos − deudas actuales)`. Resultado `FITS` si la cuota usa hasta el 85 % de la cuota máxima, `TIGHT` hasta el 100 % y `EXCEEDS` por encima. Con `EXCEEDS` se sugiere la prima que hace caber la cuota al mismo plazo (préstamo máximo por la fórmula inversa).
- Es informativo para el comprador y el banco: nunca aprueba ni rechaza.

## D4b Comparativa
En el simulador, una tabla con todas las líneas de crédito: tasa, cuota, comisión, intereses, costo del crédito (intereses más comisión), total pagado, si cumple las condiciones y la capacidad. Los montos van en la moneda del anuncio; los de un crédito en otra moneda se convierten con el tipo de cambio de referencia y se marcan con «≈». Se ordena por menor cuota, menor costo del crédito o menor tasa; las que no cumplen van al final. «Menor cuota» y «Menor costo total» se marcan solo entre las que cumplen. No incluye seguros (pendiente con la correduría).

## D5 Solicitud de precalificación
Requisitos: identidad nivel 2, perfil, consentimiento `SHARE_BANK` vigente, anuncio publicado que no sea propio, producto activo de banco activo, condiciones cumplidas. Una abierta por comprador, anuncio y banco; hasta 10 por día. Estados `SENT → IN_REVIEW → PREAPPROVED | DECLINED`, y `WITHDRAWN` por el comprador mientras esté abierta (también preaprobada). Al abrirla, el banco la pasa a revisión. El banco ve el presupuesto, el ratio de endeudamiento y, porque el comprador consintió, su nombre, correo y teléfono. Avisos: `CREDIT_APPLICATION_RECEIVED` a los operadores del banco y `CREDIT_DECISION` al comprador.

## D6 Moneda
Cada línea de crédito tiene su moneda. El precio, la prima y el presupuesto se convierten con el tipo de cambio de referencia `motoria.financing.usd-crc-rate` (variable `MOTORIA_FINANCING_USD_CRC_RATE`, 505 por defecto). Es una referencia para comparar: el banco aplica el suyo al formalizar. Pendiente: tomarlo del servicio web del BCCR.

## Contrato
- Público: `GET /financing/products`, `POST /financing/simulations`, `GET /financing/products/{id}/schedule?loanAmount=&termMonths=`.
- Comprador: `GET|PUT|DELETE /me/financial-profile`, `GET|POST /me/credit-applications`, `POST /me/credit-applications/{id}/withdraw`.
- Banco (`BANK`): `GET /bank/me`, `POST /bank/products`, `PUT /bank/products/{id}`, `GET /bank/credit-applications`, `GET /bank/credit-applications/{id}`, `POST /bank/credit-applications/{id}/decision`.
- ADMIN (BACKOFFICE solo lectura): `GET|POST /admin/financing/banks`, `PUT /admin/financing/banks/{id}`, `POST|DELETE /admin/financing/banks/{id}/operators[/{userId}]`, `POST /admin/financing/banks/{id}/products`, `PUT /admin/financing/loan-products/{id}`, `GET /admin/financing/credit-applications`.
