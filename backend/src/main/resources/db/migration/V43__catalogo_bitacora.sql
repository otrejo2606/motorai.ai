-- V43: change log of the catalog (add-catalogo-vehiculos, task 8.12; OWASP A09, ISO/IEC 27001:2022 A.8.15).
-- One row per write of an ADMIN (create, rename, activate, CSV import, decision on a pending name): what, on which code
-- and who (the subject of the token, never a name nor an email). The rows of make, model, version and pending keep only
-- the last change; this table keeps every one of them. Append only: the application never updates nor removes a row.
-- Conventions of V41: audit columns NOT NULL, CHECKs end in _ck, plain ASCII, no RLS nor grants.

CREATE TABLE catalog.change_log (
    id          uuid         NOT NULL,
    action      varchar(40)  NOT NULL,
    target      varchar(160) NOT NULL,
    actor       varchar(255) NOT NULL,
    occurred_at timestamptz  NOT NULL,
    created_at  timestamptz  NOT NULL,
    created_by  varchar(255) NOT NULL,
    updated_at  timestamptz  NOT NULL,
    updated_by  varchar(255) NOT NULL,
    CONSTRAINT change_log_pkey PRIMARY KEY (id),
    CONSTRAINT change_log_action_ck CHECK (action ~ '^[A-Z_]+$')
);
-- History of one code (backoffice) and the latest changes first.
CREATE INDEX ix_catalog_change_log_target ON catalog.change_log (target, occurred_at);
CREATE INDEX ix_catalog_change_log_occurred ON catalog.change_log (occurred_at);
