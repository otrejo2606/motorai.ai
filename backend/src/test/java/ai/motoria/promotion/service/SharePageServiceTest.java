package ai.motoria.promotion.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.ListingPromotionPort;
import ai.motoria.common.port.ListingPromotionSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * add-promocion-redes D1: the link preview shows only public data, escaped, and nothing for unpublished listings.
 */
class SharePageServiceTest {

    private final ListingPromotionPort listingPort = mock(ListingPromotionPort.class);
    private SharePageService service;

    @BeforeEach
    void setUp() {
        service = new SharePageService();
        service.listingPort = listingPort;
        service.settings = PromotionFixtures.settings();
    }

    @Test
    void thePreviewCarriesOpenGraphTagsWithTheFrontPhoto() {
        UUID id = UUID.randomUUID();
        when(listingPort.find(id)).thenReturn(Optional.of(
                PromotionFixtures.listing(id, UUID.randomUUID(), ListingStatus.PUBLISHED, null)));

        String html = service.listingPage(id).orElseThrow();

        assertTrue(html.contains("<meta property=\"og:title\" content=\"Toyota Corolla 2021 | Motoria\">"));
        assertTrue(html.contains("og:image\" content=\"https://cdn.motoria.test/public/front.jpg\""));
        assertTrue(html.contains("og:url\" content=\"https://motoriacr.com/listings/" + id + "\""));
        assertTrue(html.contains("₡11 450 000 · 2021 · 45 000 km"));
        assertFalse(html.contains("vin.jpg"));
    }

    @Test
    void textFromTheSellerIsEscaped() {
        UUID id = UUID.randomUUID();
        ListingPromotionSnapshot listing = new ListingPromotionSnapshot(id, UUID.randomUUID(), ListingStatus.PUBLISHED,
                "CR", "\"><script>alert(1)</script>", "X", "Y", null, null, new BigDecimal("1"), "CRC", null, null,
                null, null, null, List.of(new ListingPromotionSnapshot.Photo("FRONT", UUID.randomUUID(),
                "javascript:alert(1)")));
        when(listingPort.find(id)).thenReturn(Optional.of(listing));

        String html = service.listingPage(id).orElseThrow();

        assertFalse(html.contains("<script>"));
        assertTrue(html.contains("&quot;&gt;&lt;script&gt;"));
        assertFalse(html.contains("javascript:"));
    }

    @Test
    void anUnpublishedListingHasNoPreview() {
        UUID id = UUID.randomUUID();
        when(listingPort.find(id)).thenReturn(Optional.of(
                PromotionFixtures.listing(id, UUID.randomUUID(), ListingStatus.SOLD, null)));
        assertTrue(service.listingPage(id).isEmpty());
        assertTrue(service.notFoundPage().contains("https://motoriacr.com/"));
    }
}
