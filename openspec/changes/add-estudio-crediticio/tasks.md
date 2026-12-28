# Tasks · add-estudio-crediticio

Migración **V63**. Base: `feat/catalogo-vehiculos`.

## 0. Puertas del dueño
- [ ] 0.1 (B) Convenios con los bancos: tasas, prima mínima, plazos, tope de endeudamiento, documentos que piden y comisión para Motoria (por expediente o por crédito formalizado).
- [ ] 0.2 (B) Criterio de abogado: Ley 7786 artículo 15 bis (inscripción ante SUGEF) y base legal del envío de ingresos al banco (Ley 8968); texto del consentimiento «Envío a entidades financieras».
- [ ] 0.3 (B) Tipo de cambio: definir la fuente (servicio web del BCCR) y mientras tanto mantener `MOTORIA_FINANCING_USD_CRC_RATE`.
- [ ] 0.4 (B) Si la prenda del crédito se inscribe en el mismo acto del traspaso (D7.6 de la plataforma).
- [ ] 0.5 (B) Firmar el convenio de remuneración con cada banco y elegir su modalidad: por solicitud aceptada (apertura USD 30, objetivo USD 25, piso USD 20) o por desembolso (0,85 %, leasing 0,75 % a 1 %, mínimo USD 100 y máximo USD 500). Cargarlo en el backoffice y marcarlo firmado.
- [ ] 0.6 (B) Acordar con cada banco la ventana de atribución (30 días por defecto) y el plazo para documentar un contacto previo (7 días por defecto).
- [ ] 0.7 (B) Confirmar con OmniaBrain la ruta y el formato de `settlement.ready` (hoy `/settlements`, provisional).

## 1. Backend
- [x] 1.1 V63: esquema `financing` y tipos de aviso nuevos.
- [x] 1.2 Bancos, operadores y líneas de crédito (ADMIN y portal del banco).
- [x] 1.3 Cuota por sistema francés, tabla de amortización y préstamo máximo.
- [x] 1.4 Perfil financiero mínimo y capacidad de endeudamiento.
- [x] 1.5 Simulación por anuncio con conversión de moneda.
- [x] 1.6 Solicitudes: requisitos, decisión del banco, retiro y avisos.
- [x] 1.7 Seguimiento en el backoffice sin ingresos ni contacto.

## 2. Frontend
- [x] 2.1 Portal: simulador en el anuncio, comparativa entre bancos, perfil financiero, mis solicitudes, portal del banco.
- [x] 2.2 Backoffice: bancos y condiciones, solicitudes de crédito.

## 3. Pruebas y demo
- [x] 3.1 Backend `mvn test`; frontend typecheck, vitest y build.
- [x] 3.2 Demo: rol `BANK`, `banco@motoria.demo`, tres bancos ficticios; capítulo en el video.

## 4. Solicitud calificada y remuneración de los bancos (V82)
- [x] 4.1 V82: tipo de línea, calificación, prospecto, contacto previo, formalización y cancelación en la solicitud; `financing.bank_agreement`, `financing.credit_commission`, `financing.settlement`; evidencia de seguro en `coverage.partner_request`.
- [x] 4.2 Calificación al enviar (D9) y exclusiones: duplicada, contacto previo, teléfono inválido.
- [x] 4.3 Portal del banco: aceptar o rechazar con motivo, contacto previo con evidencia, formalizada y cancelada (D11).
- [x] 4.4 Convenio por banco con una modalidad y cálculo en USD: por solicitud, por desembolso y leasing, con piso, mínimo, máximo, anticipo y ventana (D12).
- [x] 4.5 Liquidación mensual por banco, `settlement.ready` a OmniaBrain por el outbox, CSV y conciliación; el banco ve las suyas (D13).
- [x] 4.6 Seguro dentro del préstamo: el cotizador no atribuye la póliza sin evidencia (D14); `FINANCING` en respaldo se mide con monto cero (D7).
- [x] 4.7 Backoffice: convenio en cada banco, calificación en solicitudes de crédito y página «Liquidaciones de financiamiento».
- [x] 4.8 Comprador: «Mis solicitudes de crédito» muestra formalizada y cancelada, sin remuneraciones.
- [x] 4.9 Demo: convenios de los tres bancos ficticios con modalidades distintas, solicitudes en varios estados y liquidaciones del mes anterior.
- [x] 4.10 Pruebas: piso, mínimo y máximo, anticipo, ventana vencida, duplicadas, contacto previo y liquidación.

