# Diseño: módulo de notarios

## Marco legal (no se inventan reglas)
- **Escritura pública.** El traspaso de un vehículo se otorga por escritura pública ante notario y se inscribe en el Registro Nacional. Motoria no es una notaría: coordina, guarda evidencia y cobra por cuenta del notario.
- **Ley 8454 (Certificados, firmas digitales y documentos electrónicos).** El código de un solo uso **no es una firma digital** ni una firma de la escritura. Solo prueba que la parte aceptó una versión concreta del **borrador**. Todo texto donde se pide el código dice «Aceptar el borrador no es firmar la escritura».
- **Firma.** Por defecto es presencial ante la notaría, en una cita agendada. La firma remota con GAUDI Móvil del BCCR solo se habilitará cuando exista convenio con el BCCR y la Dirección Nacional de Notariado (DNN) confirme qué actos pueden firmarse digitalmente a distancia. No se implementa ni se supone la API del BCCR.
- **Arancel.** Honorarios por el **arancel de referencia** del Colegio de Abogados y Abogadas (Decreto Ejecutivo 41457-JP, art. 74 y 82, reformado por el 43704-JP-MEIC, La Gaceta 199 del 19-10-2022): base = mayor entre valor fiscal y precio real; 2 % hasta ₡11 000 000, 1,5 % hasta ₡16 500 000, 1,25 % hasta ₡33 000 000 y 1 % sobre el exceso; mínimo de referencia ₡60 500; más IVA 13 %. Es una referencia: el notario puede ajustar por expediente con un motivo que ven las partes.
- **Impuesto de traspaso** 2,5 % y **Registro y timbres**: estimaciones configurables, pendientes de confirmar con Hacienda y el Registro.
- **Ley 8968 (protección de datos).** La cédula completa y el contacto de una parte solo los ve el notario con el consentimiento vigente de esa parte; los demás ven la cédula enmascarada. Retención configurable (10 años por defecto) y purga de documentos y evidencias al vencer.

Fuentes:
- Arancel del Colegio de Abogados: https://www.abogados.or.cr/normativaCAB/arancel2019.pdf
- Reforma 43704-JP-MEIC, La Gaceta 199 del 19-10-2022: https://www.imprentanacional.go.cr/pub/2022/10/19/COMP_19_10_2022.html

## D1. Expediente sobre la solicitud de traspaso
Se extiende `notary.transfer_request` (no se duplica): número de expediente, precio pactado, valor fiscal, ajuste de honorarios con motivo, pago de gastos, factura, firma, Registro y retención. `CaseStage.of(status, feesPaid)` deriva la etapa. Transiciones nuevas:
`NOTARY_ASSIGNED|DOCUMENTS_PENDING → DRAFTING → PARTIES_REVIEW → FEES_PENDING → (pagado) SCHEDULED → SIGNED → PRESENTED ⇄ DEFECTIVE → REGISTERED`. Los movimientos antiguos del notario siguen válidos. Precio y borrador se bloquean al pagar los gastos.

## D2. Código de aceptación
6 dígitos con `SecureRandom`, guardado como HMAC-SHA256 (`challengeId:code`), comparación en tiempo constante; vence en 10 min; 5 intentos; hasta 4 envíos espaciados 45 s; máximo 3 desafíos por hora y parte. Los intentos fallidos se guardan en una transacción propia (cuentan aunque la petición falle). El código nunca se registra en logs; en el demo, `MOTORIA_OTP_DEV_ECHO=true` lo muestra en el log solo con el perfil `demo`. SMS y WhatsApp quedan detrás de `OneTimeCodePort` sin proveedor (pendiente); el correo usa el mailer.
Evidencia de cada aceptación: SHA-256 del PDF de la versión, versión, fecha/hora, canal, destino enmascarado, IP y user-agent. Enviar una versión nueva invalida las aceptaciones y cierra los códigos abiertos.

## D3. Documentos
Medios `NOTARY_DOCUMENT` en el bucket privado; la lista requerida es configurable (`motoria.notary.case.required-documents`). Se abre con URL prefirmada de pocos minutos y cada apertura queda en la bitácora. El cifrado en reposo depende de la configuración SSE del bucket.

## D4–D6. Plantillas, borrador y PDF
Plantillas globales (backoffice) o propias del notario con variables `{{vendedor.nombre}}`, etc. Markdown restringido (títulos, puntos, negrita, cursiva); se rechaza HTML y variables desconocidas. Cada versión es inmutable (trigger que impide UPDATE), tiene diferencia palabra a palabra con la anterior y un PDF (PDFBox) con encabezado y marca de agua «BORRADOR – NO ES LA ESCRITURA», pie con la advertencia y su SHA-256. La plantilla de demostración es un texto genérico escrito para Motoria y **debe validarla un notario**.

## D7. Gastos con una sola fórmula
`TransferCostPort` lo implementa `FinancingTransferCostAdapter` sobre la tarifa versionada de add-comparador-credito (`financing.transfer_tariff`, editable en el backoffice). El módulo de notarios solo guarda el ajuste por expediente. Pagador configurable (comprador por defecto, vendedor o mitad cada uno). El cobro en línea usa el módulo de pagos (`NOTARY_FEES`) cuando ambas partes aceptaron; el notario puede registrar un pago fuera de Motoria y el número de factura.

## D8. Firma digital preparada
`DigitalSignaturePort` con implementación `Disabled` (por defecto) y `Fake` (solo pruebas), elegida por `motoria.notary.digital-signature.enabled/provider`. El endpoint responde `CASE_DIGITAL_SIGNATURE_DISABLED`.

## D9. Registro Nacional
Número de presentación, defectos con fecha y corrección (nueva presentación) e inscripción; cada cambio notifica a las partes (`NOTARY_CASE`).

## D10. Acceso y bitácora
`CaseAccess` responde 404 a quien no es el notario asignado, una parte o el backoffice (sin revelar existencia). `case_event` es inalterable (trigger) y guarda actor, rol, acción y detalle sin datos sensibles; las partes solo ven su actividad.

## D11. Backoffice
Detalle del expediente y bitácora, reasignación desde «Traspasos» (invalida aceptaciones y deja constancia) y plantillas globales. El arancel se edita en la tarifa de traspaso de financing.
