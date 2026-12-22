package ai.motoria.financing.service;

import ai.motoria.common.port.TransferCostPort.TransferCostQuote;
import ai.motoria.financing.domain.TransferTariff;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The single estimate of the transfer expenses, as the notarial file uses it (add-modulo-notarios D7): the tariff of
 * the Colegio de Abogados (D.E. 41457-JP art. 74 and 82, reformed by 43704-JP-MEIC) as seeded by V97, plus the
 * notary's per-file adjustment.
 */
class FinancingTransferCostAdapterTest {

    private static final TransferTariff TARIFF = new TransferTariff(LocalDate.of(2022, 10, 19), "Arancel CAB",
            TransferTariff.parse("11000000=2;16500000=1.5;33000000=1.25;*=1"), new BigDecimal("60500"),
            new BigDecimal("13"), new BigDecimal("2.5"), BigDecimal.ZERO, new BigDecimal("20000"),
            new BigDecimal("10000"));

    private static BigDecimal fees(String base) {
        return FinancingTransferCostAdapter.quote(TARIFF, new BigDecimal(base), null, null).referenceFees();
    }

    @Test
    void referenceFeesFollowTheBracketsAndTheMinimum() {
        assertEquals(new BigDecimal("200000"), fees("10000000"));
        assertEquals(new BigDecimal("471250"), fees("30000000"));
        assertEquals(new BigDecimal("327500"), fees("18500000"));
        assertEquals(new BigDecimal("60500"), fees("2000000"));
    }

    @Test
    void theQuoteOfTheMockupUsesTheHigherOfPriceAndFiscalValue() {
        TransferCostQuote quote = FinancingTransferCostAdapter.quote(TARIFF, new BigDecimal("18500000"),
                new BigDecimal("16900000"), null);

        assertEquals(new BigDecimal("18500000"), quote.base());
        assertEquals(new BigDecimal("327500"), quote.notaryFees());
        assertEquals(new BigDecimal("42575"), quote.vat());
        assertEquals(new BigDecimal("462500"), quote.transferTax());
        assertEquals(new BigDecimal("30000"), quote.registryAndStamps());
        assertEquals(new BigDecimal("862575"), quote.total());

        TransferCostQuote fiscal = FinancingTransferCostAdapter.quote(TARIFF, new BigDecimal("8000000"),
                new BigDecimal("10000000"), null);
        assertEquals(new BigDecimal("200000"), fiscal.notaryFees());
        assertEquals(new BigDecimal("250000"), fiscal.transferTax());
    }

    @Test
    void theNotaryAdjustmentReplacesTheFeesAndKeepsTheReference() {
        TransferCostQuote quote = FinancingTransferCostAdapter.quote(TARIFF, new BigDecimal("18500000"), null,
                new BigDecimal("250000"));

        assertEquals(new BigDecimal("327500"), quote.referenceFees());
        assertEquals(new BigDecimal("250000"), quote.notaryFees());
        assertEquals(new BigDecimal("32500"), quote.vat());
        assertEquals(new BigDecimal("775000"), quote.total());
    }
}
