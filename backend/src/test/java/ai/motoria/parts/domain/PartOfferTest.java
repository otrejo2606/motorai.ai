package ai.motoria.parts.domain;

import ai.motoria.common.domain.TireSize;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-marketplace-accesorios: rules of a product, compatibility, stock and the «precio por 4 instaladas». */
class PartOfferTest {

    private static final UUID STORE = UUID.randomUUID();
    private static final UUID BRAND = UUID.randomUUID();

    @Test
    void installedAtTheStoreAddsInstallationOfFourAndOneAlignment() {
        PartOffer offer = PartsTestData.offer(STORE, BRAND, 98_500, true);
        OfferPricing.SetPrice set = OfferPricing.installedSet(offer, BigDecimal.valueOf(30_000));
        // 4 × 98 500 + 4 × 2 500 + 5 000
        assertEquals(new BigDecimal("409000"), set.amount());
        assertEquals(OfferPricing.Mode.STORE, set.mode());
    }

    @Test
    void withoutInstallationAddsThePartnerEstimate() {
        PartOffer offer = PartsTestData.offer(STORE, BRAND, 62_300, false);
        OfferPricing.SetPrice set = OfferPricing.installedSet(offer, BigDecimal.valueOf(30_000));
        assertEquals(new BigDecimal("279200"), set.amount());
        assertEquals(OfferPricing.Mode.PARTNER_ESTIMATE, set.mode());
    }

    @Test
    void validatesTheData() {
        OfferData base = PartsTestData.tire(BRAND, 50_000, true, TireUsage.AT, "Heredia", null);
        assertThrows(IllegalArgumentException.class, () -> PartOffer.create(STORE, copy(base, BigDecimal.ZERO,
                true, base.condition(), null)), "price");
        assertThrows(IllegalArgumentException.class, () -> PartOffer.create(STORE, copy(base, BigDecimal.TEN,
                false, base.condition(), null)), "delivery");
        assertThrows(IllegalArgumentException.class, () -> PartOffer.create(STORE, copy(base, BigDecimal.TEN,
                true, ProductCondition.REFURBISHED, null)), "a refurbished product declares its warranty");
        PartOffer.create(STORE, copy(base, BigDecimal.TEN, true, ProductCondition.REFURBISHED, 6));
        assertThrows(IllegalArgumentException.class,
                () -> TireSpec.of(new TireSize(225, 55, 18), 98, "X", TireUsage.HT, 2026, 2026));
        assertThrows(IllegalArgumentException.class,
                () -> TireSpec.of(new TireSize(225, 55, 18), 98, "V", TireUsage.HT, 2027, 2026));
    }

    private static OfferData copy(OfferData base, BigDecimal price, boolean delivery, ProductCondition condition,
                                  Integer warranty) {
        return new OfferData(base.category(), condition, base.brandId(), base.line(), null, base.tire(),
                base.attributes(), true, List.of(), List.of(), warranty, price, 1, delivery, false, false, null, null,
                null, "Heredia", "Heredia", null);
    }

    @Test
    void compatibilityByMakeModelAndYears() {
        PartOffer outlander = PartsTestData.item(STORE, "audio", 90_000, false, List.of(
                new VehicleFit("mitsubishi", "MITSUBISHI.OUTLANDER", 2013, 2021), new VehicleFit("TOYOTA", null, null,
                        null)));
        assertTrue(outlander.fits("MITSUBISHI", "MITSUBISHI.OUTLANDER", 2016));
        assertFalse(outlander.fits("MITSUBISHI", "MITSUBISHI.OUTLANDER", 2022));
        assertFalse(outlander.fits("MITSUBISHI", "MITSUBISHI.MONTERO", 2016));
        assertTrue(outlander.fits("TOYOTA", "TOYOTA.COROLLA", 2019), "every model of the make");
        assertTrue(PartsTestData.item(STORE, "limpieza", 9_000, true, List.of()).fits("KIA", null, null));
        assertThrows(IllegalArgumentException.class, () -> new VehicleFit("TOYOTA", "HONDA.CIVIC", null, null));
        assertThrows(IllegalArgumentException.class, () -> new VehicleFit("TOYOTA", null, 2020, 2010));
    }

    @Test
    void stockIsHeldAndReleased() {
        PartOffer offer = PartsTestData.offer(STORE, BRAND, 70_000, true);
        assertTrue(offer.takeStock(4));
        assertEquals(16, offer.getStock());
        assertFalse(offer.takeStock(17));
        offer.releaseStock(4);
        assertEquals(20, offer.getStock());
    }

    @Test
    void theStorePausesButOnlyTheBackofficeLiftsABlock() {
        PartOffer offer = PartsTestData.offer(STORE, BRAND, 70_000, true);
        offer.pause();
        assertEquals(OfferStatus.PAUSED, offer.getStatus());
        offer.activate();
        offer.block("Precio engañoso");
        assertThrows(IllegalStateException.class, offer::activate);
        offer.unblock();
        assertEquals(OfferStatus.PAUSED, offer.getStatus());
    }

    @Test
    void sponsorshipHasAPeriod() {
        PartOffer offer = PartsTestData.offer(STORE, BRAND, 70_000, true);
        LocalDate today = LocalDate.of(2026, 12, 22);
        offer.sponsor(today.minusDays(1), today.plusDays(10));
        assertTrue(offer.sponsoredOn(today));
        assertFalse(offer.sponsoredOn(today.plusDays(11)));
        assertThrows(IllegalArgumentException.class, () -> offer.sponsor(today, today.minusDays(1)));
        offer.endSponsorship();
        assertFalse(offer.sponsoredOn(today));
    }
}
