-- Variantes del avatar del fundador para los videos de redes: se elige por video.
ALTER TABLE promotion.social_video DROP CONSTRAINT social_video_avatar_ck;
ALTER TABLE promotion.social_video ADD CONSTRAINT social_video_avatar_ck
    CHECK (avatar IN ('FOUNDER', 'FOUNDER_PETROL', 'FOUNDER_BEIGE', 'MORA'));
