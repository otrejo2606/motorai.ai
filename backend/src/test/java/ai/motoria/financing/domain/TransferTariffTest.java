package ai.motoria.financing.domain;

import ai.motoria.financing.domain.TransferTariff.Bracket;
import ai.motoria.financing.domain.TransferTariff.Breakdown;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** add-comparador-credito D4: notary fees by the brackets of the reference tariff (Decreto 41457-JP arts. 74, 82). */
class TransferTariffTest {

    static TransferTariff tariff() {
        return new TransferTariff(LocalDate.of(2022, 10, 19), "Decreto 41457-JP", TransferTariff.parse(
                "11000000=2;16500000=1.5;33000000=1.25;*=1"), new BigDecimal("60500"), new BigDecimal("13"),
                new BigDecimal("2.5"), BigDecimal.ZERO, new BigDecimal("20000"), new BigDecimal("10000"));
    }

    private static BigDecimal crc(String value) {
        return new BigDecimal(value).setScale(2);
    }

    @Test
    void feesFollowTheBracketsWithTheReferenceMinimum() {
        assertEquals(crc("200000"), tariff().notaryFees(new BigDecimal("10000000")));
        // 11 000 000 × 2 % + 5 500 000 × 1,5 % + 13 500 000 × 1,25 %
        assertEquals(crc("471250"), tariff().notaryFees(new BigDecimal("30000000")));
        assertEquals(crc("60500"), tariff().notaryFees(new BigDecimal("2000000")));
        // Above 33 000 000 the rest pays 1 %.
        assertEquals(crc("528750"), tariff().notaryFees(new BigDecimal("35000000")));
    }

    @Test
    void theEstimateAddsVatTaxRegistryAndStampsOnTheHigherValue() {
        Breakdown breakdown = tariff().estimate(new BigDecimal("10000000"), null);
        assertEquals(crc("200000"), breakdown.notaryFees());
        assertEquals(crc("26000"), breakdown.notaryVat());
        assertEquals(crc("250000"), breakdown.transferTax());
        assertEquals(crc("30000"), breakdown.registryAndStamps());
        assertEquals(crc("506000"), breakdown.total());
        // A fiscal value above the price becomes the base.
        Breakdown fiscal = tariff().estimate(new BigDecimal("8000000"), new BigDecimal("10000000"));
        assertEquals(crc("10000000"), fiscal.base());
        assertEquals(crc("506000"), fiscal.total());
    }

    @Test
    void bracketsAreValidatedAndRoundTripAsText() {
        List<Bracket> brackets = tariff().brackets();
        assertNull(TransferTariff.problem(brackets));
        assertEquals("11000000=2;16500000=1.5;33000000=1.25;*=1", TransferTariff.format(brackets));
        assertNotNull(TransferTariff.problem(List.of(new Bracket(new BigDecimal("100"), BigDecimal.ONE))));
        assertNotNull(TransferTariff.problem(List.of(new Bracket(new BigDecimal("200"), BigDecimal.ONE),
                new Bracket(new BigDecimal("100"), BigDecimal.ONE), new Bracket(null, BigDecimal.ONE))));
        assertNotNull(TransferTariff.problem(List.of()));
    }
}
