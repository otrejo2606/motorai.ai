package ai.motoria.coverage.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.coverage.domain.Agreement;
import ai.motoria.coverage.domain.AttributionEvent;
import ai.motoria.coverage.domain.LineStatus;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.domain.Reconciliation;
import ai.motoria.coverage.domain.ReconciliationStatus;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.exception.CoverageErrorCodes;
import ai.motoria.coverage.repository.AgreementRepository;
import ai.motoria.coverage.repository.AttributionEventRepository;
import ai.motoria.coverage.repository.PartnerRepository;
import ai.motoria.coverage.repository.PartnerRequestRepository;
import ai.motoria.coverage.repository.ReconciliationRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Monthly reconciliation per partner (design D6). Generating it again recomputes a draft; once sent, the partner's
 * answer to each line (confirmed or disputed) is recorded by the backoffice. Annulments subtract.
 */
@ApplicationScoped
public class ReconciliationService {

    @Inject
    ReconciliationRepository reconciliations;

    @Inject
    AttributionEventRepository events;

    @Inject
    PartnerRepository partners;

    @Inject
    PartnerRequestRepository requests;

    @Inject
    AgreementRepository agreements;

    @Audited
    @Transactional
    public List<CoverageViews.ReconciliationView> generate(String period, UUID partnerId) {
        return generateDrafts(period, partnerId);
    }

    /** Same as {@link #generate} without the audit interceptor (the monthly job has no request context). */
    @Transactional
    public List<CoverageViews.ReconciliationView> generateDrafts(String period, UUID partnerId) {
        YearMonth.parse(period);
        List<UUID> partnerIds = partnerId == null ? events.partnersWithEvents(period) : List.of(partnerId);
        Instant now = Instant.now();
        List<CoverageViews.ReconciliationView> result = new ArrayList<>();
        for (UUID id : partnerIds) {
            Reconciliation reconciliation = reconciliations.find(id, period).orElse(null);
            if (reconciliation != null && reconciliation.getStatus() != ReconciliationStatus.DRAFT) {
                result.add(view(reconciliation, true));
                continue;
            }
            List<AttributionEvent> lines = events.forPeriod(id, period);
            if (reconciliation == null) {
                String currency = lines.stream().map(AttributionEvent::getAgreementId).filter(java.util.Objects::nonNull)
                        .findFirst().flatMap(agreements::findByIdOptional).map(Agreement::getCurrency).orElse("USD");
                reconciliation = Reconciliation.open(id, period, currency);
                reconciliations.persist(reconciliation);
            }
            for (AttributionEvent line : lines) {
                line.reconcile(reconciliation.getId());
            }
            reconciliation.compute(lines, now);
            result.add(view(reconciliation, true));
        }
        return result;
    }

    /**
     * Drafts of the partners that have events in the period and no reconciliation yet (recovery of a missed monthly
     * run). Existing reconciliations, drafts included, are left as they are.
     *
     * @return how many drafts were created
     */
    @Transactional
    public int generateMissingDrafts(String period) {
        YearMonth.parse(period);
        int created = 0;
        for (UUID id : events.partnersWithEvents(period)) {
            if (reconciliations.find(id, period).isEmpty()) {
                generateDrafts(period, id);
                created++;
            }
        }
        return created;
    }

    @Transactional
    public List<CoverageViews.ReconciliationView> list(String period) {
        return reconciliations.forPeriod(period).stream().map(value -> view(value, false)).toList();
    }

    @Transactional
    public CoverageViews.ReconciliationView detail(UUID id) {
        return view(find(id), true);
    }

    @Audited
    @Transactional
    public CoverageViews.ReconciliationView answerLine(UUID id, UUID lineId, LineStatus status, String note) {
        Reconciliation reconciliation = find(id);
        if (reconciliation.getStatus() != ReconciliationStatus.SENT
                && reconciliation.getStatus() != ReconciliationStatus.DISPUTED) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE,
                    "Lines are answered once the reconciliation was sent to the partner");
        }
        AttributionEvent line = events.findByIdOptional(lineId)
                .filter(value -> reconciliation.getId().equals(value.getReconciliationId()))
                .orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_RECONCILIATION_NOT_FOUND,
                        "Line not found"));
        line.answer(status, note);
        reconciliation.refreshConfirmed(events.forPeriod(reconciliation.getPartnerId(), reconciliation.getPeriod()));
        return view(reconciliation, true);
    }

    @Audited
    @Transactional
    public CoverageViews.ReconciliationView move(UUID id, ReconciliationStatus to, String note) {
        Reconciliation reconciliation = find(id);
        try {
            reconciliation.moveTo(to, note);
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE, exception.getMessage());
        }
        return view(reconciliation, true);
    }

    private Reconciliation find(UUID id) {
        return reconciliations.findByIdOptional(id)
                .orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_RECONCILIATION_NOT_FOUND,
                        "Reconciliation not found"));
    }

    private CoverageViews.ReconciliationView view(Reconciliation reconciliation, boolean withLines) {
        String partnerName = partners.findByIdOptional(reconciliation.getPartnerId()).map(Partner::getName).orElse(null);
        List<CoverageViews.AttributionLine> lines = List.of();
        if (withLines) {
            List<AttributionEvent> events = this.events.forPeriod(reconciliation.getPartnerId(), reconciliation.getPeriod());
            List<UUID> requestIds = events.stream().map(AttributionEvent::getRequestId).distinct().toList();
            Map<UUID, PartnerRequest> byId = requestIds.isEmpty() ? Map.of()
                    : requests.list("id in ?1", requestIds).stream()
                    .collect(Collectors.toMap(PartnerRequest::getId, Function.identity()));
            lines = events.stream().map(event -> CoverageViewMapper.line(event, byId)).toList();
        }
        return new CoverageViews.ReconciliationView(reconciliation.getId(), reconciliation.getPartnerId(), partnerName,
                reconciliation.getPeriod(), reconciliation.getStatus(), reconciliation.getExpectedTotal(),
                reconciliation.getConfirmedTotal(), reconciliation.getCurrency(), reconciliation.getAcceptedRequests(),
                reconciliation.getClosings(), reconciliation.getCancellations(), reconciliation.getNotAttributable(),
                reconciliation.getNote(), reconciliation.getGeneratedAt(), lines);
    }
}
