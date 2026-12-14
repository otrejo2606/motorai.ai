package ai.motoria.promotion.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-promocion-redes: nothing is published without a person approving it, and new images need a new approval.
 */
class SocialPostTest {

    private static SocialPost draft() {
        SocialPost post = SocialPost.pendingRender(UUID.randomUUID(), UUID.randomUUID(), SocialNetwork.INSTAGRAM, "Hola");
        post.rendered(List.of("https://cdn/a.jpg", "https://cdn/b.jpg"));
        return post;
    }

    @Test
    void aPendingPostCannotBeApprovedNorPublished() {
        SocialPost post = SocialPost.pendingRender(UUID.randomUUID(), null, SocialNetwork.TIKTOK, "Hola");
        assertThrows(IllegalStateException.class, () -> post.approve("reviewer", Instant.now()));
        assertFalse(post.canPublish());
        assertThrows(IllegalStateException.class, () -> post.published("meta", "1", null, Instant.now()));
    }

    @Test
    void aDraftIsPublishedOnlyAfterApproval() {
        SocialPost post = draft();
        assertFalse(post.canPublish());
        post.editCaption("  Nuevo texto  ");
        assertEquals("Nuevo texto", post.getCaption());
        post.approve("reviewer", Instant.now());
        assertTrue(post.canPublish());
        assertThrows(IllegalStateException.class, () -> post.editCaption("otro"));
        post.published("meta:reviewer", "123", "https://instagram.com/p/x", Instant.now());
        assertEquals(SocialPostStatus.PUBLISHED, post.getStatus());
        assertFalse(post.canPublish());
    }

    @Test
    void aFailedPublicationCanBeRetriedButNewImagesNeedANewApproval() {
        SocialPost post = draft();
        post.approve("reviewer", Instant.now());
        post.publishFailed("HTTP 400");
        assertEquals(SocialPostStatus.FAILED, post.getStatus());
        assertTrue(post.canPublish());
        post.rendered(List.of("https://cdn/c.jpg"));
        assertEquals(SocialPostStatus.DRAFT, post.getStatus());
        assertNull(post.getReviewedBy());
        assertFalse(post.canPublish());
    }

    @Test
    void aRejectedPostIsFinal() {
        SocialPost post = draft();
        post.reject("reviewer", "Foto borrosa", Instant.now());
        assertEquals("Foto borrosa", post.getRejectionReason());
        assertThrows(IllegalStateException.class, () -> post.approve("reviewer", Instant.now()));
        assertFalse(post.canRender());
    }

    @Test
    void aCaptionLongerThanTheLimitIsRefused() {
        SocialPost post = draft();
        assertThrows(IllegalArgumentException.class, () -> post.editCaption("x".repeat(SocialPost.MAX_CAPTION + 1)));
    }
}
