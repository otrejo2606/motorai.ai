package ai.motoria.coverage.integration;

import ai.motoria.coverage.domain.InsuranceQuote;
import ai.motoria.coverage.domain.InsuranceQuoteAdapterKind;
import ai.motoria.coverage.domain.InsuranceQuoteOption;

import java.time.Instant;
import java.util.List;

/**
 * Who quotes an online insurance quote (add-respaldo-aliados, design D14), chosen by
 * {@code motoria.coverage.insurance-quote.adapter}. The flow is asynchronous-compatible: {@link #submit} may answer
 * with the options at once (the simulator) or with none, and the options arrive later (Broker Nexus by webhook, or the
 * backoffice by hand). Called inside the transaction that creates the quote.
 */
public interface InsuranceQuotePort {

    InsuranceQuoteAdapterKind kind();

    /** Whether it can quote now (Broker Nexus needs the OmniaBrain integration on). */
    boolean available();

    /**
     * Sends the quote.
     *
     * @throws RuntimeException when the adapter cannot quote; the quote is then marked FAILED
     */
    Submission submit(InsuranceQuote quote, Instant now);

    /** What the adapter answered: options now (may be empty) and its own reference, if any. */
    record Submission(List<InsuranceQuoteOption.Data> options, String reference) {

        public static Submission pending(String reference) {
            return new Submission(List.of(), reference);
        }

        public boolean immediate() {
            return options != null && !options.isEmpty();
        }
    }
}
