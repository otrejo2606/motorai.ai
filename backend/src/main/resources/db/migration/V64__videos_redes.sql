-- add-videos-redes: vertical videos (9:16) with an animated avatar for TikTok, Instagram and Facebook Reels and YouTube
-- Shorts. The backoffice writes the script per scene and records the voice of each scene; a separate worker renders
-- the MP4. Recordings and videos live in the private bucket under generated/social-videos/<id>/.

CREATE TABLE promotion.social_video (
    id            uuid          NOT NULL,
    kind          varchar(20)   NOT NULL,
    listing_id    uuid,
    avatar        varchar(20)   NOT NULL,
    voice         varchar(20)   NOT NULL,
    status        varchar(20)   NOT NULL,
    spec          text          NOT NULL,
    audio_keys    text,
    video_key     varchar(300),
    cover_key     varchar(300),
    duration_ms   integer,
    attempts      integer       NOT NULL DEFAULT 0,
    claimed_at    timestamptz,
    rendered_at   timestamptz,
    error         varchar(500),
    version       bigint        NOT NULL DEFAULT 0,
    created_at    timestamptz   NOT NULL,
    created_by    varchar(255)  NOT NULL,
    updated_at    timestamptz   NOT NULL,
    updated_by    varchar(255)  NOT NULL,
    CONSTRAINT social_video_pkey PRIMARY KEY (id),
    CONSTRAINT social_video_listing_fk FOREIGN KEY (listing_id) REFERENCES listing.listing (id),
    CONSTRAINT social_video_kind_ck CHECK (kind IN ('LISTING', 'TIPS')),
    CONSTRAINT social_video_listing_ck CHECK ((kind = 'LISTING') = (listing_id IS NOT NULL)),
    CONSTRAINT social_video_avatar_ck CHECK (avatar IN ('FOUNDER', 'MORA')),
    CONSTRAINT social_video_voice_ck CHECK (voice IN ('RECORDED', 'SYNTHETIC')),
    CONSTRAINT social_video_status_ck CHECK (status IN ('DRAFT', 'QUEUED', 'RENDERING', 'READY', 'FAILED')),
    CONSTRAINT social_video_attempts_ck CHECK (attempts >= 0)
);

CREATE INDEX ix_social_video_status ON promotion.social_video (status, updated_at);
CREATE INDEX ix_social_video_created ON promotion.social_video (created_at DESC);
