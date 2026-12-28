package ai.motoria.coverage.service;

import ai.motoria.common.port.ExternalInsuranceQuotePort;
import ai.motoria.coverage.domain.InsuranceCoverage;
import ai.motoria.coverage.domain.InsuranceQuoteOption;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Answers of Broker Nexus that arrive through OmniaBrain's webhook (add-respaldo-aliados D14): the options of a quote, or
 * that it could not quote. They go through the same rules as the backoffice.
 * <p>
 * TODO(Broker Nexus): confirm the coverage codes and whether the validity always comes; until then unknown coverage
 * codes are dropped and a missing validity takes the configured days.
 */
@ApplicationScoped
public class OmniaBrainInsuranceQuoteAdapter implements ExternalInsuranceQuotePort {

    @Inject
    InsuranceQuoteService quotes;

    @Inject
    CoverageSettings settings;

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void quoteReady(String quoteCode, String externalReference, List<QuoteOption> options) {
        Instant fallbackValidity = Instant.now().plus(Duration.ofDays(settings.quoteValidityDays()));
        List<InsuranceQuoteOption.Data> data = options.stream().map(option -> {
            Set<InsuranceCoverage> coverages = InsuranceCoverage.parse(option.coverages() == null ? null
                    : String.join(",", option.coverages()));
            return new InsuranceQuoteOption.Data(option.insurer(), option.product(), option.annualPremium(),
                    option.monthlyPremium(), option.currency(), coverages, option.deductible(), option.conditions(),
                    option.validUntil() == null ? fallbackValidity : option.validUntil(), option.externalOptionId());
        }).toList();
        quotes.quoteReady(quoteCode, externalReference, data);
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void quoteFailed(String quoteCode, String reason) {
        quotes.quoteFailed(quoteCode, reason == null || reason.isBlank() ? "El cotizador no pudo cotizar" : reason);
    }
}
