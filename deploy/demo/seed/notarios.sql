-- add-modulo-notarios: notaria FICTICIA y expediente TR-2026-0142 del Outlander DEMO001 (datos de demostracion).
-- Vendedor: vendedor@motoria.demo; comprador: comprador@motoria.demo; notaria: notario@motoria.demo (Demo2026!).
-- Etapa: aceptacion de las partes, borrador v3 enviado, el vendedor ya acepto y el comprador pidio un cambio.
-- Los PDF de los borradores se generan al abrirlos: el render es determinista y se verifica contra su SHA-256.
-- La plantilla es un texto generico de Motoria: debe validarla un notario antes de usarse en una escritura real.

INSERT INTO usr.user_profile (id, full_name, phone, email, country_code, identity_level, created_at, created_by, updated_at, updated_by)
VALUES ('11111111-1111-4111-8111-000000000020', 'Lic. Notaria de ejemplo', '+50622220000', 'notario@motoria.demo', 'CR', 'LEVEL_2', now(), 'demo-seed', now(), 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.notary_application (id, user_id, country_code, status, full_name, id_type, id_number_last4, professional_email,
    professional_phone, bar_card_number, bar_admission_date, bar_standing_declared, bar_standing_certificate_date, bar_standing_valid_until,
    dnn_notary_code, dnn_enabled_since, dnn_certificate_expires_on, dnn_no_suspension_declared, office_name, office_province, office_canton,
    office_district, office_address, office_phone, service_modalities, coverage_provinces, policy_insurer, policy_number, policy_amount,
    policy_currency, policy_valid_from, policy_valid_until, data_consent_version, data_consent_at, terms_version, terms_accepted_at,
    bar_verified_by, bar_verified_at, dnn_verified_by, dnn_verified_at, policy_verified_by, policy_verified_at, earliest_expiry_on,
    created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000001', '11111111-1111-4111-8111-000000000020', 'CR', 'ACTIVE', 'Lic. Notaria de ejemplo',
    'NATIONAL_ID', '0000', 'notario@motoria.demo', '+50622220000', '00000', DATE '2010-03-01', true, current_date - 30, current_date + 335,
    'DEMO-0000', DATE '2011-01-15', current_date + 700, true, 'Notaría de ejemplo', 'SAN_JOSE', 'Montes de Oca', 'San Pedro',
    'Dirección ficticia de demostración', '+50622220000', '["OFFICE","MOTORIA_POINT"]', '["SAN_JOSE","HEREDIA","CARTAGO","ALAJUELA"]',
    'Aseguradora de ejemplo', 'POL-DEMO-0001', 50000000, 'CRC', current_date - 60, current_date + 305, '2026-11', now(), '2026-11', now(),
    'demo-seed', now(), 'demo-seed', now(), 'demo-seed', now(), current_date + 305, now(), 'demo-seed', now(), 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO appointment.safe_point (id, country_code, name, province, canton, address, opening_hours, active, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000002', 'CR', 'Punto Seguro Motoria San Pedro (demo)', 'SAN_JOSE', 'Montes de Oca',
    'Dirección ficticia de demostración',
    '["MONDAY 08:00 18:00","TUESDAY 08:00 18:00","WEDNESDAY 08:00 18:00","THURSDAY 08:00 18:00","FRIDAY 08:00 18:00","SATURDAY 08:00 14:00"]',
    true, now(), 'demo-seed', now(), 'demo-seed')
ON CONFLICT (id) DO NOTHING;

-- Un punto seguro sin horario no ofrece ninguna hora: con '[]' (como se sembraba antes) nadie podía agendar una cita
-- en el demo. Las demos ya levantadas reciben el horario aquí; un horario puesto desde el backoffice no se toca.
UPDATE appointment.safe_point
SET opening_hours = '["MONDAY 08:00 18:00","TUESDAY 08:00 18:00","WEDNESDAY 08:00 18:00","THURSDAY 08:00 18:00","FRIDAY 08:00 18:00","SATURDAY 08:00 14:00"]',
    updated_at = now()
WHERE id = '7a0e0000-0000-4000-8000-000000000002' AND opening_hours = '[]'::jsonb;

INSERT INTO appointment.appointment (id, listing_id, vehicle_id, seller_id, buyer_id, safe_point_id, starts_at, ends_at, status,
    confirmed_at, confirmed_by, status_changed_at, status_changed_by, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000003', '2e1f106a-6a8e-5a3c-9b8a-06e1b51f60dd', 'b46229d7-8538-5e1d-adf5-68f9b9ad560b',
    '11111111-1111-4111-8111-000000000001', '11111111-1111-4111-8111-000000000002', '7a0e0000-0000-4000-8000-000000000002',
    now() - interval '6 days', now() - interval '6 days' + interval '45 minutes', 'COMPLETED', now() - interval '7 days',
    '11111111-1111-4111-8111-000000000001', now() - interval '6 days', 'demo-seed', now() - interval '8 days', 'demo-seed', now(), 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.transfer_request (id, country_code, listing_id, vehicle_id, appointment_id, seller_id, buyer_id, requested_by_party,
    status, cost_payer, listing_price, listing_currency, notary_application_id, notary_user_id, assigned_at, assigned_by,
    buyer_consent_version, buyer_consent_at, seller_consent_version, seller_consent_at, status_changed_at, status_changed_by,
    case_number, agreed_price, fiscal_value, signing_mode, review_version, review_sent_at, retention_until,
    created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000004', 'CR', '2e1f106a-6a8e-5a3c-9b8a-06e1b51f60dd', 'b46229d7-8538-5e1d-adf5-68f9b9ad560b', '7a0e0000-0000-4000-8000-000000000003',
    '11111111-1111-4111-8111-000000000001', '11111111-1111-4111-8111-000000000002', 'BUYER', 'PARTIES_REVIEW', 'BUYER', 14900000, 'CRC',
    '7a0e0000-0000-4000-8000-000000000001', '11111111-1111-4111-8111-000000000020', now() - interval '4 days', 'backoffice@motoria.demo',
    '2026-12', now() - interval '5 days', '2026-12', now() - interval '5 days', now() - interval '1 day', '11111111-1111-4111-8111-000000000020',
    'TR-2026-0142', 18500000, 16900000, 'IN_PERSON', 3, now() - interval '1 day', NULL,
    now() - interval '5 days', 'demo-seed', now(), 'demo-seed')
ON CONFLICT (id) DO NOTHING;

DO $$ BEGIN PERFORM setval('notary.transfer_case_seq', greatest(142, (SELECT last_value FROM notary.transfer_case_seq))); END $$;

INSERT INTO notary.deed_template (id, country_code, name, description, body, owner_user_id, active, revision, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000005', 'CR', 'Traspaso de vehículo (demostración)',
    'Texto genérico de Motoria para el demo. Debe validarlo un notario antes de usarlo en una escritura real.',
    '# ESCRITURA NÚMERO ___: TRASPASO DE VEHÍCULO

Ante mí, **{{notaria.nombre}}**, notaria pública con oficina en {{notaria.oficina}}, {{notaria.provincia}}, comparecen: **{{vendedor.nombre}}**, mayor, {{vendedor.tipo_identificacion}} {{vendedor.cedula}}, en adelante «el vendedor»; y **{{comprador.nombre}}**, mayor, {{comprador.tipo_identificacion}} {{comprador.cedula}}, en adelante «el comprador»; y DICEN:

PRIMERO: Que el vendedor es dueño del vehículo placa **{{vehiculo.placa}}**, marca {{vehiculo.marca}}, estilo {{vehiculo.estilo}}, año {{vehiculo.anio}}, color {{vehiculo.color}}, número de identificación vehicular (VIN) {{vehiculo.vin}}, inscrito en el Registro Nacional.

SEGUNDO: Que lo vende al comprador por la suma de **{{precio.letras}}** ({{precio.numero}}), que el vendedor declara recibidos {{forma_de_pago}}. Valor fiscal: {{valor_fiscal.numero}}.

TERCERO: Que el vehículo se traspasa libre de gravámenes y anotaciones, con el marchamo al día, y que las multas pendientes, si las hubiera, se pagan antes de la firma.

CUARTO: Que los gastos de esta escritura, el impuesto de traspaso y los derechos de registro los paga la parte que se indica en el expediente {{expediente.numero}}.

Es todo. Leído lo anterior a los comparecientes, lo aprueban y firmamos en {{notaria.provincia}}, el {{fecha}}.

*Plantilla de demostración de Motoria: texto genérico que debe validar un notario antes de usarse en una escritura real.*
', NULL, true, 1, now(), 'demo-seed', now(), 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.deed_draft (id, transfer_id, version, body, template_id, change_note, pdf_key, pdf_sha256, pdf_size, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000011', '7a0e0000-0000-4000-8000-000000000004', 1, '# ESCRITURA NÚMERO ___: TRASPASO DE VEHÍCULO

Ante mí, **Lic. Notaria de ejemplo**, notaria pública con oficina en Notaría de ejemplo, San Pedro de Montes de Oca, San José, comparecen: **Vendedor Demo**, mayor, cédula 1-0000-0001, en adelante «el vendedor»; y **Ana Comprador**, mayor, cédula 2-0000-0002, en adelante «el comprador»; y DICEN:

PRIMERO: Que el vendedor es dueño del vehículo placa **DEMO001**, marca Mitsubishi, estilo Outlander GT, año 2016, color gris, número de identificación vehicular (VIN) 9ZZDEM001TL000001, inscrito en el Registro Nacional.

SEGUNDO: Que lo vende al comprador por la suma de **DIECIOCHO MILLONES QUINIENTOS MIL COLONES** (₡18 500 000), que el vendedor declara recibidos en efectivo. Valor fiscal: ₡16 900 000.

TERCERO: Que el vehículo se traspasa libre de gravámenes y anotaciones, con el marchamo al día, y que las multas pendientes, si las hubiera, se pagan antes de la firma.

CUARTO: Que los gastos de esta escritura, el impuesto de traspaso y los derechos de registro los paga la parte que se indica en el expediente TR-2026-0142.

Es todo. Leído lo anterior a los comparecientes, lo aprueban y firmamos en San José, el [fecha de la firma].

*Plantilla de demostración de Motoria: texto genérico que debe validar un notario antes de usarse en una escritura real.*
', '7a0e0000-0000-4000-8000-000000000005', NULL,
    'generated/notary-drafts/7a0e0000-0000-4000-8000-000000000004/v1.pdf', 'c32eb2c9158bbafd73e0841030c21d35987a8524e1f1d78d38e65f2c4b169fa1', 4543, now() - interval '3 days' - interval '2 hours', '11111111-1111-4111-8111-000000000020',
    now() - interval '3 days' - interval '2 hours', '11111111-1111-4111-8111-000000000020')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.deed_draft (id, transfer_id, version, body, template_id, change_note, pdf_key, pdf_sha256, pdf_size, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000012', '7a0e0000-0000-4000-8000-000000000004', 2, '# ESCRITURA NÚMERO ___: TRASPASO DE VEHÍCULO

Ante mí, **Lic. Notaria de ejemplo**, notaria pública con oficina en Notaría de ejemplo, San Pedro de Montes de Oca, San José, comparecen: **Vendedor Demo**, mayor, cédula 1-0000-0001, en adelante «el vendedor»; y **Ana Comprador**, mayor, cédula 2-0000-0002, en adelante «el comprador»; y DICEN:

PRIMERO: Que el vendedor es dueño del vehículo placa **DEMO001**, marca Mitsubishi, estilo Outlander GT, año 2016, color gris, número de identificación vehicular (VIN) 9ZZDEM001TL000001, inscrito en el Registro Nacional.

SEGUNDO: Que lo vende al comprador por la suma de **DIECIOCHO MILLONES QUINIENTOS MIL COLONES** (₡18 500 000), que el vendedor declara recibidos en efectivo. Valor fiscal: ₡16 900 000.

TERCERO: Que el vehículo se traspasa libre de gravámenes y anotaciones, con el marchamo al día, y que las multas pendientes, si las hubiera, se pagan antes de la firma. El vendedor entrega el vehículo con sus dos llaves y el manual.

CUARTO: Que los gastos de esta escritura, el impuesto de traspaso y los derechos de registro los paga la parte que se indica en el expediente TR-2026-0142.

Es todo. Leído lo anterior a los comparecientes, lo aprueban y firmamos en San José, el [fecha de la firma].

*Plantilla de demostración de Motoria: texto genérico que debe validar un notario antes de usarse en una escritura real.*
', '7a0e0000-0000-4000-8000-000000000005', 'Se agrega la entrega de las dos llaves y el manual (cláusula 3)',
    'generated/notary-drafts/7a0e0000-0000-4000-8000-000000000004/v2.pdf', '31ed85dc7e7bc85396385045c05386f86b90416c2cf9828b88ac5b5a4d18974f', 4664, now() - interval '2 days' - interval '2 hours', '11111111-1111-4111-8111-000000000020',
    now() - interval '2 days' - interval '2 hours', '11111111-1111-4111-8111-000000000020')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.deed_draft (id, transfer_id, version, body, template_id, change_note, pdf_key, pdf_sha256, pdf_size, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000013', '7a0e0000-0000-4000-8000-000000000004', 3, '# ESCRITURA NÚMERO ___: TRASPASO DE VEHÍCULO

Ante mí, **Lic. Notaria de ejemplo**, notaria pública con oficina en Notaría de ejemplo, San Pedro de Montes de Oca, San José, comparecen: **Vendedor Demo**, mayor, cédula 1-0000-0001, en adelante «el vendedor»; y **Ana Comprador**, mayor, cédula 2-0000-0002, en adelante «el comprador»; y DICEN:

PRIMERO: Que el vendedor es dueño del vehículo placa **DEMO001**, marca Mitsubishi, estilo Outlander GT, año 2016, color gris, número de identificación vehicular (VIN) 9ZZDEM001TL000001, inscrito en el Registro Nacional.

SEGUNDO: Que lo vende al comprador por la suma de **DIECIOCHO MILLONES QUINIENTOS MIL COLONES** (₡18 500 000), que el vendedor declara recibidos mediante depósito en garantía administrado por Motoria. Valor fiscal: ₡16 900 000.

TERCERO: Que el vehículo se traspasa libre de gravámenes y anotaciones, con el marchamo al día, y que las multas pendientes, si las hubiera, se pagan antes de la firma. El vendedor entrega el vehículo con sus dos llaves y el manual.

CUARTO: Que los gastos de esta escritura, el impuesto de traspaso y los derechos de registro los paga la parte que se indica en el expediente TR-2026-0142.

Es todo. Leído lo anterior a los comparecientes, lo aprueban y firmamos en San José, el [fecha de la firma].

*Plantilla de demostración de Motoria: texto genérico que debe validar un notario antes de usarse en una escritura real.*
', '7a0e0000-0000-4000-8000-000000000005', 'cambió la forma de pago del precio (cláusula 2)',
    'generated/notary-drafts/7a0e0000-0000-4000-8000-000000000004/v3.pdf', '01119f51a5bdb3514477b44bb1d2022cb269423ef69e0b9ed59e6ea8ce2b1286', 4732, now() - interval '1 days' - interval '2 hours', '11111111-1111-4111-8111-000000000020',
    now() - interval '1 days' - interval '2 hours', '11111111-1111-4111-8111-000000000020')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.draft_acceptance (id, transfer_id, draft_version, party, user_id, pdf_sha256, channel, masked_destination, ip_address,
    user_agent, accepted_at, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000021', '7a0e0000-0000-4000-8000-000000000004', 3, 'SELLER', '11111111-1111-4111-8111-000000000001', '01119f51a5bdb3514477b44bb1d2022cb269423ef69e0b9ed59e6ea8ce2b1286', 'SMS',
    '••• ••• 0000', '203.0.113.10', 'Demo/1.0 (telefono)', now() - interval '20 hours', now() - interval '20 hours', 'demo-seed',
    now() - interval '20 hours', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.draft_change_request (id, transfer_id, draft_version, party, user_id, comment, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000031', '7a0e0000-0000-4000-8000-000000000004', 3, 'BUYER', '11111111-1111-4111-8111-000000000002',
    'En la cláusula 2, ¿puede indicar que el depósito se libera al vendedor el día de la firma?', now() - interval '3 hours', 'demo-seed',
    now() - interval '3 hours', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.transfer_check (id, transfer_id, kind, status, source, detail, checked_by, checked_at, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000041', '7a0e0000-0000-4000-8000-000000000004', 'SELLER_IDENTITY', 'OK', 'MANUAL', 'Identidad verificada en Motoria', 'notario@motoria.demo', now() - interval '2 days',
    now() - interval '2 days', 'demo-seed', now() - interval '2 days', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.transfer_check (id, transfer_id, kind, status, source, detail, checked_by, checked_at, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000042', '7a0e0000-0000-4000-8000-000000000004', 'BUYER_IDENTITY', 'OK', 'MANUAL', 'Cédula cotejada por la notaría', 'notario@motoria.demo', now() - interval '2 days',
    now() - interval '2 days', 'demo-seed', now() - interval '2 days', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.transfer_check (id, transfer_id, kind, status, source, detail, checked_by, checked_at, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000043', '7a0e0000-0000-4000-8000-000000000004', 'LIENS', 'OK', 'MANUAL', 'Sin gravámenes · Registro Nacional', 'notario@motoria.demo', now() - interval '2 days',
    now() - interval '2 days', 'demo-seed', now() - interval '2 days', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.transfer_check (id, transfer_id, kind, status, source, detail, checked_by, checked_at, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000044', '7a0e0000-0000-4000-8000-000000000004', 'MARCHAMO', 'OK', 'MANUAL', 'Marchamo 2026 al día', 'notario@motoria.demo', now() - interval '2 days',
    now() - interval '2 days', 'demo-seed', now() - interval '2 days', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.transfer_check (id, transfer_id, kind, status, source, detail, checked_by, checked_at, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000045', '7a0e0000-0000-4000-8000-000000000004', 'FINES', 'WARNING', 'MANUAL', 'Multa pendiente ₡52 000 · debe pagarse antes de firmar', 'notario@motoria.demo', now() - interval '2 days',
    now() - interval '2 days', 'demo-seed', now() - interval '2 days', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.transfer_check (id, transfer_id, kind, status, source, detail, checked_by, checked_at, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000046', '7a0e0000-0000-4000-8000-000000000004', 'VIN', 'OK', 'MANUAL', 'VIN coincide · inspección Motoria', 'notario@motoria.demo', now() - interval '2 days',
    now() - interval '2 days', 'demo-seed', now() - interval '2 days', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.transfer_check (id, transfer_id, kind, status, source, detail, checked_by, checked_at, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000047', '7a0e0000-0000-4000-8000-000000000004', 'TIVE', 'OK', 'MANUAL', 'TIVE vigente · sin defectos graves', 'notario@motoria.demo', now() - interval '2 days',
    now() - interval '2 days', 'demo-seed', now() - interval '2 days', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.transfer_check (id, transfer_id, kind, status, source, detail, checked_by, checked_at, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000048', '7a0e0000-0000-4000-8000-000000000004', 'PRICE_PAYMENT', 'OK', 'MANUAL', 'Depósito confirmado', 'notario@motoria.demo', now() - interval '2 days',
    now() - interval '2 days', 'demo-seed', now() - interval '2 days', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.case_event (id, transfer_id, occurred_at, actor_id, actor_role, action, detail, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000501', '7a0e0000-0000-4000-8000-000000000004', now() - interval '4 days', 'backoffice@motoria.demo', 'MOTORIA', 'NOTARY_REASSIGNED', 'Notaría asignada',
    now() - interval '4 days', 'demo-seed', now() - interval '4 days', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.case_event (id, transfer_id, occurred_at, actor_id, actor_role, action, detail, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000502', '7a0e0000-0000-4000-8000-000000000004', now() - interval '3 days 2 hours', '11111111-1111-4111-8111-000000000020', 'NOTARY', 'DRAFT_VERSION_CREATED', 'Versión 1',
    now() - interval '3 days 2 hours', 'demo-seed', now() - interval '3 days 2 hours', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.case_event (id, transfer_id, occurred_at, actor_id, actor_role, action, detail, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000503', '7a0e0000-0000-4000-8000-000000000004', now() - interval '3 days 1 hour', '11111111-1111-4111-8111-000000000020', 'NOTARY', 'DRAFT_SENT', 'Versión 1',
    now() - interval '3 days 1 hour', 'demo-seed', now() - interval '3 days 1 hour', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.case_event (id, transfer_id, occurred_at, actor_id, actor_role, action, detail, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000504', '7a0e0000-0000-4000-8000-000000000004', now() - interval '2 days 2 hours', '11111111-1111-4111-8111-000000000020', 'NOTARY', 'DRAFT_VERSION_CREATED', 'Versión 2',
    now() - interval '2 days 2 hours', 'demo-seed', now() - interval '2 days 2 hours', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.case_event (id, transfer_id, occurred_at, actor_id, actor_role, action, detail, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000505', '7a0e0000-0000-4000-8000-000000000004', now() - interval '2 days', '11111111-1111-4111-8111-000000000020', 'NOTARY', 'CHECK_UPDATED', 'Verificaciones manuales',
    now() - interval '2 days', 'demo-seed', now() - interval '2 days', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.case_event (id, transfer_id, occurred_at, actor_id, actor_role, action, detail, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000506', '7a0e0000-0000-4000-8000-000000000004', now() - interval '1 day 2 hours', '11111111-1111-4111-8111-000000000020', 'NOTARY', 'DRAFT_VERSION_CREATED', 'Versión 3',
    now() - interval '1 day 2 hours', 'demo-seed', now() - interval '1 day 2 hours', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.case_event (id, transfer_id, occurred_at, actor_id, actor_role, action, detail, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000507', '7a0e0000-0000-4000-8000-000000000004', now() - interval '1 day', '11111111-1111-4111-8111-000000000020', 'NOTARY', 'DRAFT_SENT', 'Versión 3',
    now() - interval '1 day', 'demo-seed', now() - interval '1 day', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.case_event (id, transfer_id, occurred_at, actor_id, actor_role, action, detail, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000508', '7a0e0000-0000-4000-8000-000000000004', now() - interval '1 day', '11111111-1111-4111-8111-000000000020', 'NOTARY', 'ACCEPTANCES_INVALIDATED', 'Versión 3',
    now() - interval '1 day', 'demo-seed', now() - interval '1 day', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.case_event (id, transfer_id, occurred_at, actor_id, actor_role, action, detail, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000509', '7a0e0000-0000-4000-8000-000000000004', now() - interval '21 hours', '11111111-1111-4111-8111-000000000001', 'SELLER', 'CODE_SENT', 'SMS',
    now() - interval '21 hours', 'demo-seed', now() - interval '21 hours', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.case_event (id, transfer_id, occurred_at, actor_id, actor_role, action, detail, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000510', '7a0e0000-0000-4000-8000-000000000004', now() - interval '20 hours', '11111111-1111-4111-8111-000000000001', 'SELLER', 'DRAFT_ACCEPTED', 'Versión 3',
    now() - interval '20 hours', 'demo-seed', now() - interval '20 hours', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.case_event (id, transfer_id, occurred_at, actor_id, actor_role, action, detail, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000511', '7a0e0000-0000-4000-8000-000000000004', now() - interval '3 hours', '11111111-1111-4111-8111-000000000002', 'BUYER', 'CHANGE_REQUESTED', 'Versión 3',
    now() - interval '3 hours', 'demo-seed', now() - interval '3 hours', 'demo-seed')
ON CONFLICT (id) DO NOTHING;

-- add-tramite-notarial-externo: tramite EXTERNO de ejemplo TR-2026-0143 (vehiculo FICTICIO placa DEMO471 que no se
-- vendio por Motoria; lo abrio la notaria de ejemplo). El vendedor (s3@motoria.demo) ya entro al expediente y dio su
-- consentimiento; la compradora (persona ficticia) sigue invitada. Para probar la aceptacion de la invitacion en el
-- demo, entre con comprador@motoria.demo y abra /transfers/invite#demo-invitacion-tramite-externo-0143
-- (el token es solo de demostracion: de un enlace real Motoria guarda unicamente su SHA-256).
-- La identificacion de las partes se guarda cifrada con la llave de cada instalacion, que el seed no conoce: las filas
-- del demo llevan un cifrado de relleno y la notaria ve el numero enmascarado (los ultimos 4 digitos).
INSERT INTO notary.transfer_request (id, country_code, origin, external_plate, external_brand, external_model, external_year,
    seller_id, status, cost_payer, listing_price, listing_currency, notary_application_id, notary_user_id, assigned_at, assigned_by,
    seller_consent_version, seller_consent_at, status_changed_at, status_changed_by, case_number, signing_mode,
    created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000601', 'CR', 'EXTERNAL', 'DEMO471', 'Toyota', 'Corolla', 2018,
    '22222222-2222-4222-8222-000000000003', 'NOTARY_ASSIGNED', 'BUYER', 9800000, 'CRC',
    '7a0e0000-0000-4000-8000-000000000001', '11111111-1111-4111-8111-000000000020', now() - interval '2 days',
    '11111111-1111-4111-8111-000000000020', '2026-12', now() - interval '1 day', now() - interval '2 days',
    '11111111-1111-4111-8111-000000000020', 'TR-2026-0143', 'IN_PERSON',
    now() - interval '2 days', 'demo-seed', now(), 'demo-seed')
ON CONFLICT (id) DO NOTHING;

DO $$ BEGIN PERFORM setval('notary.transfer_case_seq', greatest(143, (SELECT last_value FROM notary.transfer_case_seq))); END $$;

INSERT INTO notary.transfer_party_invite (id, transfer_id, party, full_name, id_type, id_number_encrypted, id_number_hash,
    id_number_last4, email, phone, token_hash, expires_at, sends, last_sent_at, linked_user_id, linked_at, consent_version,
    created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000602', '7a0e0000-0000-4000-8000-000000000601', 'SELLER', 'Carlos Mora', 'NATIONAL_ID',
    'v1:ZGVtbw==', repeat('0', 64), '0003', 's3@motoria.demo', '+50688880000',
    encode(sha256('demo-invitacion-usada-tramite-externo-0143'::bytea), 'hex'), now() + interval '12 days', 1,
    now() - interval '2 days', '22222222-2222-4222-8222-000000000003', now() - interval '1 day', '2026-12',
    now() - interval '2 days', 'demo-seed', now(), 'demo-seed'),
   ('7a0e0000-0000-4000-8000-000000000603', '7a0e0000-0000-4000-8000-000000000601', 'BUYER', 'Elena Rojas (persona ficticia)', 'NATIONAL_ID',
    'v1:ZGVtbw==', repeat('1', 64), '0471', 'elena.ficticia@motoria.demo', '+50670000471',
    encode(sha256('demo-invitacion-tramite-externo-0143'::bytea), 'hex'), now() + interval '12 days', 1,
    now() - interval '2 days', NULL, NULL, NULL,
    now() - interval '2 days', 'demo-seed', now(), 'demo-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO notary.case_event (id, transfer_id, occurred_at, actor_id, actor_role, action, detail, created_at, created_by, updated_at, updated_by)
VALUES ('7a0e0000-0000-4000-8000-000000000611', '7a0e0000-0000-4000-8000-000000000601', now() - interval '2 days', '11111111-1111-4111-8111-000000000020', 'NOTARY', 'EXTERNAL_CASE_OPENED',
    'Vehículo fuera de Motoria, placa DEMO471. Datos declarados por la notaría, sin verificar.', now() - interval '2 days', 'demo-seed', now() - interval '2 days', 'demo-seed'),
   ('7a0e0000-0000-4000-8000-000000000612', '7a0e0000-0000-4000-8000-000000000601', now() - interval '2 days', '11111111-1111-4111-8111-000000000020', 'NOTARY', 'PARTY_INVITED',
    'Parte vendedora, por correo', now() - interval '2 days', 'demo-seed', now() - interval '2 days', 'demo-seed'),
   ('7a0e0000-0000-4000-8000-000000000613', '7a0e0000-0000-4000-8000-000000000601', now() - interval '2 days', '11111111-1111-4111-8111-000000000020', 'NOTARY', 'PARTY_INVITED',
    'Parte compradora, por correo', now() - interval '2 days', 'demo-seed', now() - interval '2 days', 'demo-seed'),
   ('7a0e0000-0000-4000-8000-000000000614', '7a0e0000-0000-4000-8000-000000000601', now() - interval '1 day', '22222222-2222-4222-8222-000000000003', 'SELLER', 'PARTY_LINKED',
    'Consentimiento versión 2026-12', now() - interval '1 day', 'demo-seed', now() - interval '1 day', 'demo-seed')
ON CONFLICT (id) DO NOTHING;
