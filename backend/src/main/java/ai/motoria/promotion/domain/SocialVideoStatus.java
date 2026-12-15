package ai.motoria.promotion.domain;

/**
 * Life cycle of a video (add-videos-redes): DRAFT while the script and recordings are prepared, QUEUED until a worker takes it, RENDERING while it renders, then READY or FAILED.
 */
public enum SocialVideoStatus {
    DRAFT, QUEUED, RENDERING, READY, FAILED
}
