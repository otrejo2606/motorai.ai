-- V20: perceptual hash of photos (F2 design D5). dHash of 64 bits stored as bigint plus six indexed bands
-- (11, 11, 11, 11, 10 and 10 bits): two hashes at Hamming distance 5 or less share at least one band, so the band
-- lookup finds every match inside the default threshold. No new table (the audit columns already exist).
-- Photos confirmed before F2 keep a null hash until their first use or the backfill job.

ALTER TABLE media.media_object
    ADD COLUMN IF NOT EXISTS perceptual_hash bigint,
    ADD COLUMN IF NOT EXISTS phash_b0        integer,
    ADD COLUMN IF NOT EXISTS phash_b1        integer,
    ADD COLUMN IF NOT EXISTS phash_b2        integer,
    ADD COLUMN IF NOT EXISTS phash_b3        integer,
    ADD COLUMN IF NOT EXISTS phash_b4        integer,
    ADD COLUMN IF NOT EXISTS phash_b5        integer;

CREATE INDEX IF NOT EXISTS ix_media_object_phash_b0 ON media.media_object (phash_b0) WHERE perceptual_hash IS NOT NULL;
CREATE INDEX IF NOT EXISTS ix_media_object_phash_b1 ON media.media_object (phash_b1) WHERE perceptual_hash IS NOT NULL;
CREATE INDEX IF NOT EXISTS ix_media_object_phash_b2 ON media.media_object (phash_b2) WHERE perceptual_hash IS NOT NULL;
CREATE INDEX IF NOT EXISTS ix_media_object_phash_b3 ON media.media_object (phash_b3) WHERE perceptual_hash IS NOT NULL;
CREATE INDEX IF NOT EXISTS ix_media_object_phash_b4 ON media.media_object (phash_b4) WHERE perceptual_hash IS NOT NULL;
CREATE INDEX IF NOT EXISTS ix_media_object_phash_b5 ON media.media_object (phash_b5) WHERE perceptual_hash IS NOT NULL;

-- Backfill candidates: confirmed photos without hash.
CREATE INDEX IF NOT EXISTS ix_media_object_phash_pending ON media.media_object (kind, confirmed_at)
    WHERE perceptual_hash IS NULL AND status = 'CONFIRMED';
