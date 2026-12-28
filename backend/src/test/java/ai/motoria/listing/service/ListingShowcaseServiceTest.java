package ai.motoria.listing.service;

import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-gama-alta-coleccion: showcase conditions and the segment flags written by the high-end module. */
class ListingShowcaseServiceTest {

    @Test
    void eachSegmentAndQuickTypeIsACondition() {
        assertEquals("l.status = :published and l.highEnd = true and l.collection = false",
                ListingShowcaseService.where(ListingShowcaseService.Segment.HIGH_END, null));
        assertEquals("l.status = :published and l.collection = true and l.mileage < :lowMileage",
                ListingShowcaseService.where(ListingShowcaseService.Segment.COLLECTION,
                        ListingShowcaseService.ShowcaseType.LOW_MILEAGE));
        assertTrue(ListingShowcaseService.where(ListingShowcaseService.Segment.HIGH_END,
                ListingShowcaseService.ShowcaseType.HYBRID_ELECTRIC).endsWith("l.fuel in (:electrified)"));
    }

    @Test
    void priceOnRequestOnlyHidesThePriceOfAPremiumListing() {
        Listing listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR,
                "BMW X5 2022", "d", new BigDecimal("52000000"), "CRC", 24_500);
        assertFalse(listing.applySegment(false, false, true), "not high-end: nothing to hide");
        assertFalse(listing.isPriceOnRequest(), "not high-end: the price stays public");
        assertTrue(listing.applySegment(true, false, true));
        assertTrue(listing.isPriceOnRequest());
        assertFalse(listing.applySegment(true, false, true), "nothing changed");
        assertEquals(null, ai.motoria.listing.mapper.ListingMapperAccess.publicPrice(listing));
    }
}
