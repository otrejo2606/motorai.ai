package ai.motoria.promotion.domain;

/**
 * Featured placement plans (add-promocion-redes, design D2). The fee of each one is configuration.
 */
public enum PromotionPlan {
    FEATURED_7(7, "featured-7"),
    FEATURED_15(15, "featured-15");

    private final int days;
    private final String configKey;

    PromotionPlan(int days, String configKey) {
        this.days = days;
        this.configKey = configKey;
    }

    public int days() {
        return days;
    }

    public String configKey() {
        return configKey;
    }
}
