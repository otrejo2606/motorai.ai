package ai.motoria.coverage.service;

import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.CreditApplicationPort;
import ai.motoria.common.port.CreditApplicationPort.CreditApplicationSnapshot;
import ai.motoria.coverage.domain.Agreement;
import ai.motoria.coverage.domain.CoverageCodes;
import ai.motoria.coverage.domain.CoverageEvent;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.domain.ProductFlow;
import ai.motoria.coverage.domain.RequestSource;
import ai.motoria.coverage.domain.RequestStatus;
import ai.motoria.coverage.domain.RuleEvent;
import ai.motoria.coverage.domain.VehicleInfo;
import ai.motoria.coverage.exception.CoverageErrorCodes;
import ai.motoria.coverage.repository.AgreementRepository;
import ai.motoria.coverage.repository.PartnerRepository;
import ai.motoria.coverage.repository.PartnerRequestRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Financing requests to partners mirror the credit requests of add-estudio-crediticio (design D3): one partner request
 * per credit request, linked by its id and never duplicated, so the disbursement can be attributed. The status follows
 * the bank's decision; DISBURSED is recorded by the operator with the amount the bank reports.
 */
@ApplicationScoped
public class FinancingMirror {

    /** The credit study keeps its own consent (sharing the profile with the bank); this marks where it came from. */
    static final String CREDIT_CONSENT = "CREDIT";

    @Inject
    CreditApplicationPort creditPort;

    @Inject
    PartnerRequestRepository requests;

    @Inject
    PartnerRepository partners;

    @Inject
    AgreementRepository agreements;

    @Inject
    AttributionService attribution;

    @Inject
    CoverageTimeline timeline;

    @Inject
    CoverageSettings settings;

    @Transactional
    public void syncBuyer(UUID buyerId) {
        for (CreditApplicationSnapshot application : creditPort.forBuyer(buyerId)) {
            mirror(application);
        }
    }

    /** Mirror job: credit requests of the last attribution window. */
    @Transactional
    public int syncRecent(Instant now, int limit) {
        List<CreditApplicationSnapshot> recent = creditPort.createdSince(now.minus(settings.attributionWindow()), limit);
        recent.forEach(this::mirror);
        return recent.size();
    }

    void mirror(CreditApplicationSnapshot application) {
        PartnerRequest request = requests.findByCreditApplication(application.id())
                .orElseGet(() -> create(application));
        RequestStatus target = target(application.status());
        if (target == null || request.getStatus() == target || request.getStatus() == RequestStatus.DISBURSED) {
            return;
        }
        if (target == RequestStatus.DISBURSED) {
            // add-estudio-crediticio D11: the bank reported the formalization in its portal, with the amount.
            if (application.disbursedAmount() != null && ProductFlow.canMove(CoverageProduct.FINANCING,
                    request.getStatus(), RequestStatus.DISBURSED)) {
                recordDisbursement(request, application.disbursedAmount(), application.currency(), Instant.now());
            }
            return;
        }
        if (!ProductFlow.canMove(CoverageProduct.FINANCING, request.getStatus(), target)) {
            Log.debugv("coverage.financing.skip request={0} from={1} to={2}", request.getId(), request.getStatus(), target);
            return;
        }
        RequestStatus from = request.getStatus();
        Instant now = Instant.now();
        request.move(target, null, now);
        timeline.status(CoverageEvent.Subject.REQUEST, request.getId(), from, target, "Estado del banco", now);
    }

    private PartnerRequest create(CreditApplicationSnapshot application) {
        Partner partner = partners.findByBank(application.bankId()).orElseGet(() -> {
            Partner created = Partner.forBank(application.bankId(),
                    application.bankName() == null ? "Banco" : application.bankName());
            partners.persist(created);
            return created;
        });
        Instant created = application.createdAt() == null ? Instant.now() : application.createdAt();
        Optional<Agreement> agreement = agreements.inForce(partner.getId(), CoverageProduct.FINANCING, created);
        Duration window = agreement.map(value -> Duration.ofDays(value.getAttributionDays()))
                .orElse(settings.attributionWindow());
        // The credit study allows one open request per bank and listing: the key includes the bank.
        String key = "L:" + application.listingId() + ":B:" + application.bankId();
        PartnerRequest request = PartnerRequest.create(code(application.motCode()), CoverageProduct.FINANCING, application.buyerId(),
                partner.getId(), agreement.map(Agreement::getId).orElse(null), key, application.listingId(), null, null,
                new VehicleInfo(null, null, application.vehicleTitle(), null, application.vehicleYear(), null, created),
                CREDIT_CONSENT, created, window, RequestSource.CREDIT_APPLICATION);
        request.linkCreditApplication(application.id());
        request.contactType(RuleEvent.COMPLETE_APPLICATION);
        requests.persist(request);
        timeline.status(CoverageEvent.Subject.REQUEST, request.getId(), null, request.getStatus(),
                "Solicitud de crédito al banco", created);
        attribution.contact(request, created);
        return request;
    }

    /** The bank reported the disbursement (pilot: the operator records it). */
    @Transactional
    public PartnerRequest disburse(UUID requestId, BigDecimal amount, String currency) {
        PartnerRequest request = requests.findForUpdate(requestId)
                .orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_REQUEST_NOT_FOUND, "Not found"));
        try {
            recordDisbursement(request, amount, currency, Instant.now());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE, exception.getMessage());
        }
        return request;
    }

    private void recordDisbursement(PartnerRequest request, BigDecimal amount, String currency, Instant now) {
        RequestStatus from = request.getStatus();
        request.disburse(amount, currency, now);
        timeline.status(CoverageEvent.Subject.REQUEST, request.getId(), from, RequestStatus.DISBURSED,
                amount.toPlainString() + " " + currency, now);
        attribution.closing(request, amount, currency, now);
    }

    static RequestStatus target(String creditStatus) {
        return switch (creditStatus) {
            case "SENT" -> RequestStatus.SENT;
            case "IN_REVIEW" -> RequestStatus.IN_REVIEW;
            case "PREAPPROVED" -> RequestStatus.PREAPPROVED;
            case "DECLINED" -> RequestStatus.DECLINED_BY_PARTNER;
            case "WITHDRAWN" -> RequestStatus.DECLINED_BY_BUYER;
            case "FORMALIZED" -> RequestStatus.DISBURSED;
            case "CANCELLED" -> RequestStatus.CANCELLED;
            default -> null;
        };
    }

    /** The credit request's own MOT code when it is free, so the bank and the backoffice speak of the same code. */
    private String code(String preferred) {
        if (preferred != null && CoverageCodes.REQUEST.matcher(preferred).matches()
                && requests.findByCode(preferred).isEmpty()) {
            return preferred;
        }
        return newCode();
    }

    private String newCode() {
        for (int attempt = 0; attempt < 8; attempt++) {
            String code = CoverageCodes.nextRequest();
            if (requests.findByCode(code).isEmpty()) {
                return code;
            }
        }
        throw new IllegalStateException("Could not find a free request code");
    }
}
