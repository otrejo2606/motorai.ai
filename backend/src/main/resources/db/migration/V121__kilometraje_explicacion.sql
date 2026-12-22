-- Kilometraje por verificar: cuando el kilometraje declarado no coincide con la tarjeta de revisión técnica confirmada
-- o con el historial en Motoria, el vendedor puede explicar la diferencia y un analista decide. Mientras la
-- inconsistencia siga abierta el anuncio no recibe el sello de confianza; el analista la cierra (aceptando la
-- explicación o con una nota propia). El cierre vale para el kilometraje declarado en ese momento: si el vendedor lo
-- cambia, se vuelve a evaluar.
ALTER TABLE listing.listing
    ADD COLUMN IF NOT EXISTS mileage_explanation              varchar(1000),
    ADD COLUMN IF NOT EXISTS mileage_explanation_at           timestamptz,
    ADD COLUMN IF NOT EXISTS mileage_explanation_status       varchar(16),
    ADD COLUMN IF NOT EXISTS mileage_explanation_reviewed_at  timestamptz,
    ADD COLUMN IF NOT EXISTS mileage_explanation_reviewed_by  varchar(120),
    ADD COLUMN IF NOT EXISTS mileage_review_closed_at         timestamptz,
    ADD COLUMN IF NOT EXISTS mileage_review_closed_km         integer,
    ADD COLUMN IF NOT EXISTS mileage_review_closed_by         varchar(120),
    ADD COLUMN IF NOT EXISTS mileage_review_note              varchar(500);

ALTER TABLE listing.listing
    ADD CONSTRAINT listing_mileage_explanation_status_ck
        CHECK (mileage_explanation_status IS NULL OR mileage_explanation_status IN ('PENDING', 'ACCEPTED', 'REJECTED')),
    ADD CONSTRAINT listing_mileage_explanation_ck
        CHECK ((mileage_explanation IS NULL) = (mileage_explanation_status IS NULL));
