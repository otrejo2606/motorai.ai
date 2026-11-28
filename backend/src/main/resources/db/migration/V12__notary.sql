-- V12: modulo notary, inscripcion de notarios aliados (add-inscripcion-notarios). Esquema propio notary.
-- F1 reservo V1 a V19 (design D2 de add-mvp-placa-publicacion); V11 es add-caracteristicas-vehiculo; F2 usa V20 a V39
-- y su esquema partner no se usa aqui.
-- Todo dato lo declara el notario y lo verifica a mano un administrador de Motoria contra la consulta publica de la
-- Direccion Nacional de Notariado (DNN) y del Colegio de Abogados y Abogadas de Costa Rica: quien y cuando quedan en
-- las columnas *_verified_by y *_verified_at. Nada se verifica automaticamente en esta version.
-- La cedula o el DIMEX se guarda cifrado (id_number_enc, AES-GCM como usr.user_profile), con su hash con llave
-- (id_number_hash, para cotejar con el perfil verificado) y los 4 ultimos digitos. Nunca en claro.
-- Las listas (horario, modalidades y provincias de cobertura) son jsonb como listing.vehicle_features (V11).

CREATE SCHEMA IF NOT EXISTS notary;

CREATE TABLE notary.notary_application (
    id                           uuid          NOT NULL,
    user_id                      uuid          NOT NULL,
    country_code                 varchar(2)    NOT NULL,
    status                       varchar(20)   NOT NULL,
    -- Persona
    full_name                    varchar(200),
    id_type                      varchar(20),
    id_number_enc                varchar(300),
    id_number_hash               varchar(64),
    id_number_last4              varchar(4),
    professional_email           varchar(254),
    professional_phone           varchar(30),
    -- Abogado: Colegio de Abogados y Abogadas de Costa Rica
    bar_card_number              varchar(10),
    bar_admission_date           date,
    bar_standing_declared        boolean       NOT NULL DEFAULT false,
    bar_standing_certificate_date date,
    bar_standing_valid_until     date,
    -- Notario: Direccion Nacional de Notariado
    dnn_notary_code              varchar(20),
    dnn_enabled_since            date,
    dnn_certificate_expires_on   date,
    dnn_no_suspension_declared   boolean       NOT NULL DEFAULT false,
    -- Firma digital certificada (BCCR)
    digital_signature            boolean       NOT NULL DEFAULT false,
    digital_signature_expires_on date,
    -- Notaria u oficina notarial
    office_name                  varchar(150),
    office_province              varchar(20),
    office_canton                varchar(80),
    office_district              varchar(80),
    office_address               varchar(500),
    office_phone                 varchar(30),
    office_hours                 jsonb         NOT NULL DEFAULT '[]'::jsonb,
    service_modalities           jsonb         NOT NULL DEFAULT '[]'::jsonb,
    offers_digital_deed          boolean       NOT NULL DEFAULT false,
    coverage_provinces           jsonb         NOT NULL DEFAULT '[]'::jsonb,
    -- Poliza de responsabilidad civil profesional
    policy_insurer               varchar(120),
    policy_number                varchar(60),
    policy_amount                numeric(15, 2),
    policy_currency              varchar(3),
    policy_valid_from            date,
    policy_valid_until           date,
    -- Consentimientos (Ley 8968 y terminos para notarios aliados) con la version del texto aceptado
    data_consent_version         varchar(20),
    data_consent_at              timestamptz,
    terms_version                varchar(20),
    terms_accepted_at            timestamptz,
    -- Ultima revocacion de cada consentimiento (design D13): cuando, que version se revoco y quien la revoco.
    -- Sin consentimientos vigentes el notario no es asignable.
    data_consent_revoked_at      timestamptz,
    data_consent_revoked_version varchar(20),
    data_consent_revoked_by      varchar(255),
    terms_revoked_at             timestamptz,
    terms_revoked_version        varchar(20),
    terms_revoked_by             varchar(255),
    -- Verificacion manual por certificacion
    bar_verified_by              varchar(255),
    bar_verified_at              timestamptz,
    dnn_verified_by              varchar(255),
    dnn_verified_at              timestamptz,
    signature_verified_by        varchar(255),
    signature_verified_at        timestamptz,
    policy_verified_by           varchar(255),
    policy_verified_at           timestamptz,
    -- Vigencias: el vencimiento mas proximo de las certificaciones exigidas y cuando el job diario lo vio vencido
    earliest_expiry_on           date,
    lapsed_at                    timestamptz,
    -- Revision
    submitted_at                 timestamptz,
    reviewed_by                  varchar(255),
    reviewed_at                  timestamptz,
    decision_reason              varchar(1000),
    activated_at                 timestamptz,
    created_at                   timestamptz   NOT NULL,
    created_by                   varchar(255)  NOT NULL,
    updated_at                   timestamptz   NOT NULL,
    updated_by                   varchar(255)  NOT NULL,
    CONSTRAINT notary_application_pkey PRIMARY KEY (id),
    CONSTRAINT notary_application_user_key UNIQUE (user_id),
    CONSTRAINT notary_application_status_ck CHECK (status IN
        ('DRAFT', 'PENDING', 'CHANGES_REQUESTED', 'ACTIVE', 'REJECTED', 'SUSPENDED')),
    CONSTRAINT notary_application_id_type_ck CHECK (id_type IS NULL OR id_type IN ('NATIONAL_ID', 'RESIDENT_ID')),
    CONSTRAINT notary_application_office_province_ck CHECK (office_province IS NULL OR office_province IN
        ('SAN_JOSE', 'ALAJUELA', 'CARTAGO', 'HEREDIA', 'GUANACASTE', 'PUNTARENAS', 'LIMON')),
    CONSTRAINT notary_application_policy_currency_ck CHECK (policy_currency IS NULL OR policy_currency IN ('CRC', 'USD')),
    CONSTRAINT notary_application_policy_amount_ck CHECK (policy_amount IS NULL OR policy_amount > 0),
    CONSTRAINT notary_application_office_hours_ck CHECK (jsonb_typeof(office_hours) = 'array'),
    CONSTRAINT notary_application_modalities_ck CHECK (jsonb_typeof(service_modalities) = 'array'),
    CONSTRAINT notary_application_coverage_ck CHECK (jsonb_typeof(coverage_provinces) = 'array'),
    CONSTRAINT notary_application_dnn_dates_ck CHECK (dnn_enabled_since IS NULL OR dnn_certificate_expires_on IS NULL
        OR dnn_certificate_expires_on > dnn_enabled_since),
    CONSTRAINT notary_application_bar_dates_ck CHECK (bar_standing_certificate_date IS NULL
        OR bar_standing_valid_until IS NULL OR bar_standing_valid_until >= bar_standing_certificate_date),
    CONSTRAINT notary_application_policy_dates_ck CHECK (policy_valid_from IS NULL OR policy_valid_until IS NULL
        OR policy_valid_until > policy_valid_from),
    CONSTRAINT notary_application_deed_signature_ck CHECK (NOT offers_digital_deed OR digital_signature),
    CONSTRAINT notary_application_consent_ck CHECK ((data_consent_version IS NULL) = (data_consent_at IS NULL)
        AND (terms_version IS NULL) = (terms_accepted_at IS NULL)),
    CONSTRAINT notary_application_consent_revoked_ck CHECK (
        (data_consent_revoked_at IS NULL OR (data_consent_revoked_version IS NOT NULL AND data_consent_revoked_by IS NOT NULL))
        AND (terms_revoked_at IS NULL OR (terms_revoked_version IS NOT NULL AND terms_revoked_by IS NOT NULL)))
);

-- Un carne del Colegio y un codigo de la DNN por solicitud en curso o vigente. Los borradores y las rechazadas no
-- reservan el numero (design D4: nadie bloquea el carne de otro con un borrador).
CREATE UNIQUE INDEX ux_notary_application_bar_card
    ON notary.notary_application (bar_card_number)
    WHERE status IN ('PENDING', 'CHANGES_REQUESTED', 'ACTIVE', 'SUSPENDED');

CREATE UNIQUE INDEX ux_notary_application_dnn_code
    ON notary.notary_application (dnn_notary_code)
    WHERE status IN ('PENDING', 'CHANGES_REQUESTED', 'ACTIVE', 'SUSPENDED');

-- Bandeja del backoffice y alertas de vencimiento.
CREATE INDEX ix_notary_application_status ON notary.notary_application (status, submitted_at);
CREATE INDEX ix_notary_application_expiry ON notary.notary_application (earliest_expiry_on);

-- Documentos adjuntos (modulo media, clase NOTARY_DOCUMENT): uno vigente por tipo, cada uno con su revision.
-- media_id sin FK: es otro modulo; el servicio lo valida por el puerto de media.
CREATE TABLE notary.notary_document (
    id               uuid         NOT NULL,
    application_id   uuid         NOT NULL,
    document_type    varchar(40)  NOT NULL,
    media_id         uuid         NOT NULL,
    review_status    varchar(20)  NOT NULL,
    rejection_reason varchar(500),
    reviewed_by      varchar(255),
    reviewed_at      timestamptz,
    uploaded_at      timestamptz  NOT NULL,
    created_at       timestamptz  NOT NULL,
    created_by       varchar(255) NOT NULL,
    updated_at       timestamptz  NOT NULL,
    updated_by       varchar(255) NOT NULL,
    CONSTRAINT notary_document_pkey PRIMARY KEY (id),
    CONSTRAINT notary_document_application_fk FOREIGN KEY (application_id) REFERENCES notary.notary_application (id),
    CONSTRAINT notary_document_application_type_key UNIQUE (application_id, document_type),
    CONSTRAINT notary_document_type_ck CHECK (document_type IN ('DNN_CERTIFICATE', 'BAR_STANDING_CERTIFICATE',
        'BAR_CARD_FRONT', 'IDENTITY_DOCUMENT', 'LIABILITY_POLICY')),
    CONSTRAINT notary_document_review_status_ck CHECK (review_status IN ('PENDING', 'ACCEPTED', 'REJECTED')),
    CONSTRAINT notary_document_rejection_ck CHECK (review_status <> 'REJECTED' OR rejection_reason IS NOT NULL)
);

-- Historial de cambios de estado: quien (created_by), cuando y por que.
CREATE TABLE notary.notary_status_change (
    id             uuid          NOT NULL,
    application_id uuid          NOT NULL,
    from_status    varchar(20),
    to_status      varchar(20)   NOT NULL,
    reason         varchar(1000),
    changed_at     timestamptz   NOT NULL,
    created_at     timestamptz   NOT NULL,
    created_by     varchar(255)  NOT NULL,
    updated_at     timestamptz   NOT NULL,
    updated_by     varchar(255)  NOT NULL,
    CONSTRAINT notary_status_change_pkey PRIMARY KEY (id),
    CONSTRAINT notary_status_change_application_fk FOREIGN KEY (application_id) REFERENCES notary.notary_application (id),
    CONSTRAINT notary_status_change_from_ck CHECK (from_status IS NULL OR from_status IN
        ('DRAFT', 'PENDING', 'CHANGES_REQUESTED', 'ACTIVE', 'REJECTED', 'SUSPENDED')),
    CONSTRAINT notary_status_change_to_ck CHECK (to_status IN
        ('DRAFT', 'PENDING', 'CHANGES_REQUESTED', 'ACTIVE', 'REJECTED', 'SUSPENDED'))
);

CREATE INDEX ix_notary_status_change_application ON notary.notary_status_change (application_id, changed_at);
