package ai.motoria.common.port;

import java.math.BigDecimal;

/**
 * Expenses of the notarial transfer of a vehicle (add-modulo-notarios D7), in colones: notary fees by the REFERENCE
 * tariff of the Colegio de Abogados y Abogadas (Decreto 41457-JP art. 74 and 82, reformed by 43704-JP-MEIC), VAT on the
 * fees, transfer tax and registry fees and stamps (configurable estimates). Implemented once, in financing, over the
 * versioned tariff of add-comparador-credito ({@code FinancingTransferCostAdapter}); notary only adds the per-file
 * fee adjustment. Returns null when there is no tariff in force.
 */
public interface TransferCostPort {

    /**
     * @param price       sale price in colones
     * @param fiscalValue fiscal value in colones, or null when unknown (then the base is the price)
     * @param feeOverride fees agreed by the notary for this file (the tariff is a reference), or null
     */
    TransferCostQuote quote(String countryCode, BigDecimal price, BigDecimal fiscalValue, BigDecimal feeOverride);

    /**
     * @param referenceFees fees by the reference tariff; {@code notaryFees} differs only when the notary adjusted them
     */
    record TransferCostQuote(BigDecimal base, BigDecimal referenceFees, BigDecimal notaryFees, BigDecimal vatPct,
                             BigDecimal vat, BigDecimal transferTaxPct, BigDecimal transferTax,
                             BigDecimal registryAndStamps, BigDecimal total, String source) {
    }
}
