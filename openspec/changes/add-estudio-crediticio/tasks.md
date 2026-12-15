# Tasks · add-estudio-crediticio

Migración **V63**. Base: `feat/catalogo-vehiculos`.

## 0. Puertas del dueño
- [ ] 0.1 (B) Convenios con los bancos: tasas, prima mínima, plazos, tope de endeudamiento, documentos que piden y comisión para Motoria (por expediente o por crédito formalizado).
- [ ] 0.2 (B) Criterio de abogado: Ley 7786 artículo 15 bis (inscripción ante SUGEF) y base legal del envío de ingresos al banco (Ley 8968); texto del consentimiento «Envío a entidades financieras».
- [ ] 0.3 (B) Tipo de cambio: definir la fuente (servicio web del BCCR) y mientras tanto mantener `MOTORIA_FINANCING_USD_CRC_RATE`.
- [ ] 0.4 (B) Si la prenda del crédito se inscribe en el mismo acto del traspaso (D7.6 de la plataforma).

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
