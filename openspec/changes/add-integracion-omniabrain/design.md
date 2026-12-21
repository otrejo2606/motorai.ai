# Diseño · add-integracion-omniabrain

## D1. Reparto de responsabilidades

| Tema | Sistema de registro | El otro sistema |
|---|---|---|
| Vehículo, anuncio, informe, sello | Motoria | — |
| Solicitudes a aliados y atribución | Motoria | OmniaBrain recibe los eventos para liquidar |
| Clientes facturables (agencias, aliados, compradores con factura) | OmniaBrain | Motoria guarda solo la referencia |
| Contratos, planes, vigencia y renovación | OmniaBrain | Motoria aplica los derechos que resultan del contrato |
| Facturación electrónica (Hacienda) | OmniaBrain | Motoria muestra el enlace al comprobante |
| Cobro único y mensual, cobranza | OmniaBrain | Motoria presta el servicio solo con el cobro confirmado |
| Liquidaciones y conciliación con aliados | OmniaBrain | Motoria aporta los eventos atribuibles |
| Prima de la póliza colectiva (Motoria tomador) | OmniaBrain (cuentas por pagar) | Motoria genera el evento de activación |
| Reclamos de garantía | OmniaBrain (ticket) | Motoria muestra el caso y su línea de tiempo |

Ningún dato administrativo se mantiene en los dos lados a la vez. Cada sistema guarda solo la referencia al registro del otro.

## D2. Contratos

Tipos de contrato en OmniaBrain:
- **suscripción de agencia** (planes mensuales);
- **convenio con aseguradora o proveedor de garantías**, con sus reglas de remuneración;
- **convenio con banco**;
- **convenio con taller aliado** (tarifa por revisión);
- **convenio con notaría**;
- **póliza colectiva** de la garantía incluida.

Motoria recibe del contrato solo lo que necesita para operar:
- estado: `ACTIVE`, `SUSPENDED` o `ENDED`;
- plan;
- límites (por ejemplo, el número de anuncios);
- vigencia.

Con eso aplica los derechos. Una agencia suspendida por falta de pago no publica anuncios nuevos, pero sus anuncios vigentes siguen visibles hasta el fin del periodo pagado.

## D3. Cobro y facturación de servicios únicos

Rigen las reglas de `add-cobros-motoria`: cobro antes del servicio, y reembolso si el servicio no se presta.

- El puerto de pagos existente recibe un adaptador de OmniaBrain.
- Motoria pide el cargo (servicio, monto, cliente) y redirige al enlace de pago de OmniaBrain.
- El servicio arranca cuando llega el webhook firmado de «pagado».
- OmniaBrain emite el comprobante electrónico de cada cobro y la nota de crédito de cada reembolso. Motoria guarda la clave del comprobante y muestra el enlace.

## D4. Facturación mensual por contrato

- OmniaBrain factura cada mes el cargo fijo del plan.
- Motoria envía los **eventos de uso facturable**:
  - verificaciones de agencias facturadas aparte;
  - destacados;
  - contactos calificados por convenio.
- Cada evento lleva una clave de idempotencia y la referencia del contrato.
- Al cierre del mes, OmniaBrain arma la factura. Motoria puede consultar el detalle para mostrarlo en el panel de la agencia.

## D5. Liquidaciones con aliados

- Motoria envía a OmniaBrain cada evento atribuible a una solicitud `MOT-XXXXX` dentro de la ventana:
  - contacto;
  - cotización;
  - emisión;
  - activación;
  - desembolso;
  - renovación.
- OmniaBrain aplica las reglas del convenio, descuenta los anticipos, factura al aliado y concilia mensualmente con el reporte del aliado. Las diferencias se resuelven en OmniaBrain.
- Motoria solo marca el evento como conciliado cuando OmniaBrain lo confirma.

## D6. Reclamos

Se trasladan aquí desde el diseño D10 de `add-respaldo-aliados`. Cada caso `MOT-A-XXXXX` abre un ticket. Los cambios de estado vuelven firmados y Motoria los valida contra la máquina de estados del caso.

## D7. Integración técnica

- **Salida:**
  - bandeja de salida (outbox) transaccional en Motoria;
  - cada evento lleva id, tipo, versión, clave de idempotencia y fecha;
  - se firma con HMAC y se reintenta con espera creciente.
- **Entrada:**
  - un endpoint de webhooks verifica la firma y la ventana de tiempo;
  - un registro de idempotencia evita procesar dos veces el mismo evento;
  - un estado inválido se rechaza y queda en la bitácora.
- **Conciliación diaria:** Motoria compara sus eventos enviados con los confirmados y alerta las diferencias en el backoffice.
- **Credenciales y secretos:** solo por variables de entorno o el gestor de secretos.
- **Formato:** lo define la documentación de integración de OmniaBrain (pendiente). Hasta tenerla, el adaptador manual registra los eventos para carga manual y permite marcar a mano los cobros confirmados.

## D8. Datos personales

A OmniaBrain solo viaja lo necesario para facturar, cobrar u operar el caso: nombre, identificación fiscal, correo, montos y referencias. Los informes completos y las fotos se quedan en Motoria; si un caso los necesita, se comparten por enlace temporal. Cada envío queda en la bitácora (Ley 8968).

## D9. Cotización de seguros con Broker Nexus (2026-12-21)

Broker Nexus es el broker de OmniaBrain. Las cotizaciones de seguro en línea de `add-respaldo-aliados` D14 viajan por la misma bandeja de salida firmada:

- **Salida:**
  - `insurance.quote.requested`: código de la cotización, vehículo, titular (datos mínimos con consentimiento), coberturas, deducible, versión del consentimiento y corredor que asesora. Clave de idempotencia `insurance-quote:{id}:requested`.
  - `insurance.quote.chosen`: opción elegida, aseguradora, prima y código de la solicitud al corredor. Clave `insurance-quote:{id}:chosen`.
- **Entrada (webhook firmado):**
  - `insurance.quote.ready`: opciones por aseguradora (prima anual y mensual, moneda, coberturas, deducibles, vigencia, condiciones). Pasa la cotización a `QUOTED`.
  - `insurance.quote.failed`: motivo. Pasa la cotización a `FAILED` y el portal ofrece el contacto.
- **Ruta provisional** `motoria.omniabrain.http.path.insurance-quotes` (`/broker-nexus/quotes`) para los tipos `insurance.quote.*`.
- **Formato provisional.** El esquema de los eventos y la lista de aseguradoras se confirman con la documentación de Broker Nexus; hasta entonces el adaptador de cotización por defecto es `manual`.

## Riesgos

- **Dependencia operativa.** Si OmniaBrain no responde, Motoria no cobra en línea. La bandeja de salida y el adaptador manual evitan perder eventos, y el sitio muestra «pago temporalmente no disponible» en lugar de prestar el servicio sin cobro.
- **Doble registro.** Lo evita el reparto de D1 y la conciliación diaria.
