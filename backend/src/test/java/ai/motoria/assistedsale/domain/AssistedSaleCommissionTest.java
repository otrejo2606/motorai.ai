package ai.motoria.assistedsale.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * add-plan-maestro-comercial D6: 1 % for a private seller (100 to 500), 0.5 % for an agency (75 to 250), credit of 29
 * when the seller already paid a verification of that car, and 0 when the buyer is not attributable.
 */
class AssistedSaleCommissionTest {

    static final AssistedSaleTerms PRIVATE = new AssistedSaleTerms("2026-12-21", new BigDecimal("0.01"),
            new BigDecimal("100"), new BigDecimal("500"), "USD", 30, new BigDecimal("29"));
    static final AssistedSaleTerms DEALER = new AssistedSaleTerms("2026-12-21", new BigDecimal("0.005"),
            new BigDecimal("75"), new BigDecimal("250"), "USD", 30, new BigDecimal("29"));

    private static BigDecimal commission(String price, AssistedSaleTerms terms, boolean attributed, boolean credit) {
        return AssistedSaleCommission.compute(new BigDecimal(price), terms, attributed, credit).commission();
    }

    @Test
    void theExampleOfThePlan() {
        assertEquals(new BigDecimal("200.00"), commission("20000", PRIVATE, true, false));
        assertEquals(new BigDecimal("171.00"), commission("20000", PRIVATE, true, true));
    }

    @Test
    void privateSellerMinimumAndMaximum() {
        assertEquals(new BigDecimal("100.00"), commission("5000", PRIVATE, true, false), "1 % = 50, minimum 100");
        assertEquals(new BigDecimal("100.00"), commission("10000", PRIVATE, true, false), "exactly the minimum");
        assertEquals(new BigDecimal("100.01"), commission("10001", PRIVATE, true, false), "just above the minimum");
        assertEquals(new BigDecimal("500.00"), commission("50000", PRIVATE, true, false), "exactly the maximum");
        assertEquals(new BigDecimal("500.00"), commission("80000", PRIVATE, true, false), "1 % = 800, maximum 500");
    }

    @Test
    void agencyMinimumAndMaximum() {
        assertEquals(new BigDecimal("100.00"), commission("20000", DEALER, true, false), "0.5 %");
        assertEquals(new BigDecimal("75.00"), commission("8000", DEALER, true, false), "0.5 % = 40, minimum 75");
        assertEquals(new BigDecimal("250.00"), commission("90000", DEALER, true, false), "0.5 % = 450, maximum 250");
        assertEquals(new BigDecimal("71.00"), commission("20000", DEALER, true, true), "100 - 29");
    }

    @Test
    void theCreditAppliesAfterTheMinimumAndNeverGoesBelowZero() {
        assertEquals(new BigDecimal("71.00"), commission("3000", PRIVATE, true, true), "minimum 100 - 29");
        assertEquals(new BigDecimal("471.00"), commission("90000", PRIVATE, true, true), "maximum 500 - 29");
        AssistedSaleTerms small = new AssistedSaleTerms("v", new BigDecimal("0.01"), BigDecimal.ZERO, new BigDecimal("20"),
                "USD", 30, new BigDecimal("29"));
        AssistedSaleCommission.Result result = AssistedSaleCommission.compute(new BigDecimal("5000"), small, true, true);
        assertEquals(new BigDecimal("20.00"), result.credit());
        assertEquals(new BigDecimal("0.00"), result.commission());
    }

    @Test
    void notAttributableMeansZeroEvenWithCredit() {
        AssistedSaleCommission.Result result = AssistedSaleCommission.compute(new BigDecimal("20000"), PRIVATE, false,
                true);
        assertEquals(new BigDecimal("0.00"), result.gross());
        assertEquals(new BigDecimal("0.00"), result.credit());
        assertEquals(new BigDecimal("0.00"), result.commission());
    }

    @Test
    void colonesAreConvertedWithTheReferenceRate() {
        BigDecimal usd = AssistedSaleCommission.toFeeCurrency(new BigDecimal("10100000"), "CRC", "USD",
                new BigDecimal("505"));
        assertEquals(new BigDecimal("20000.00"), usd);
        assertEquals(new BigDecimal("200.00"), commission(usd.toPlainString(), PRIVATE, true, false));
        assertEquals(new BigDecimal("20000"), AssistedSaleCommission.toFeeCurrency(new BigDecimal("20000"), "USD", "USD",
                null));
        assertThrows(IllegalArgumentException.class, () -> AssistedSaleCommission.toFeeCurrency(BigDecimal.TEN, "CRC",
                "USD", null));
    }

    @Test
    void invalidPriceOrTermsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> commission("0", PRIVATE, true, false));
        assertThrows(IllegalArgumentException.class, () -> new AssistedSaleTerms("v", new BigDecimal("1.5"),
                BigDecimal.ONE, BigDecimal.TEN, "USD", 30, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new AssistedSaleTerms("v", new BigDecimal("0.01"),
                BigDecimal.TEN, BigDecimal.ONE, "USD", 30, BigDecimal.ZERO));
    }
}
