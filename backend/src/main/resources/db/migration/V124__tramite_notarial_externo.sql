-- add-tramite-notarial-externo: un notario aliado abre el expediente de traspaso de un vehiculo que NO se vendio por
-- Motoria (sin anuncio, sin cita y sin vehiculo del registro de Motoria). Reutiliza notary.transfer_request y todo el
-- flujo del expediente (V99); no crea otra entidad de traspaso.
--
--   origin = 'LISTING'  : el traspaso nace de una cita completada de un anuncio (add-citas-y-compraventa). Como hasta hoy.
--   origin = 'EXTERNAL' : lo abre el notario. Sin listing_id, vehicle_id ni appointment_id; el vehiculo es el que el
--                         notario declara (placa, marca, modelo y anio) y Motoria NO lo ha verificado.
--
-- Las partes de un tramite externo no tienen cuenta vinculada al abrirlo: seller_id y buyer_id quedan NULL hasta que
-- cada una acepta su invitacion (notary.transfer_party_invite) con su cuenta de Motoria y da su consentimiento
-- (Ley 8968). El expediente no puede pasar a la revision de las partes sin las dos vinculadas.
-- Sin FK entre esquemas: los usuarios son ids de otro modulo. Toda tabla nueva lleva las columnas de auditoria.

ALTER TABLE notary.transfer_request
    ADD COLUMN origin         varchar(10) NOT NULL DEFAULT 'LISTING',
    ADD COLUMN external_plate varchar(12),
    ADD COLUMN external_brand varchar(80),
    ADD COLUMN external_model varchar(80),
    ADD COLUMN external_year  integer,
    ALTER COLUMN listing_id         DROP NOT NULL,
    ALTER COLUMN vehicle_id         DROP NOT NULL,
    ALTER COLUMN appointment_id     DROP NOT NULL,
    ALTER COLUMN seller_id          DROP NOT NULL,
    ALTER COLUMN buyer_id           DROP NOT NULL,
    ALTER COLUMN requested_by_party DROP NOT NULL;

ALTER TABLE notary.transfer_request
    ADD CONSTRAINT transfer_request_origin_ck CHECK (origin IN ('LISTING', 'EXTERNAL')),
    -- Coherencia del origen: un traspaso de anuncio conserva todo lo que ya era obligatorio; uno externo no apunta a
    -- nada de Motoria, lleva el vehiculo declarado, el precio declarado con su moneda y a su notario desde el inicio.
    ADD CONSTRAINT transfer_request_origin_data_ck CHECK (
        (origin = 'LISTING'
            AND listing_id IS NOT NULL AND vehicle_id IS NOT NULL AND appointment_id IS NOT NULL
            AND seller_id IS NOT NULL AND buyer_id IS NOT NULL AND requested_by_party IS NOT NULL
            AND external_plate IS NULL AND external_brand IS NULL AND external_model IS NULL
            AND external_year IS NULL)
        OR (origin = 'EXTERNAL'
            AND listing_id IS NULL AND vehicle_id IS NULL AND appointment_id IS NULL
            AND requested_by_party IS NULL
            AND external_plate IS NOT NULL AND external_brand IS NOT NULL AND external_model IS NOT NULL
            AND external_year BETWEEN 1900 AND 2100
            AND listing_price IS NOT NULL AND listing_price > 0 AND listing_currency IS NOT NULL
            AND notary_user_id IS NOT NULL AND notary_application_id IS NOT NULL
            AND status <> 'REQUESTED')),
    ADD CONSTRAINT transfer_request_external_plate_ck CHECK (external_plate IS NULL
        OR external_plate ~ '^[A-Z0-9]{3,12}$'),
    -- Sin las dos partes vinculadas el expediente solo puede prepararse (o cancelarse): nunca llega a la revision.
    ADD CONSTRAINT transfer_request_parties_linked_ck CHECK (
        status IN ('NOTARY_ASSIGNED', 'DOCUMENTS_PENDING', 'DRAFTING', 'CANCELLED')
        OR (seller_id IS NOT NULL AND buyer_id IS NOT NULL));

-- Un notario no abre dos tramites externos en curso para la misma placa.
CREATE UNIQUE INDEX ux_transfer_request_external_open ON notary.transfer_request (notary_user_id, external_plate)
    WHERE origin = 'EXTERNAL' AND status NOT IN ('CANCELLED', 'REGISTERED');

-- Bandeja del backoffice filtrada por origen.
CREATE INDEX ix_transfer_request_origin ON notary.transfer_request (origin, status, status_changed_at, id);

-- Partes invitadas de un tramite externo: los datos que el notario declara de cada parte y la invitacion para que
-- entre al expediente con su cuenta. La identificacion se guarda como la del notario (V12): cifrada (AES-GCM), con su
-- hash con llave (HMAC) y los ultimos 4 digitos; nunca en claro. Del enlace de invitacion solo se guarda el SHA-256 del
-- token; vence (expires_at) y sirve una sola vez: al vincular la cuenta quedan linked_user_id, linked_at y la version
-- del consentimiento que la parte acepto.
CREATE TABLE notary.transfer_party_invite (
    id                  uuid          NOT NULL,
    transfer_id         uuid          NOT NULL,
    party               varchar(10)   NOT NULL,
    full_name           varchar(160)  NOT NULL,
    id_type             varchar(20)   NOT NULL,
    id_number_encrypted text          NOT NULL,
    id_number_hash      varchar(64)   NOT NULL,
    id_number_last4     varchar(4)    NOT NULL,
    email               varchar(254)  NOT NULL,
    phone               varchar(20),
    token_hash          varchar(64)   NOT NULL,
    expires_at          timestamptz   NOT NULL,
    sends               integer       NOT NULL DEFAULT 1,
    last_sent_at        timestamptz   NOT NULL,
    linked_user_id      uuid,
    linked_at           timestamptz,
    consent_version     varchar(20),
    created_at          timestamptz   NOT NULL,
    created_by          varchar(255)  NOT NULL,
    updated_at          timestamptz   NOT NULL,
    updated_by          varchar(255)  NOT NULL,
    CONSTRAINT transfer_party_invite_pkey PRIMARY KEY (id),
    CONSTRAINT transfer_party_invite_transfer_fk FOREIGN KEY (transfer_id) REFERENCES notary.transfer_request (id),
    CONSTRAINT transfer_party_invite_party_key UNIQUE (transfer_id, party),
    CONSTRAINT transfer_party_invite_party_ck CHECK (party IN ('SELLER', 'BUYER')),
    CONSTRAINT transfer_party_invite_id_type_ck CHECK (id_type IN ('NATIONAL_ID', 'RESIDENT_ID', 'PASSPORT')),
    CONSTRAINT transfer_party_invite_token_ck CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT transfer_party_invite_sends_ck CHECK (sends >= 1),
    CONSTRAINT transfer_party_invite_linked_ck CHECK ((linked_user_id IS NULL) = (linked_at IS NULL)
        AND (linked_at IS NULL) = (consent_version IS NULL))
);

CREATE UNIQUE INDEX ux_transfer_party_invite_token ON notary.transfer_party_invite (token_hash);
CREATE INDEX ix_transfer_party_invite_user ON notary.transfer_party_invite (linked_user_id)
    WHERE linked_user_id IS NOT NULL;
