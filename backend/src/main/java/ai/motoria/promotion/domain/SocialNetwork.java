package ai.motoria.promotion.domain;

/**
 * Networks where Motoria publishes from its own accounts (add-promocion-redes, design D3).
 */
public enum SocialNetwork {
    INSTAGRAM(SocialAspect.PORTRAIT),
    FACEBOOK(SocialAspect.PORTRAIT),
    TIKTOK(SocialAspect.VERTICAL);

    private final SocialAspect aspect;

    SocialNetwork(SocialAspect aspect) {
        this.aspect = aspect;
    }

    public SocialAspect aspect() {
        return aspect;
    }
}
