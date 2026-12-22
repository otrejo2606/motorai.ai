-- add-modulo-notarios: el expediente notarial del traspaso (borrador, aceptacion de las partes con OTP, gastos, firma
-- presencial y seguimiento en el Registro). Evoluciona notary.transfer_request (V14); no crea otra entidad de traspaso.
-- Marco legal (design D1): el traspaso se hace por escritura publica ante notario. La OTP solo deja constancia de que
-- una parte ACEPTO EL BORRADOR (no es firma: Ley 8454 solo da equivalencia a la firma digital certificada).
-- Sin FK entre esquemas: media_id, charge_id y los usuarios son ids de otros modulos validados por sus puertos.
-- Toda tabla nueva lleva created_at, created_by, updated_at y updated_by (AuditableEntity).

-- 1. Estados nuevos del traspaso. Los existentes se conservan (compatibilidad con add-citas-y-compraventa):
--    REQUESTED → NOTARY_ASSIGNED → DOCUMENTS_PENDING → DRAFTING → PARTIES_REVIEW → FEES_PENDING → SCHEDULED → SIGNED
--    → PRESENTED ⇄ DEFECTIVE → REGISTERED; antes de SIGNED → CANCELLED.
ALTER TABLE notary.transfer_request DROP CONSTRAINT transfer_request_status_ck;
ALTER TABLE notary.transfer_request ADD CONSTRAINT transfer_request_status_ck CHECK (status IN ('REQUESTED',
    'NOTARY_ASSIGNED', 'DOCUMENTS_PENDING', 'DRAFTING', 'PARTIES_REVIEW', 'FEES_PENDING', 'SCHEDULED', 'SIGNED',
    'PRESENTED', 'DEFECTIVE', 'REGISTERED', 'CANCELLED'));

-- 2. Datos del expediente en la solicitud de traspaso.
CREATE SEQUENCE IF NOT EXISTS notary.transfer_case_seq START WITH 100;

ALTER TABLE notary.transfer_request
    ADD COLUMN case_number                  varchar(20),
    ADD COLUMN agreed_price                 numeric(18, 2),
    ADD COLUMN fiscal_value                 numeric(18, 2),
    ADD COLUMN fee_override                 numeric(15, 2),
    ADD COLUMN fee_override_reason          varchar(500),
    ADD COLUMN fees_paid_at                 timestamptz,
    ADD COLUMN fees_paid_via                varchar(10),
    ADD COLUMN fees_offline_reference       varchar(120),
    ADD COLUMN invoice_number               varchar(60),
    ADD COLUMN signing_mode                 varchar(15)   NOT NULL DEFAULT 'IN_PERSON',
    ADD COLUMN signing_place                varchar(300),
    ADD COLUMN deed_number                  varchar(30),
    ADD COLUMN deed_protocol_ref            varchar(120),
    ADD COLUMN deed_signed_on               date,
    ADD COLUMN registry_presentation_number varchar(40),
    ADD COLUMN registry_presented_on        date,
    ADD COLUMN registry_defects             varchar(2000),
    ADD COLUMN registry_defect_noted_on     date,
    ADD COLUMN registry_registered_on       date,
    ADD COLUMN retention_until              date,
    ADD CONSTRAINT transfer_request_fees_via_ck CHECK (fees_paid_via IS NULL OR fees_paid_via IN ('ONLINE', 'OFFLINE')),
    ADD CONSTRAINT transfer_request_fees_paid_ck CHECK ((fees_paid_at IS NULL) = (fees_paid_via IS NULL)),
    ADD CONSTRAINT transfer_request_signing_mode_ck CHECK (signing_mode IN ('IN_PERSON', 'DIGITAL')),
    ADD CONSTRAINT transfer_request_fee_override_ck CHECK (fee_override IS NULL
        OR (fee_override >= 0 AND fee_override_reason IS NOT NULL)),
    ADD CONSTRAINT transfer_request_signed_ck CHECK (status NOT IN ('PRESENTED', 'DEFECTIVE')
        OR (deed_number IS NOT NULL AND deed_signed_on IS NOT NULL)),
    ADD CONSTRAINT transfer_request_presented_ck CHECK (status NOT IN ('PRESENTED', 'DEFECTIVE')
        OR registry_presentation_number IS NOT NULL),
    ADD CONSTRAINT transfer_request_defective_ck CHECK (status <> 'DEFECTIVE' OR registry_defects IS NOT NULL);

UPDATE notary.transfer_request
   SET case_number = 'TR-' || to_char(created_at AT TIME ZONE 'America/Costa_Rica', 'YYYY') || '-'
       || lpad(nextval('notary.transfer_case_seq')::text, 4, '0')
 WHERE case_number IS NULL;

CREATE UNIQUE INDEX ux_transfer_request_case_number ON notary.transfer_request (case_number);

-- 3. Verificaciones del expediente (identidad, gravamenes, marchamo, multas, VIN, TIVE, pago del precio): automaticas
--    cuando el sistema tiene el dato, o manuales del notario con su evidencia (nota y documento del expediente).
CREATE TABLE notary.transfer_check (
    id                   uuid          NOT NULL,
    transfer_id          uuid          NOT NULL,
    kind                 varchar(30)   NOT NULL,
    status               varchar(10)   NOT NULL,
    source               varchar(10)   NOT NULL,
    detail               varchar(300),
    evidence_document_id uuid,
    checked_by           varchar(255),
    checked_at           timestamptz,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(255)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(255)  NOT NULL,
    CONSTRAINT transfer_check_pkey PRIMARY KEY (id),
    CONSTRAINT transfer_check_transfer_fk FOREIGN KEY (transfer_id) REFERENCES notary.transfer_request (id),
    CONSTRAINT transfer_check_kind_key UNIQUE (transfer_id, kind),
    CONSTRAINT transfer_check_kind_ck CHECK (kind IN ('SELLER_IDENTITY', 'BUYER_IDENTITY', 'LIENS', 'MARCHAMO',
        'FINES', 'VIN', 'TIVE', 'PRICE_PAYMENT')),
    CONSTRAINT transfer_check_status_ck CHECK (status IN ('OK', 'WARNING', 'PENDING')),
    CONSTRAINT transfer_check_source_ck CHECK (source IN ('AUTO', 'MANUAL'))
);

-- 4. Documentos del expediente (media clase NOTARY_DOCUMENT, bucket privado; se leen con URL firmada de corta
--    duracion). Uno vigente por tipo y parte; el reemplazado queda con superseded_at (no se borra: bitacora).
CREATE TABLE notary.transfer_document (
    id               uuid          NOT NULL,
    transfer_id      uuid          NOT NULL,
    document_type    varchar(40)   NOT NULL,
    party            varchar(10)   NOT NULL,
    media_id         uuid          NOT NULL,
    uploaded_by      uuid          NOT NULL,
    uploaded_at      timestamptz   NOT NULL,
    review_status    varchar(10)   NOT NULL,
    rejection_reason varchar(500),
    reviewed_by      varchar(255),
    reviewed_at      timestamptz,
    superseded_at    timestamptz,
    created_at       timestamptz   NOT NULL,
    created_by       varchar(255)  NOT NULL,
    updated_at       timestamptz   NOT NULL,
    updated_by       varchar(255)  NOT NULL,
    CONSTRAINT transfer_document_pkey PRIMARY KEY (id),
    CONSTRAINT transfer_document_transfer_fk FOREIGN KEY (transfer_id) REFERENCES notary.transfer_request (id),
    CONSTRAINT transfer_document_type_ck CHECK (document_type IN ('SELLER_ID', 'BUYER_ID', 'REGISTRY_CERTIFICATE',
        'PRICE_PAYMENT_PROOF', 'LEGAL_ENTITY_CERTIFICATE', 'SPECIAL_POWER', 'FINES_PAYMENT_PROOF', 'OTHER')),
    CONSTRAINT transfer_document_party_ck CHECK (party IN ('SELLER', 'BUYER', 'NOTARY')),
    CONSTRAINT transfer_document_review_ck CHECK (review_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT transfer_document_rejection_ck CHECK (review_status <> 'REJECTED' OR rejection_reason IS NOT NULL)
);

CREATE UNIQUE INDEX ux_transfer_document_current ON notary.transfer_document (transfer_id, document_type, party)
    WHERE superseded_at IS NULL;

-- 5. Plantillas de escritura: globales (backoffice, owner_user_id NULL) o propias de un notario. Texto Markdown
--    restringido con variables {{vendedor.nombre}}; nunca HTML.
CREATE TABLE notary.deed_template (
    id            uuid          NOT NULL,
    country_code  varchar(2)    NOT NULL,
    name          varchar(120)  NOT NULL,
    description   varchar(500),
    body          text          NOT NULL,
    owner_user_id uuid,
    active        boolean       NOT NULL DEFAULT true,
    revision      integer       NOT NULL DEFAULT 1,
    created_at    timestamptz   NOT NULL,
    created_by    varchar(255)  NOT NULL,
    updated_at    timestamptz   NOT NULL,
    updated_by    varchar(255)  NOT NULL,
    CONSTRAINT deed_template_pkey PRIMARY KEY (id),
    CONSTRAINT deed_template_body_ck CHECK (length(body) <= 60000)
);

CREATE INDEX ix_deed_template_owner ON notary.deed_template (country_code, owner_user_id, active);

-- 6. Versiones del borrador: inmutables (el disparador impide modificarlas). El PDF de cada version se guarda en el
--    bucket privado (media, generated/notary-drafts/...) y su SHA-256 es la huella que acepta cada parte.
CREATE TABLE notary.deed_draft (
    id            uuid          NOT NULL,
    transfer_id   uuid          NOT NULL,
    version       integer       NOT NULL,
    body          text          NOT NULL,
    template_id   uuid,
    change_note   varchar(500),
    pdf_key       varchar(200)  NOT NULL,
    pdf_sha256    varchar(64)   NOT NULL,
    pdf_size      integer       NOT NULL,
    created_at    timestamptz   NOT NULL,
    created_by    varchar(255)  NOT NULL,
    updated_at    timestamptz   NOT NULL,
    updated_by    varchar(255)  NOT NULL,
    CONSTRAINT deed_draft_pkey PRIMARY KEY (id),
    CONSTRAINT deed_draft_transfer_fk FOREIGN KEY (transfer_id) REFERENCES notary.transfer_request (id),
    CONSTRAINT deed_draft_version_key UNIQUE (transfer_id, version),
    CONSTRAINT deed_draft_version_ck CHECK (version >= 1),
    CONSTRAINT deed_draft_sha_ck CHECK (pdf_sha256 ~ '^[0-9a-f]{64}$')
);

-- Version enviada a revision de las partes (la ultima enviada es la que se acepta).
ALTER TABLE notary.transfer_request
    ADD COLUMN review_version integer,
    ADD COLUMN review_sent_at timestamptz;

-- 7. Aceptaciones del borrador (evidencia: huella del PDF, version, fecha, canal, destino enmascarado, IP y
--    navegador). Una nueva version enviada las invalida (invalidated_at), nunca las borra.
CREATE TABLE notary.draft_acceptance (
    id                 uuid          NOT NULL,
    transfer_id        uuid          NOT NULL,
    draft_version      integer       NOT NULL,
    party              varchar(10)   NOT NULL,
    user_id            uuid          NOT NULL,
    pdf_sha256         varchar(64)   NOT NULL,
    channel            varchar(10)   NOT NULL,
    masked_destination varchar(80)   NOT NULL,
    ip_address         varchar(45),
    user_agent         varchar(300),
    accepted_at        timestamptz   NOT NULL,
    invalidated_at     timestamptz,
    created_at         timestamptz   NOT NULL,
    created_by         varchar(255)  NOT NULL,
    updated_at         timestamptz   NOT NULL,
    updated_by         varchar(255)  NOT NULL,
    CONSTRAINT draft_acceptance_pkey PRIMARY KEY (id),
    CONSTRAINT draft_acceptance_transfer_fk FOREIGN KEY (transfer_id) REFERENCES notary.transfer_request (id),
    CONSTRAINT draft_acceptance_party_ck CHECK (party IN ('SELLER', 'BUYER')),
    CONSTRAINT draft_acceptance_channel_ck CHECK (channel IN ('SMS', 'WHATSAPP', 'EMAIL'))
);

CREATE UNIQUE INDEX ux_draft_acceptance_valid ON notary.draft_acceptance (transfer_id, party)
    WHERE invalidated_at IS NULL;

-- 8. Codigos de un solo uso para aceptar: solo el hash con llave (HMAC-SHA256), nunca el codigo.
CREATE TABLE notary.draft_otp (
    id                 uuid          NOT NULL,
    transfer_id        uuid          NOT NULL,
    draft_version      integer       NOT NULL,
    party              varchar(10)   NOT NULL,
    user_id            uuid          NOT NULL,
    code_hash          varchar(64)   NOT NULL,
    channel            varchar(10)   NOT NULL,
    masked_destination varchar(80)   NOT NULL,
    expires_at         timestamptz   NOT NULL,
    attempts           integer       NOT NULL DEFAULT 0,
    sends              integer       NOT NULL DEFAULT 1,
    last_sent_at       timestamptz   NOT NULL,
    consumed_at        timestamptz,
    closed_at          timestamptz,
    created_at         timestamptz   NOT NULL,
    created_by         varchar(255)  NOT NULL,
    updated_at         timestamptz   NOT NULL,
    updated_by         varchar(255)  NOT NULL,
    CONSTRAINT draft_otp_pkey PRIMARY KEY (id),
    CONSTRAINT draft_otp_transfer_fk FOREIGN KEY (transfer_id) REFERENCES notary.transfer_request (id),
    CONSTRAINT draft_otp_party_ck CHECK (party IN ('SELLER', 'BUYER')),
    CONSTRAINT draft_otp_channel_ck CHECK (channel IN ('SMS', 'WHATSAPP', 'EMAIL')),
    CONSTRAINT draft_otp_attempts_ck CHECK (attempts >= 0 AND sends >= 1)
);

CREATE INDEX ix_draft_otp_open ON notary.draft_otp (transfer_id, party) WHERE consumed_at IS NULL AND closed_at IS NULL;

-- 9. «Pedir un cambio»: comentario de una parte al notario sobre una version.
CREATE TABLE notary.draft_change_request (
    id            uuid          NOT NULL,
    transfer_id   uuid          NOT NULL,
    draft_version integer       NOT NULL,
    party         varchar(10)   NOT NULL,
    user_id       uuid          NOT NULL,
    comment       varchar(1000) NOT NULL,
    resolved_at   timestamptz,
    resolved_by   varchar(255),
    resolution    varchar(500),
    created_at    timestamptz   NOT NULL,
    created_by    varchar(255)  NOT NULL,
    updated_at    timestamptz   NOT NULL,
    updated_by    varchar(255)  NOT NULL,
    CONSTRAINT draft_change_request_pkey PRIMARY KEY (id),
    CONSTRAINT draft_change_request_transfer_fk FOREIGN KEY (transfer_id) REFERENCES notary.transfer_request (id),
    CONSTRAINT draft_change_request_party_ck CHECK (party IN ('SELLER', 'BUYER'))
);

CREATE INDEX ix_draft_change_request_transfer ON notary.draft_change_request (transfer_id, created_at);

-- 10. Cobro de los gastos (honorarios + IVA, impuesto de traspaso, registro y timbres) por parte que paga.
CREATE TABLE notary.transfer_fee_charge (
    id          uuid          NOT NULL,
    transfer_id uuid          NOT NULL,
    party       varchar(10)   NOT NULL,
    amount      numeric(15, 2) NOT NULL,
    currency    varchar(3)    NOT NULL,
    charge_id   uuid,
    status      varchar(10)   NOT NULL,
    paid_at     timestamptz,
    created_at  timestamptz   NOT NULL,
    created_by  varchar(255)  NOT NULL,
    updated_at  timestamptz   NOT NULL,
    updated_by  varchar(255)  NOT NULL,
    CONSTRAINT transfer_fee_charge_pkey PRIMARY KEY (id),
    CONSTRAINT transfer_fee_charge_transfer_fk FOREIGN KEY (transfer_id) REFERENCES notary.transfer_request (id),
    CONSTRAINT transfer_fee_charge_party_ck CHECK (party IN ('SELLER', 'BUYER')),
    CONSTRAINT transfer_fee_charge_status_ck CHECK (status IN ('PENDING', 'PAID', 'CLOSED')),
    CONSTRAINT transfer_fee_charge_amount_ck CHECK (amount > 0)
);

CREATE INDEX ix_transfer_fee_charge_transfer ON notary.transfer_fee_charge (transfer_id, party, status);

-- 11. Bitacora del expediente: solo se agrega (el disparador impide modificar filas). La retencion (Ley 8968) borra
--     el expediente completo vencido el plazo; nunca se edita un evento.
CREATE TABLE notary.case_event (
    id          uuid          NOT NULL,
    transfer_id uuid          NOT NULL,
    occurred_at timestamptz   NOT NULL,
    actor_id    varchar(255)  NOT NULL,
    actor_role  varchar(10)   NOT NULL,
    action      varchar(40)   NOT NULL,
    detail      varchar(500),
    ip_address  varchar(45),
    created_at  timestamptz   NOT NULL,
    created_by  varchar(255)  NOT NULL,
    updated_at  timestamptz   NOT NULL,
    updated_by  varchar(255)  NOT NULL,
    CONSTRAINT case_event_pkey PRIMARY KEY (id),
    CONSTRAINT case_event_transfer_fk FOREIGN KEY (transfer_id) REFERENCES notary.transfer_request (id),
    CONSTRAINT case_event_role_ck CHECK (actor_role IN ('SELLER', 'BUYER', 'NOTARY', 'MOTORIA', 'SYSTEM'))
);

CREATE INDEX ix_case_event_transfer ON notary.case_event (transfer_id, occurred_at);

CREATE OR REPLACE FUNCTION notary.forbid_update() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'notary.%: rows are immutable', TG_TABLE_NAME;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER case_event_immutable BEFORE UPDATE ON notary.case_event
    FOR EACH ROW EXECUTE FUNCTION notary.forbid_update();
CREATE TRIGGER deed_draft_immutable BEFORE UPDATE ON notary.deed_draft
    FOR EACH ROW EXECUTE FUNCTION notary.forbid_update();

-- 12. Los gastos del traspaso se estiman con la tarifa versionada de financing.transfer_tariff (add-comparador-credito);
--     aqui solo se guarda el ajuste de honorarios por expediente (fee_override y su motivo).

-- 13. Tipo de notificacion y proposito de cobro nuevos. Se agregan al CHECK vigente (sea cual sea la lista que dejaron
--     otras migraciones) para no pisar valores de otros cambios.
DO $$
DECLARE
    def text;
BEGIN
    SELECT pg_get_constraintdef(oid) INTO def FROM pg_constraint WHERE conname = 'notification_type_ck';
    IF def IS NOT NULL AND position('''NOTARY_CASE''' IN def) = 0 THEN
        def := regexp_replace(def, '\]\)::text\[\]', ', ''NOTARY_CASE''::character varying])::text[]');
        EXECUTE 'ALTER TABLE notification.notification DROP CONSTRAINT notification_type_ck';
        EXECUTE 'ALTER TABLE notification.notification ADD CONSTRAINT notification_type_ck ' || def;
    END IF;
    SELECT pg_get_constraintdef(oid) INTO def FROM pg_constraint WHERE conname = 'charge_purpose_ck';
    IF def IS NOT NULL AND position('''NOTARY_FEES''' IN def) = 0 THEN
        def := regexp_replace(def, '\]\)::text\[\]', ', ''NOTARY_FEES''::character varying])::text[]');
        EXECUTE 'ALTER TABLE payment.charge DROP CONSTRAINT charge_purpose_ck';
        EXECUTE 'ALTER TABLE payment.charge ADD CONSTRAINT charge_purpose_ck ' || def;
    END IF;
END $$;
