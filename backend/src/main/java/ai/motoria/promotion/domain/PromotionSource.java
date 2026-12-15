package ai.motoria.promotion.domain;

/**
 * Where a featured placement comes from (add-captacion-mercado D8): bought, the welcome gift for the first listing, a
 * referral credit or included with a partner certificate. Only PAID carries a fee.
 */
public enum PromotionSource {
    PAID,
    WELCOME,
    REFERRAL,
    CERTIFICATION
}
