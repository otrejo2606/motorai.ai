package ai.motoria.promotion.domain;

/**
 * Life of a post (add-promocion-redes, design D3): nothing leaves Motoria without a person approving it.
 */
public enum SocialPostStatus {
    PENDING_RENDER,
    DRAFT,
    APPROVED,
    PUBLISHED,
    REJECTED,
    FAILED
}
