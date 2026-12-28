package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Answers of Broker Nexus (OmniaBrain's broker) to an online insurance quote (add-respaldo-aliados D14,
 * add-integracion-omniabrain), implemented by the coverage module. They arrive at OmniaBrain's signed webhook as
 * {@code insurance.quote.ready} and {@code insurance.quote.failed}.
 * <p>
 * TODO(Broker Nexus): the field names of {@link QuoteOption} are provisional until Broker Nexus' documentation arrives;
 * only the mapping in {@code InboundEventProcessor} should change then.
 */
public interface ExternalInsuranceQuotePort {

    /**
     * The options of the quote {@code quoteCode} (MOT-C-XXXXX) arrived.
     *
     * @throws java.util.NoSuchElementException if the quote does not exist
     * @throws IllegalStateException if the quote is no longer waiting for options
     * @throws IllegalArgumentException if an option is not valid
     */
    void quoteReady(String quoteCode, String externalReference, List<QuoteOption> options);

    /** Broker Nexus could not quote: the client is offered the contact with the broker. */
    void quoteFailed(String quoteCode, String reason);

    record QuoteOption(String insurer, String product, BigDecimal annualPremium, BigDecimal monthlyPremium,
                       String currency, List<String> coverages, String deductible, String conditions,
                       Instant validUntil, String externalOptionId) {
    }
}
