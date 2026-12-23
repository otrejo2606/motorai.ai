# Tareas

## 1. Backend
- [x] 1.1 Migración V99: estados, número de expediente, tablas de verificaciones, documentos, plantillas, borradores, aceptaciones, códigos, cambios pedidos, cobros y bitácora inalterable.
- [x] 1.2 Dominio: transiciones, código de un solo uso, Markdown restringido, diferencias, cantidades en letras.
- [x] 1.3 Servicios y REST del notario, de las partes, de plantillas y del backoffice.
- [x] 1.4 Gastos con `TransferCostPort` implementado en financing sobre la tarifa versionada (una sola fórmula).
- [x] 1.5 PDF del borrador con PDFBox, marca «BORRADOR» y SHA-256.
- [x] 1.6 `DigitalSignaturePort` deshabilitado y de prueba.
- [x] 1.7 Pruebas: transiciones, código (vence, intentos, reenvío, invalidación), huella, IDOR, roles y gastos (₡10 M → ₡200 000; ₡30 M → ₡471 250; ₡18,5 M → ₡327 500; ₡2 M → ₡60 500).

## 2. Frontend
- [x] 2.1 Bandeja del notario con filtros por etapa y vencimientos, agenda y honorarios.
- [x] 2.2 Expediente según el mockup aprobado.
- [x] 2.3 Revisión del borrador por las partes (móvil), con código de 6 dígitos.
- [x] 2.4 Plantillas del notario; backoffice: detalle, bitácora y plantillas globales.
- [x] 2.5 i18n es/en y pruebas vitest.

## 3. Demo
- [x] 3.1 Usuario `notario@motoria.demo` y notaría ficticia aprobada.
- [x] 3.2 Expediente TR-2026-0142 (Outlander DEMO001) en aceptación con borrador v3 y una aceptación.

## 4. Pendientes del dueño (no técnicos)
- [ ] 4.1 Convenio con el BCCR para GAUDI Móvil (firma digital remota).
- [ ] 4.2 Consulta a la DNN: qué actos notariales pueden firmarse digitalmente a distancia.
- [ ] 4.3 Validación de la plantilla de escritura de demostración por un notario.
- [ ] 4.4 Confirmar con Hacienda el impuesto de traspaso y con el Registro Nacional derechos y timbres.
- [ ] 4.5 Contratar proveedor de SMS y plantilla aprobada de WhatsApp para los códigos.
- [ ] 4.6 Confirmar el cifrado SSE del bucket privado en producción.

## 5. Seguimiento
- Trámite de un vehículo que no se vendió en Motoria: ver `add-tramite-notarial-externo` (2026-12-23). Incluye la revisión del aislamiento entre notarios de este módulo (`NotaryIsolationTest`) y la corrección de la bandeja del notario, que ahora exige inscripción vigente.
- Observado y no corregido: en un anuncio en dólares, el borrador escribe el precio de referencia como colones si no hay precio pactado (`DraftService.values`); el notario debe registrar el precio pactado en colones antes de generar el borrador.
