package ai.motoria.coverage.service;

import ai.motoria.common.port.CreditApplicationPort;
import ai.motoria.common.port.OmniaBrainEventsPort;
import ai.motoria.coverage.domain.Agreement;
import ai.motoria.coverage.domain.AttributionEvent;
import ai.motoria.coverage.domain.AttributionKind;
import ai.motoria.coverage.domain.AttributionPolicy;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.domain.RemunerationCalculator;
import ai.motoria.coverage.domain.RemunerationRule;
import ai.motoria.coverage.domain.RuleEvent;
import ai.motoria.coverage.repository.AgreementRepository;
import ai.motoria.coverage.repository.AttributionEventRepository;
import ai.motoria.coverage.repository.PartnerRequestRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Records the remunerable events of a request (design D5 and D6). Financing events are measured with amount zero: the
 * bank pays under its agreement in the financing module (add-estudio-crediticio D12). Each request has at most one contact and one closing;
 * the closing discounts the advance already recognized for the contact when the agreement says so.
 */
@ApplicationScoped
public class AttributionService {

    @Inject
    AttributionEventRepository events;

    @Inject
    AgreementRepository agreements;

    @Inject
    PartnerRequestRepository requests;

    @Inject
    OmniaBrainEventsPort omniaBrain;

    @Inject
    CoverageSettings settings;

    @Inject
    CreditApplicationPort creditPort;

    public void contact(PartnerRequest request, Instant at) {
        if (request.getContactType() == null || events.find(request.getId(), AttributionKind.CONTACT).isPresent()) {
            return;
        }
        Agreement agreement = agreement(request);
        AttributionPolicy.Decision decision = AttributionPolicy.evaluate(request.getAttributionUntil(), at,
                request.isPriorCustomer(), false, agreement);
        BigDecimal amount = !remunerable(request, agreement) ? BigDecimal.ZERO
                : RemunerationCalculator.contact(rules(agreement), request.getContactType());
        record(AttributionEvent.record(request, AttributionKind.CONTACT, request.getContactType(), null,
                agreement == null ? null : agreement.getCurrency(), decision, amount, at));
    }

    /** A policy issued, a warranty activated or a loan disbursed: the base is the premium, plan price or disbursement. */
    public void closing(PartnerRequest request, BigDecimal base, String currency, Instant at) {
        if (events.find(request.getId(), AttributionKind.CLOSING).isPresent()) {
            return;
        }
        Agreement agreement = agreement(request);
        boolean duplicate = requests.coveredSiblingExists(request);
        AttributionPolicy.Decision decision = AttributionPolicy.evaluate(request.getAttributionUntil(), at,
                request.isPriorCustomer(), duplicate, loanInsuranceWithoutEvidence(request, at), agreement);
        BigDecimal advance = events.find(request.getId(), AttributionKind.CONTACT)
                .filter(AttributionEvent::isAttributable).map(AttributionEvent::getExpectedAmount)
                .orElse(BigDecimal.ZERO);
        BigDecimal amount = !remunerable(request, agreement) ? BigDecimal.ZERO
                : RemunerationCalculator.closing(rules(agreement), base, advance);
        record(AttributionEvent.record(request, AttributionKind.CLOSING, RuleEvent.CLOSING, base, currency,
                decision, amount, at));
    }

    /** An issued policy or active warranty was annulled: the closing is given back in the reconciliation. */
    public void cancellation(PartnerRequest request, Instant at) {
        events.find(request.getId(), AttributionKind.CLOSING).filter(AttributionEvent::isAttributable)
                .ifPresent(closing -> record(AttributionEvent.record(request, AttributionKind.CANCELLATION,
                        RuleEvent.CLOSING, closing.getBaseAmount(), closing.getCurrency(),
                        new AttributionPolicy.Decision(true, null), closing.getExpectedAmount(), at)));
    }

    /**
     * Stores the event and reports it to OmniaBrain in the same transaction (add-integracion-omniabrain D5): OmniaBrain
     * applies the agreement, invoices the partner and reconciles; nothing is sent while the integration is disabled.
     */
    private void record(AttributionEvent event) {
        events.persist(event);
        omniaBrain.reportAttribution(new OmniaBrainEventsPort.AttributionReport(event.getId(), event.getRequestId(),
                event.getPartnerId(), event.getAgreementId(), event.getKind().name(), event.getBaseAmount(),
                event.getExpectedAmount(), event.getCurrency(), event.isAttributable(), event.getPeriod(),
                event.getOccurredAt()));
    }

    /**
     * A policy for a buyer whose loan for the same car already includes insurance (the bank reported it,
     * add-estudio-crediticio D14) is not attributed without evidence that it is a different one. The rule lives here;
     * the fact comes from the financing module through its port.
     */
    boolean loanInsuranceWithoutEvidence(PartnerRequest request, Instant at) {
        if (request.getProduct() != CoverageProduct.INSURANCE || creditPort == null
                || request.getLoanInsuranceEvidence() != null) {
            return false;
        }
        return creditPort.loanIncludesInsurance(request.getBuyerId(), request.getListingId(), at);
    }

    /**
     * Motoria budgets zero income from insurance (Plan maestro, design D13): the event is still recorded, so requests,
     * quotes, policies and renewals are measured, but its expected amount is 0 unless explicitly enabled.
     */
    private boolean remunerable(PartnerRequest request, Agreement agreement) {
        if (agreement == null) {
            return false;
        }
        if (request.getProduct() == CoverageProduct.FINANCING) {
            // The bank's remuneration is accrued and settled by the financing module (add-estudio-crediticio D12, D13)
            // under the bank's own agreement: here the events are only measured, so nothing is counted twice.
            return false;
        }
        return request.getProduct() != CoverageProduct.INSURANCE
                || (settings != null && settings.insuranceRemunerationEnabled());
    }

    private Agreement agreement(PartnerRequest request) {
        return request.getAgreementId() == null ? null : agreements.findByIdOptional(request.getAgreementId()).orElse(null);
    }

    private static List<RemunerationCalculator.Rule> rules(Agreement agreement) {
        return agreement.getRules().stream().map(RemunerationRule::toRule).toList();
    }
}
