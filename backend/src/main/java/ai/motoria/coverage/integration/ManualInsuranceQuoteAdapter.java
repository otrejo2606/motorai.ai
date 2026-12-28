package ai.motoria.coverage.integration;

import ai.motoria.coverage.domain.InsuranceQuote;
import ai.motoria.coverage.domain.InsuranceQuoteAdapterKind;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;

/**
 * Manual adapter (design D14, default in production until Broker Nexus is connected): the quote stays QUOTING and the
 * backoffice loads the options it receives from the broker. The portal tells the client «le avisamos».
 */
@ApplicationScoped
public class ManualInsuranceQuoteAdapter implements InsuranceQuotePort {

    @Override
    public InsuranceQuoteAdapterKind kind() {
        return InsuranceQuoteAdapterKind.MANUAL;
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public Submission submit(InsuranceQuote quote, Instant now) {
        return Submission.pending(null);
    }
}
