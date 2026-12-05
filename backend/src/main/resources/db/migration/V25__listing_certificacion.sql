-- V25: certification level on the listing (add-inspeccion-ia-certificacion design D3, D9 and D10). trust_level
-- (registry) does not change; the certification is copied from listing.certification.completed with a numeric rank
-- for sorting and its validity. Existing listings get rank 0 (not certified) through the column default, so no row is
-- rewritten and the audit columns stay untouched. No new table.

ALTER TABLE listing.listing
    ADD COLUMN IF NOT EXISTS certification_id    uuid,
    ADD COLUMN IF NOT EXISTS inspection_id       uuid,
    ADD COLUMN IF NOT EXISTS certification_level varchar(30),
    ADD COLUMN IF NOT EXISTS certification_rank  integer NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS certified_until     timestamptz;

ALTER TABLE listing.listing
    ADD CONSTRAINT listing_certification_level_ck CHECK (certification_level IS NULL
        OR certification_level IN ('AI_INSPECTED', 'PARTNER_INSPECTED', 'MOTORIA_CERTIFIED')),
    ADD CONSTRAINT listing_certification_rank_ck CHECK (certification_rank BETWEEN 0 AND 3);

-- Public search (add-busqueda-dinamica, V13): the RELEVANCE order is now certification_rank DESC, trust_level DESC,
-- published_at DESC NULLS LAST, id (ListingSearchSql.orderBy). The partial index of V13 no longer serves it, so it is
-- replaced by one with the same name and the new leading column.
DROP INDEX IF EXISTS listing.ix_listing_published_relevance;
CREATE INDEX ix_listing_published_relevance
    ON listing.listing (certification_rank DESC, trust_level DESC, published_at DESC NULLS LAST, id)
    WHERE status = 'PUBLISHED';

-- Certification filter of the search and its facet (certification_rank >= :minCertificationRank AND
-- certified_until > CURRENT_TIMESTAMP). The predicate is only status = 'PUBLISHED': the rank comes as a bind
-- parameter, so a generic plan could not prove an extra predicate on the rank (rank above zero) and would skip
-- the index.
CREATE INDEX IF NOT EXISTS ix_listing_published_certification
    ON listing.listing (certification_rank, certified_until)
    WHERE status = 'PUBLISHED';
