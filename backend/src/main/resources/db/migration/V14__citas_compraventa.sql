-- V14: citas en puntos seguros y compraventa con notario aliado (add-citas-y-compraventa).
-- F1 reservo V1 a V19 (design D2 de add-mvp-placa-publicacion); V11 es add-caracteristicas-vehiculo, V12 es
-- add-inscripcion-notarios y V13 es add-busqueda-dinamica; F2 usa V20 a V39.
-- Tres partes, cada una en el esquema de su modulo (design D1):
--   1. listing.listing: el vendedor ofrece la compraventa con el notario aliado y dice quien paga los honorarios.
--   2. esquema nuevo appointment: puntos seguros de Motoria, disponibilidad semanal del vendedor y citas.
--   3. notary.transfer_request: la solicitud de traspaso que el backoffice asigna a un notario aliado (modulo notary).
-- Sin FK ni joins entre esquemas: listing_id, vehicle_id, seller_id y buyer_id son ids de otros modulos que el servicio
-- valida por sus puertos (ListingSalePort, AppointmentPort). Las FK solo apuntan a tablas del mismo esquema.
-- Sin GRANT ni RLS: ninguna migracion del repositorio los usa; la aplicacion entra con un solo usuario de base de datos.
-- Toda tabla nueva lleva created_at, created_by, updated_at y updated_by (AuditableEntity).

-- 1. Anuncio -----------------------------------------------------------------------------------------------------------
-- includes_notarial_transfer: "Incluir el traspaso con un notario aliado" (escritura de compraventa e inscripcion).
-- transfer_cost_payer: quien paga los honorarios y gastos del traspaso (TransferCostPayer): SELLER, BUYER o SPLIT
-- (mitad cada uno). Va con la casilla marcada y queda NULL sin ella. ADD COLUMN con DEFAULT constante no reescribe filas.
ALTER TABLE listing.listing
    ADD COLUMN includes_notarial_transfer boolean     NOT NULL DEFAULT false,
    ADD COLUMN transfer_cost_payer        varchar(10),
    ADD CONSTRAINT listing_transfer_cost_payer_ck CHECK (transfer_cost_payer IS NULL OR transfer_cost_payer IN (
        'SELLER', 'BUYER', 'SPLIT')),
    ADD CONSTRAINT listing_notarial_transfer_payer_ck CHECK (includes_notarial_transfer = (transfer_cost_payer IS NOT NULL));

-- Filtro de un toque "Traspaso con notario aliado" de la busqueda publica (patron de los indices parciales de V13).
CREATE INDEX ix_listing_published_notarial_transfer ON listing.listing (published_at DESC NULLS LAST, id)
    WHERE status = 'PUBLISHED' AND includes_notarial_transfer;

-- 2. Citas -------------------------------------------------------------------------------------------------------------
CREATE SCHEMA IF NOT EXISTS appointment;

-- Puntos seguros de Motoria (catalogo del backoffice). Sin coordenadas: nombre, provincia, canton, direccion y horario.
-- opening_hours es una lista jsonb de textos "MONDAY 08:00 17:00" (hora de Costa Rica), como notary.office_hours.
CREATE TABLE appointment.safe_point (
    id            uuid         NOT NULL,
    country_code  varchar(2)   NOT NULL,
    name          varchar(120) NOT NULL,
    province      varchar(20)  NOT NULL,
    canton        varchar(80)  NOT NULL,
    address       varchar(500) NOT NULL,
    opening_hours jsonb        NOT NULL DEFAULT '[]'::jsonb,
    active        boolean      NOT NULL DEFAULT true,
    created_at    timestamptz  NOT NULL,
    created_by    varchar(255) NOT NULL,
    updated_at    timestamptz  NOT NULL,
    updated_by    varchar(255) NOT NULL,
    CONSTRAINT safe_point_pkey PRIMARY KEY (id),
    CONSTRAINT safe_point_province_ck CHECK (province IN
        ('SAN_JOSE', 'ALAJUELA', 'CARTAGO', 'HEREDIA', 'GUANACASTE', 'PUNTARENAS', 'LIMON')),
    CONSTRAINT safe_point_opening_hours_ck CHECK (jsonb_typeof(opening_hours) = 'array')
);

CREATE UNIQUE INDEX ux_safe_point_name ON appointment.safe_point (country_code, lower(name));
-- Lista de puntos activos que ve el comprador y el catalogo del backoffice.
CREATE INDEX ix_safe_point_active ON appointment.safe_point (country_code, active, province);

-- Disponibilidad semanal del vendedor por anuncio: franjas por dia de la semana (hora de Costa Rica).
CREATE TABLE appointment.availability_window (
    id          uuid         NOT NULL,
    listing_id  uuid         NOT NULL,
    seller_id   uuid         NOT NULL,
    day_of_week varchar(9)   NOT NULL,
    starts_at   time         NOT NULL,
    ends_at     time         NOT NULL,
    created_at  timestamptz  NOT NULL,
    created_by  varchar(255) NOT NULL,
    updated_at  timestamptz  NOT NULL,
    updated_by  varchar(255) NOT NULL,
    CONSTRAINT availability_window_pkey PRIMARY KEY (id),
    CONSTRAINT availability_window_day_ck CHECK (day_of_week IN
        ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY')),
    CONSTRAINT availability_window_range_ck CHECK (starts_at < ends_at)
);

CREATE INDEX ix_availability_window_listing ON appointment.availability_window (listing_id, day_of_week);

-- Fechas bloqueadas por el vendedor (excepciones de la disponibilidad semanal).
CREATE TABLE appointment.availability_exception (
    id         uuid         NOT NULL,
    listing_id uuid         NOT NULL,
    seller_id  uuid         NOT NULL,
    blocked_on date         NOT NULL,
    created_at timestamptz  NOT NULL,
    created_by varchar(255) NOT NULL,
    updated_at timestamptz  NOT NULL,
    updated_by varchar(255) NOT NULL,
    CONSTRAINT availability_exception_pkey PRIMARY KEY (id),
    CONSTRAINT availability_exception_listing_date_key UNIQUE (listing_id, blocked_on)
);

-- Cita para ver el vehiculo en un punto seguro. Estados iguales a AppointmentStatus. proposed_* guarda la franja que
-- propone Motoria mientras la cita esta en RESCHEDULE_PROPOSED.
CREATE TABLE appointment.appointment (
    id                  uuid         NOT NULL,
    listing_id          uuid         NOT NULL,
    vehicle_id          uuid         NOT NULL,
    seller_id           uuid         NOT NULL,
    buyer_id            uuid         NOT NULL,
    safe_point_id       uuid         NOT NULL,
    starts_at           timestamptz  NOT NULL,
    ends_at             timestamptz  NOT NULL,
    status              varchar(30)  NOT NULL,
    proposed_starts_at  timestamptz,
    proposed_ends_at    timestamptz,
    cancellation_reason varchar(500),
    confirmed_at        timestamptz,
    confirmed_by        varchar(255),
    status_changed_at   timestamptz  NOT NULL,
    status_changed_by   varchar(255) NOT NULL,
    created_at          timestamptz  NOT NULL,
    created_by          varchar(255) NOT NULL,
    updated_at          timestamptz  NOT NULL,
    updated_by          varchar(255) NOT NULL,
    CONSTRAINT appointment_pkey PRIMARY KEY (id),
    CONSTRAINT appointment_safe_point_fk FOREIGN KEY (safe_point_id) REFERENCES appointment.safe_point (id),
    CONSTRAINT appointment_status_ck CHECK (status IN ('REQUESTED', 'CONFIRMED', 'RESCHEDULE_PROPOSED',
        'CANCELLED_BY_BUYER', 'CANCELLED_BY_SELLER', 'CANCELLED_BY_MOTORIA', 'COMPLETED', 'NO_SHOW')),
    CONSTRAINT appointment_range_ck CHECK (ends_at > starts_at),
    CONSTRAINT appointment_parties_ck CHECK (buyer_id <> seller_id),
    CONSTRAINT appointment_proposal_ck CHECK ((status = 'RESCHEDULE_PROPOSED') = (proposed_starts_at IS NOT NULL)
        AND (proposed_starts_at IS NULL) = (proposed_ends_at IS NULL)
        AND (proposed_ends_at IS NULL OR proposed_ends_at > proposed_starts_at)),
    CONSTRAINT appointment_confirmation_ck CHECK ((confirmed_at IS NULL) = (confirmed_by IS NULL))
);

-- Sin doble reserva (design D6): un vehiculo no puede tener dos citas vigentes en la misma franja, ni una franja
-- propuesta por Motoria que otra cita propuesta ya ocupa. Las franjas salen de una rejilla fija (SlotCalculator), asi
-- que la misma franja es el mismo inicio; el servicio valida ademas el solape contra la franja propuesta.
CREATE UNIQUE INDEX ux_appointment_vehicle_slot ON appointment.appointment (vehicle_id, starts_at)
    WHERE status IN ('REQUESTED', 'CONFIRMED', 'RESCHEDULE_PROPOSED');
CREATE UNIQUE INDEX ux_appointment_vehicle_proposed_slot ON appointment.appointment (vehicle_id, proposed_starts_at)
    WHERE status = 'RESCHEDULE_PROPOSED';
-- Un comprador tiene a lo sumo una cita vigente por anuncio.
CREATE UNIQUE INDEX ux_appointment_listing_buyer_active ON appointment.appointment (listing_id, buyer_id)
    WHERE status IN ('REQUESTED', 'CONFIRMED', 'RESCHEDULE_PROPOSED');
-- "Mis citas" del comprador y del vendedor, bandeja del backoffice y franjas tomadas de un vehiculo
-- (AppointmentRepository.ACTIVE_FOR_VEHICLE filtra por vehicle_id, estado y rango de starts_at).
CREATE INDEX ix_appointment_buyer ON appointment.appointment (buyer_id, starts_at DESC);
CREATE INDEX ix_appointment_seller ON appointment.appointment (seller_id, starts_at DESC);
CREATE INDEX ix_appointment_status ON appointment.appointment (status, starts_at);
CREATE INDEX ix_appointment_vehicle_starts ON appointment.appointment (vehicle_id, starts_at);

-- 3. Traspaso ----------------------------------------------------------------------------------------------------------
-- Solicitud de traspaso (design D1 y D7: modulo notary, capacidad traspaso-notarial). La pide el comprador o el vendedor de
-- una cita COMPLETED; el backoffice asigna un notario aliado asignable (isAssignable de V12) y el notario la sigue.
-- cost_payer se copia del anuncio al pedirla. Consentimiento de cada parte para compartir sus datos con el notario
-- (Ley 8968), separado, con version del texto, fecha y ultima revocacion.
CREATE TABLE notary.transfer_request (
    id                         uuid          NOT NULL,
    country_code               varchar(2)    NOT NULL,
    listing_id                 uuid          NOT NULL,
    vehicle_id                 uuid          NOT NULL,
    appointment_id             uuid          NOT NULL,
    seller_id                  uuid          NOT NULL,
    buyer_id                   uuid          NOT NULL,
    requested_by_party         varchar(10)   NOT NULL,
    status                     varchar(20)   NOT NULL,
    cost_payer                 varchar(10)   NOT NULL,
    listing_price              numeric(18, 2),
    listing_currency           varchar(3),
    notary_application_id      uuid,
    notary_user_id             uuid,
    assigned_at                timestamptz,
    assigned_by                varchar(255),
    scheduled_at               timestamptz,
    status_note                varchar(1000),
    cancellation_reason        varchar(500),
    buyer_consent_version      varchar(20),
    buyer_consent_at           timestamptz,
    buyer_consent_revoked_at   timestamptz,
    seller_consent_version     varchar(20),
    seller_consent_at          timestamptz,
    seller_consent_revoked_at  timestamptz,
    status_changed_at          timestamptz   NOT NULL,
    status_changed_by          varchar(255)  NOT NULL,
    created_at                 timestamptz   NOT NULL,
    created_by                 varchar(255)  NOT NULL,
    updated_at                 timestamptz   NOT NULL,
    updated_by                 varchar(255)  NOT NULL,
    CONSTRAINT transfer_request_pkey PRIMARY KEY (id),
    CONSTRAINT transfer_request_notary_fk FOREIGN KEY (notary_application_id)
        REFERENCES notary.notary_application (id),
    CONSTRAINT transfer_request_status_ck CHECK (status IN ('REQUESTED', 'NOTARY_ASSIGNED', 'DOCUMENTS_PENDING',
        'SCHEDULED', 'SIGNED', 'REGISTERED', 'CANCELLED')),
    CONSTRAINT transfer_request_party_ck CHECK (requested_by_party IN ('BUYER', 'SELLER')),
    CONSTRAINT transfer_request_cost_payer_ck CHECK (cost_payer IN ('SELLER', 'BUYER', 'SPLIT')),
    CONSTRAINT transfer_request_currency_ck CHECK (listing_currency IS NULL OR listing_currency IN ('CRC', 'USD')),
    CONSTRAINT transfer_request_parties_ck CHECK (buyer_id <> seller_id),
    CONSTRAINT transfer_request_notary_ck CHECK (status IN ('REQUESTED', 'CANCELLED')
        OR (notary_user_id IS NOT NULL AND notary_application_id IS NOT NULL)),
    CONSTRAINT transfer_request_assignment_ck CHECK ((notary_user_id IS NULL) = (assigned_at IS NULL)
        AND (assigned_at IS NULL) = (assigned_by IS NULL)),
    CONSTRAINT transfer_request_scheduled_ck CHECK (status <> 'SCHEDULED' OR scheduled_at IS NOT NULL),
    CONSTRAINT transfer_request_buyer_consent_ck CHECK ((buyer_consent_version IS NULL) = (buyer_consent_at IS NULL)
        AND (buyer_consent_revoked_at IS NULL OR buyer_consent_at IS NOT NULL)),
    CONSTRAINT transfer_request_seller_consent_ck CHECK ((seller_consent_version IS NULL) = (seller_consent_at IS NULL)
        AND (seller_consent_revoked_at IS NULL OR seller_consent_at IS NOT NULL))
);

-- Un solo traspaso en curso o hecho por anuncio; uno cancelado no bloquea pedir otro.
CREATE UNIQUE INDEX ux_transfer_request_listing_open ON notary.transfer_request (listing_id)
    WHERE status <> 'CANCELLED';
-- Bandeja del backoffice (pageByStatuses), solicitudes del notario (pageByNotary) y "Mis traspasos" de cada parte.
CREATE INDEX ix_transfer_request_status ON notary.transfer_request (status, status_changed_at, id);
CREATE INDEX ix_transfer_request_notary ON notary.transfer_request (notary_user_id, status_changed_at DESC);
CREATE INDEX ix_transfer_request_buyer ON notary.transfer_request (buyer_id, created_at DESC);
CREATE INDEX ix_transfer_request_seller ON notary.transfer_request (seller_id, created_at DESC);
