-- Denuncias de preguntas públicas: una por usuario y pregunta, para que una sola cuenta no pueda inflar el conteo
-- de denuncias (report_count) y enviar preguntas legítimas a revisión. Idempotente.
CREATE TABLE IF NOT EXISTS listing.listing_question_report (
    question_id uuid        NOT NULL REFERENCES listing.listing_question (id) ON DELETE CASCADE,
    user_id     uuid        NOT NULL,
    reported_at timestamptz NOT NULL,
    CONSTRAINT listing_question_report_pkey PRIMARY KEY (question_id, user_id)
);
