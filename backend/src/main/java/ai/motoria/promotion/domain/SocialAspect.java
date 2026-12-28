package ai.motoria.promotion.domain;

/**
 * Image format of a post: 4:5 for the Instagram and Facebook feed, 9:16 for TikTok photo posts.
 */
public enum SocialAspect {
    PORTRAIT(1080, 1350),
    VERTICAL(1080, 1920);

    private final int width;
    private final int height;

    SocialAspect(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }
}
