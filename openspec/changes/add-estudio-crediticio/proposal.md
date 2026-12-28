# Estudio crediticio: bancos, condiciones, amortización y capacidad de endeudamiento

## Why

El comprador de un carro usado casi siempre necesita financiamiento, y hoy Motoria no le dice cuánto pagaría ni si le alcanza. El plan de la plataforma (`define-plataforma-motoria`, F6 `precalificacion-credito`) pide simular la cuota por banco y armar un expediente que el banco decide. El dueño definió el alcance (2026-12-15): los bancos se registran y cargan sus condiciones (prima, tasa, plazo), el sistema calcula la amortización y se pide **lo mínimo** del comprador (ingresos, gastos, deudas) para determinar su capacidad de endeudamiento.

## What Changes

- **Bancos aliados** (ADMIN): registro, operadores (personas con el rol `BANK`) y líneas de crédito con sus condiciones: moneda, tasa anual fija o variable, prima mínima, plazo mínimo y máximo, tope de endeudamiento, comisión de formalización, montos mínimo y máximo, antigüedad máxima del vehículo y meses mínimos de empleo. El banco también puede cargar y cambiar sus propias condiciones desde su portal.
- **Simulador** en cada anuncio (público): con la prima y el plazo, la cuota de cada línea de crédito por sistema francés, comisión, intereses totales, total pagado y las condiciones que no se cumplen. Tabla de amortización completa.
- **Comparativa de financiamientos**: todos los bancos lado a lado en la moneda del anuncio, ordenables por cuota, costo del crédito o tasa, con la menor cuota y el menor costo total marcados.
- **Perfil financiero mínimo** del comprador: ingreso neto, otros ingresos, gastos mensuales, pagos de deudas actuales, tipo de ingreso y meses en el trabajo. Sin variables protegidas. Solo lo ve su dueño; puede borrarlo.
- **Capacidad de endeudamiento** por línea de crédito: la cuota máxima es el menor entre el tope de endeudamiento del banco y lo que queda del presupuesto. Resultado «le alcanza», «le alcanza justo» o «supera su capacidad», con la prima que haría falta.
- **Solicitud de precalificación** al banco que el comprador elija: exige identidad verificada (nivel 2), perfil y el consentimiento «Envío a entidades financieras». Congela una copia del vehículo, la simulación y el presupuesto. El banco la ve en su portal, la estudia y registra su decisión (preaprobada con condiciones o rechazada); el comprador recibe el aviso y puede retirarla.
- **Backoffice**: bancos y condiciones; seguimiento de solicitudes sin ingresos ni datos de contacto.
- **Migración V63** (esquema `financing`).

## Impact

- Specs: delta de `precalificacion-credito`.
- Código: módulo `financing` (dominio, repositorios, servicios, REST), `common/port/UserLookupPort` (implementado en `user`), dos tipos de aviso nuevos, `V63__estudio_crediticio.sql`, `application.properties` (`motoria.financing.usd-crc-rate`), portal (simulador, perfil financiero, solicitudes, portal del banco), backoffice (bancos y solicitudes), demo (rol `BANK`, usuario `banco@motoria.demo`, tres bancos ficticios).
- Variable de entorno nueva: `MOTORIA_FINANCING_USD_CRC_RATE` (tipo de cambio de referencia).
- Motoria no aprueba créditos ni consulta el CIC de SUGEF: el banco decide.
