-- A09 (registro de auditoría): bitácora persistente de las acciones sensibles (@Audited), solo de agregar.
-- Lo escribe AuditInterceptor en su propia transacción (queda también cuando la acción falla). Sin datos sensibles:
-- actor (sub del token), roles, acción (clase.método), ids UUID de los parámetros, IP, resultado y código de error.
-- Los disparadores impiden UPDATE, DELETE y TRUNCATE: ni la aplicación ni un error pueden borrar el rastro (un
-- superusuario podría quitar el disparador; eso queda en el log de PostgreSQL). Idempotente.

CREATE SCHEMA IF NOT EXISTS audit;

CREATE TABLE IF NOT EXISTS audit.audit_log (
    id          bigserial PRIMARY KEY,
    occurred_at timestamptz  NOT NULL DEFAULT now(),
    actor       varchar(64)  NOT NULL,
    roles       varchar(255),
    action      varchar(200) NOT NULL,
    resource    varchar(1000),
    client_ip   varchar(64),
    outcome     varchar(8)   NOT NULL CONSTRAINT audit_log_outcome_ck CHECK (outcome IN ('OK', 'FAIL')),
    error_code  varchar(80)
);

CREATE INDEX IF NOT EXISTS audit_log_occurred_idx ON audit.audit_log (occurred_at DESC);
CREATE INDEX IF NOT EXISTS audit_log_actor_idx ON audit.audit_log (actor, occurred_at DESC);

CREATE OR REPLACE FUNCTION audit.audit_log_append_only() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'audit.audit_log es solo de agregar: % no permitido', TG_OP
        USING ERRCODE = 'insufficient_privilege';
END $$;

DROP TRIGGER IF EXISTS audit_log_no_update_delete ON audit.audit_log;
CREATE TRIGGER audit_log_no_update_delete
    BEFORE UPDATE OR DELETE ON audit.audit_log
    FOR EACH ROW EXECUTE FUNCTION audit.audit_log_append_only();

DROP TRIGGER IF EXISTS audit_log_no_truncate ON audit.audit_log;
CREATE TRIGGER audit_log_no_truncate
    BEFORE TRUNCATE ON audit.audit_log
    FOR EACH STATEMENT EXECUTE FUNCTION audit.audit_log_append_only();
