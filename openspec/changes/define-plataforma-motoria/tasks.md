# Tasks

Change de definición (F0): no lleva código. Marcas: (A) agente, (B) puerta del dueño, (C) calendario no acelerable. Una marca [x] significa "escrito", nunca "compilado ni probado". Las puertas siguen la fase del roadmap (design D6) y las preguntas abiertas (design D7).

## F0. Especificación base

- [x] 0.1 (A) `openspec/config.yaml` con contexto, normativa y reglas de redacción.
- [x] 0.2 (A) proposal.md con decisiones del dueño del 2026-11-21 y límites.
- [x] 0.3 (A) design.md: posicionamiento, ingresos, fuentes y riesgo, arquitectura, eventos, flujo, roadmap y preguntas abiertas.
- [x] 0.4 (A) Specs de las nueve capacidades: `vehiculo-registro`, `publicacion-anuncios`, `inspeccion-ia`, `red-aliados`, `comparador-ia`, `cotizacion-seguros`, `traspaso-notarial`, `precalificacion-credito`, `identidad-cumplimiento`.
- [x] 0.5 (B) Revisar y aprobar el alcance y el roadmap. Aprobado por el dueño el 2026-11-21 al ordenar F1.
- [ ] 0.6 (A) Actualizar `MOTORIA_MASTER_PROMPT.md` para remitir al OpenSpec como fuente de alcance y agregar los módulos `insurance` y `notary`. Parcial: ya remite a `openspec/` y declara Keycloak y Apache APISIX; faltan los módulos `insurance` y `notary`, que se agregan con F4 y F5.
- [ ] 0.7 (A) Archivar este change para mover las specs a `openspec/specs/` (depende de 0.5).
- [x] 0.8 (A) Investigación de las preguntas abiertas en fuentes públicas (design D8).

## F1. MVP placa y publicación (módulos `user`, `vehicle`, `listing`, `media`, `ai`)

- [ ] 1.1 (B) Elegir el proveedor de verificación de identidad con prueba de vida.
- [ ] 1.2 (B) Inscribir la base de datos ante PRODHAB (C: plazo de la autoridad).
- [ ] 1.3 (B) Criterio de abogado: si la compraventa de vehículos usados obliga a inscribirse ante SUGEF por la Ley 7786, artículo 15 bis, con el texto vigente y el estado del expediente 25.129 (D7.4, D8.4).
- [ ] 1.4 (B) Definir la fuente de listas restrictivas y nombrar al oficial de cumplimiento (D7.8; depende de 1.3).
- [x] 1.5 (A) Redactar el change `add-mvp-placa-publicacion` (proposal, design, tasks y specs). Implementado en la rama `feat/f1-mvp-placa-publicacion` tras aprobarse 0.5.

## F2. Inspección IA, certificación y aliados (módulos `inspection`, `certification`, `partner`, `ai`)

- [ ] 2.1 (B) Contratos con 3 a 5 aliados piloto. Sigue abierta como puerta 0.1 de `add-inspeccion-ia-certificacion`.
- [ ] 2.2 (B) Conjunto dorado de fotos etiquetadas (daños, odómetro, VIN) para medir el peritaje (C: recolección). Sigue abierta como puerta 0.2 de `add-inspeccion-ia-certificacion`.
- [ ] 2.3 (B) Consultar al operador de RTV vigente si registra y comparte por convenio el kilometraje de cada revisión (D7.3; prioridad baja por la disputa del operador, ver D8.3). Sigue abierta como puerta 0.8 de `add-inspeccion-ia-certificacion`.
- [x] 2.4 (A) Redactar el change `add-inspeccion-ia-certificacion` (proposal, design, tasks y specs). Implementado primero en la rama `feat/f2-inspeccion-certificacion` sobre F1 y llevado a `feat/inspeccion-certificacion` sobre master `b1d915e` (2026-12-04), con peritaje por un modelo de visión local en lugar de un proveedor externo (design D4 y D13 del change).

## F3. Comparador y precio justo (módulo `ai`)

- [ ] 3.1 (B) Fuente inicial de precios de mercado con permiso de uso, para el arranque en frío. Sigue abierta como puerta 0.2 de `add-comparador-precio`; mientras tanto el arranque en frío usa precios de referencia cargados por el `ADMIN` (decisión del dueño del 2026-12-05).
- [x] 3.2 (A) Redactar el change `add-comparador-precio` (proposal, design, tasks y specs) e implementarlo en la rama `feat/comparador-precio` sobre master `fea8805` (2026-12-05): comparables, precio justo con confianza, comparativo de 2 a 4, asistente híbrido y trazabilidad en `ai_inference`, migración V40.

## F4. Seguros vía NEXUS (módulo `insurance`)

- [ ] 4.1 (B) Contrato y API de NEXUS Broker para cotización multiaseguradora y comisiones (D7.5).

## F5. Traspaso notarial digital (módulo `notary`)

Avance del 2026-12-12: la parte F5a, los cobros de las tarifas propias de Motoria antes de prestar los servicios con costo, está escrita y probada en `add-cobros-motoria` (módulo `payment`, V60). La custodia del precio de venta sigue detrás de 5.3 y D7.4.

- [ ] 5.1 (B) Validación legal del traspaso electrónico: confirmar que el traspaso de vehículos no está entre las excepciones de la Ventanilla Digital y los requisitos de la Dirección Nacional de Notariado (D7.2, D8.2).
- [ ] 5.2 (B) Convenios con notarios aliados.
- [ ] 5.3 (B) Entidad financiera para la custodia del precio de venta (D7.7; depende de 1.3).
- [ ] 5.4 (B) Definir si la prenda del crédito se inscribe en el mismo acto del traspaso (D7.6; depende de 6.1).

## F6. Precalificación de crédito (módulo `financing`)

- [ ] 6.1 (B) Convenios con 1 a 2 bancos.

## F7. Convenios de datos oficiales (módulos `vehicle`, `inspection`)

- [ ] 7.1 (B) Consultar al Registro Nacional si existe un servicio web o convenio para consultar vehículos por placa, con su costo (D7.1; mientras tanto, vía documento).
- [ ] 7.2 (B) Convenios de marchamo, RTV y COSEVI.

## F8. API de datos y México

- [ ] 8.1 (B) Decisión de expansión a México y modelo de precios de la API de datos.
