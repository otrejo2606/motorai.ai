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

## D7 Cobro al banco, no al comprador
Motoria cobra a cada banco por las solicitudes que le genera (Plan maestro, «5. Cómo cobrar por cada solicitud»). El comprador nunca paga ni ve remuneraciones: en «Mis solicitudes de crédito» solo ve el estado, la oferta y, si se formalizó, la fecha, el monto desembolsado y si incluye seguro. El convenio vive en el módulo `financing` (`financing.bank_agreement`, uno por banco). En el registro de atribución de respaldo (`coverage`), los eventos `FINANCING` se siguen anotando para medir, pero con monto cero, para no cobrar dos veces lo mismo.

## D8 Código MOT y ventana de atribución
Cada solicitud lleva un código `MOT-XXXXX` (el mismo alfabeto del respaldo; el espejo de respaldo reutiliza ese código). La ventana de atribución es de 30 días desde el envío, configurable por convenio (`attributionDays`) y por defecto con `MOTORIA_FINANCING_ATTRIBUTION_DAYS`. Lo que el banco acepta o formaliza fuera de la ventana no causa remuneración.

## D9 Solicitud calificada
Al enviarse, la solicitud se evalúa y queda **calificada** solo si está completa (vehículo, monto a financiar y plazo), trae el análisis de capacidad de pago del presupuesto del comprador, identidad nivel 2, la autorización vigente para enviarla a entidades financieras y que la consulten, y un teléfono válido de Costa Rica (8 dígitos, opcionalmente con 506, que empiezan con 2, 4, 5, 6, 7 u 8). **La prima no es requisito** (decisión de dic. 2026): una solicitud sin prima cuenta igual; la prima mínima de la línea, si la tiene, se valida antes de enviar. Exclusiones: duplicada (mismo comprador, vehículo y banco enviada dentro de la ventana), contacto previo documentado por el banco (D11) y teléfono inválido. Se guardan el resultado, los motivos (`MISSING_VEHICLE`, `MISSING_AMOUNT`, `MISSING_TERM`, `MISSING_CAPACITY`, `IDENTITY_NOT_VERIFIED`, `NO_BANK_CONSENT`, `INVALID_PHONE`, `DUPLICATE`, `PRIOR_CONTACT`; `MISSING_DOWN_PAYMENT` ya no se produce y queda solo para solicitudes evaluadas antes) y la fecha. Los ven el banco en su portal y el backoffice; el comprador no.

## D10 Tipo de línea
`financing.loan_product.kind`: `LOAN` (préstamo) o `LEASING`. El tipo se copia a la solicitud y decide el porcentaje al formalizar.

## D11 Aceptación, contacto previo y cierre
- Estado del prospecto, aparte del estado del crédito: `PENDING` (calificada, por aceptar), `NOT_QUALIFIED`, `ACCEPTED`, `REJECTED` (rechazada como no calificada, con motivo obligatorio).
- **Contacto previo**: mientras esté `PENDING` y dentro de N días desde el envío (por defecto 7, `MOTORIA_FINANCING_PRIOR_CONTACT_DAYS`, o el del convenio), el banco documenta con nota y enlace https a la evidencia que ya tenía contacto con la persona por ese vehículo. La solicitud deja de ser calificada (`PRIOR_CONTACT`).
- **Formalizada**: el banco reporta el monto desembolsado, la fecha (entre el envío y hoy) y si el préstamo incluye seguro. Si estaba `PENDING`, la formalización la acepta. Estado del crédito `FORMALIZED`.
- **Cancelada**: el banco reporta que no se formalizará (`CANCELLED`, nota opcional).
- Una rechazada como no calificada no se remunera aunque luego se formalice.

## D12 Convenio y modalidades
Un convenio por banco, con **una sola modalidad activa**. Causa remuneración solo si está activo, firmado y vigente en la fecha.
- `POR_SOLICITUD` (`PER_REQUEST`): tarifa por solicitud calificada **aceptada**, dentro de la ventana. Referencias: apertura USD 30, objetivo USD 25, piso USD 20; la tarifa pactada nunca baja del piso.
- `POR_DESEMBOLSO` (`PER_DISBURSEMENT`): porcentaje del monto desembolsado (0,85 % por defecto) al **formalizar** dentro de la ventana, con mínimo USD 100 y máximo USD 500 por crédito. Se descuenta lo ya causado por la misma solicitud (anticipo) y nunca queda negativo.
- Leasing: su propio porcentaje (1 % por defecto, entre 0,75 % y 1 %) sobre el monto financiado, con el mismo mínimo (USD 100) y máximo (USD 500) por solicitud calificada que un préstamo.
- Todo en USD. Un crédito en colones se convierte con `MOTORIA_FINANCING_USD_CRC_RATE`; la tasa usada queda en cada línea para auditarla.
- Valores de referencia configurables: `MOTORIA_FINANCING_REQUEST_FEE_OPENING`, `_TARGET`, `_FLOOR`, `MOTORIA_FINANCING_DISBURSEMENT_PCT`, `MOTORIA_FINANCING_LEASING_PCT`, `MOTORIA_FINANCING_MIN_FEE`, `MOTORIA_FINANCING_MAX_FEE`.
- Cada causación es una fila de `financing.credit_commission` (una por solicitud y concepto: `REQUEST_FEE`, `DISBURSEMENT_FEE`, `LEASING_FEE`).

## D13 Liquidación mensual
Un job el día 1 de cada mes (`MOTORIA_FINANCING_SETTLEMENT_CRON`, por defecto `0 45 6 1 * ?`; se apaga con `MOTORIA_FINANCING_JOBS_ENABLED=false`) liquida el mes cerrado: agrupa por banco todo lo causado y sin liquidar hasta el fin del mes, con detalle por solicitud (código MOT, fecha, modalidad, concepto y monto). Si el banco ya tiene liquidación para ese mes (mes cerrado), lo causado después pasa a la liquidación del mes siguiente, aunque su fecha sea del mes ya liquidado. Cada liquidación se envía a OmniaBrain por el outbox como `settlement.ready` (ruta `MOTORIA_OMNIABRAIN_PATH_SETTLEMENTS`, `/settlements` provisional), que emite la factura. El backoffice la ve con su detalle, la exporta en CSV y la marca conciliada; el ADMIN puede generar un mes a mano. El banco ve sus liquidaciones y su convenio en su portal.

## D14 Seguro dentro del préstamo
Si el banco reporta que el préstamo incluye seguro, el cotizador de seguros no atribuye una póliza para el mismo comprador y vehículo dentro de la ventana, salvo que se registre evidencia de que es otra póliza (`loanInsuranceEvidence` al emitir). La regla vive en `coverage`, que consulta a financiamiento por el puerto `CreditApplicationPort.loanIncludesInsurance`.

## Contrato
- Público: `GET /financing/products`, `POST /financing/simulations`, `GET /financing/products/{id}/schedule?loanAmount=&termMonths=`.
- Comprador: `GET|PUT|DELETE /me/financial-profile`, `GET|POST /me/credit-applications`, `POST /me/credit-applications/{id}/withdraw`.
- Banco (`BANK`): `GET /bank/me`, `POST /bank/products`, `PUT /bank/products/{id}`, `GET /bank/credit-applications`, `GET /bank/credit-applications/{id}`, `POST /bank/credit-applications/{id}/decision`.
- ADMIN (BACKOFFICE solo lectura): `GET|POST /admin/financing/banks`, `PUT /admin/financing/banks/{id}`, `POST|DELETE /admin/financing/banks/{id}/operators[/{userId}]`, `POST /admin/financing/banks/{id}/products`, `PUT /admin/financing/loan-products/{id}`, `GET /admin/financing/credit-applications`.
- Banco, solicitud calificada (D9 a D13): `POST /bank/credit-applications/{id}/lead`, `POST /bank/credit-applications/{id}/prior-contact`, `POST /bank/credit-applications/{id}/formalization`, `POST /bank/credit-applications/{id}/cancellation`, `GET /bank/agreement`, `GET /bank/settlements`, `GET /bank/settlements/{id}`, `GET /bank/settlements/{id}/csv`.
- Backoffice, convenios y liquidaciones: `GET /admin/financing/agreement-defaults`, `GET|PUT /admin/financing/banks/{bankId}/agreement` (PUT solo ADMIN), `GET /admin/financing/settlements?period=&bankId=`, `POST /admin/financing/settlements/generate` (ADMIN), `GET /admin/financing/settlements/{id}`, `GET /admin/financing/settlements/{id}/csv`, `POST /admin/financing/settlements/{id}/reconcile`.
- Evento a OmniaBrain: `settlement.ready` con banco, mes, total en USD y líneas.
