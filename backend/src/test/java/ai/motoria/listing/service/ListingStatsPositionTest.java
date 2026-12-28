package ai.motoria.listing.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ListingStatsPositionTest {

    @Test
    void placesThePriceInTheRecommendedRange() {
        assertEquals(50, ListingStatsService.position(BigDecimal.valueOf(15), BigDecimal.TEN, BigDecimal.valueOf(20)));
        assertEquals(120, ListingStatsService.position(BigDecimal.valueOf(22), BigDecimal.TEN, BigDecimal.valueOf(20)));
        assertNull(ListingStatsService.position(BigDecimal.ONE, null, BigDecimal.TEN));
        assertNull(ListingStatsService.position(BigDecimal.ONE, BigDecimal.TEN, BigDecimal.TEN));
    }

    @Test
    void onlyAWorkshopCertificateIncludesAFeaturedPlacement() {
        org.junit.jupiter.api.Assertions.assertFalse(ListingCertificationService.includesFeaturedPlacement(
                ai.motoria.listing.domain.CertificationLevel.AI_INSPECTED));
        org.junit.jupiter.api.Assertions.assertTrue(ListingCertificationService.includesFeaturedPlacement(
                ai.motoria.listing.domain.CertificationLevel.PARTNER_INSPECTED));
        org.junit.jupiter.api.Assertions.assertTrue(ListingCertificationService.includesFeaturedPlacement(
                ai.motoria.listing.domain.CertificationLevel.MOTORIA_CERTIFIED));
    }

    @Test
    void formatsMoneyForTheMessages() {
        assertEquals("₡8.500.000", ListingAvailabilityService.money(new BigDecimal("8500000"), "CRC")
                .replace(' ', '.').replace(' ', '.'));
        assertEquals("$18", ListingAvailabilityService.money(new BigDecimal("18"), "USD"));
    }
}
