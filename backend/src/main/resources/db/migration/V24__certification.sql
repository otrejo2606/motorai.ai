-- V24: module certification (F2 design D3 and D8). Inspection, listing and vehicle references are plain UUIDs.

CREATE SCHEMA IF NOT EXISTS certification;

CREATE TABLE certification.certification (
    id            uuid          NOT NULL,
    inspection_id uuid          NOT NULL,
    listing_id    uuid          NOT NULL,
    vehicle_id    uuid          NOT NULL,
    level         varchar(30)   NOT NULL,
    status        varchar(20)   NOT NULL,
    issued_at     timestamptz   NOT NULL,
    valid_until   timestamptz   NOT NULL,
    revoked_by    varchar(255),
    revoked_at    timestamptz,
    revoke_reason varchar(500),
    created_at    timestamptz   NOT NULL,
    created_by    varchar(255)  NOT NULL,
    updated_at    timestamptz   NOT NULL,
    updated_by    varchar(255)  NOT NULL,
    CONSTRAINT certification_pkey PRIMARY KEY (id),
    CONSTRAINT certification_inspection_key UNIQUE (inspection_id),
    CONSTRAINT certification_status_check CHECK (status IN ('ACTIVE', 'SUPERSEDED', 'REVOKED', 'EXPIRED')),
    CONSTRAINT certification_level_check CHECK (level IN ('AI_INSPECTED', 'PARTNER_INSPECTED', 'MOTORIA_CERTIFIED'))
);

CREATE INDEX ix_certification_listing ON certification.certification (listing_id, status);
CREATE INDEX ix_certification_expiry ON certification.certification (valid_until) WHERE status = 'ACTIVE';

-- One active certificate per listing.
CREATE UNIQUE INDEX ux_certification_active_listing
    ON certification.certification (listing_id)
    WHERE status = 'ACTIVE';
