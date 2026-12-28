package ai.motoria.coverage.integration;

import ai.motoria.common.port.OmniaBrainEventsPort;
import ai.motoria.coverage.domain.InsuranceQuote;
import ai.motoria.coverage.domain.InsuranceQuoteAdapterKind;
import ai.motoria.coverage.service.CoverageSettings;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.List;

/**
 * Broker Nexus, OmniaBrain's broker (design D14). Skeleton until its documentation arrives: the quote goes out as
 * {@code insurance.quote.requested} through OmniaBrain's signed outbox (in the same transaction as the quote) and the
 * options come back by OmniaBrain's webhook as {@code insurance.quote.ready} (or {@code insurance.quote.failed}).
 * <p>
 * TODO(Broker Nexus): map the request fields, the insurer/option identifiers and the coverage codes to Broker Nexus'
 * schema once the documentation arrives; confirm whether it answers synchronously (then return the options here).
 */
@ApplicationScoped
public class BrokerNexusInsuranceQuoteAdapter implements InsuranceQuotePort {

    @Inject
    OmniaBrainEventsPort omniaBrain;

    @Inject
    CoverageSettings settings;

    @Override
    public InsuranceQuoteAdapterKind kind() {
        return InsuranceQuoteAdapterKind.BROKERNEXUS;
    }

    /** Without the OmniaBrain integration nothing would leave Motoria: the portal offers the contact instead. */
    @Override
    public boolean available() {
        return omniaBrain.enabled();
    }

    @Override
    public Submission submit(InsuranceQuote quote, Instant now) {
        if (!omniaBrain.enabled()) {
            throw new IllegalStateException("The OmniaBrain integration is disabled");
        }
        omniaBrain.requestInsuranceQuote(request(quote, settings.brokerName()));
        return Submission.pending(null);
    }

    /** TODO(Broker Nexus): provisional field names (see {@link OmniaBrainEventsPort.InsuranceQuoteRequest}). */
    static OmniaBrainEventsPort.InsuranceQuoteRequest request(InsuranceQuote quote, String broker) {
        List<String> coverages = quote.getCoverages().stream().map(Enum::name).toList();
        return new OmniaBrainEventsPort.InsuranceQuoteRequest(quote.getId(), quote.getCode(), broker,
                quote.getVehiclePlate(), quote.getVehicleBrand(), quote.getVehicleModel(), quote.getVehicleYear(),
                quote.getVehicleType().name(), quote.getVehicleUse().name(), quote.getInsuredValue(),
                quote.getCurrency(), quote.getHolderName(), quote.getHolderIdType().name(),
                quote.getHolderIdNumber(), quote.getHolderBirthDate(), quote.getHolderProvince().name(),
                quote.getHolderPhone(), quote.getHolderEmail(), coverages, quote.getDeductiblePreference().name(),
                quote.getConsentVersion(), quote.getConsentedAt(), quote.getRequestedAt());
    }
}
