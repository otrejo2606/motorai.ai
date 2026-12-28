package ai.motoria.coverage.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.coverage.domain.ClaimCase;
import ai.motoria.coverage.domain.ClaimStatus;
import ai.motoria.coverage.domain.Contract;
import ai.motoria.coverage.domain.CoverageCodes;
import ai.motoria.coverage.domain.CoverageEvent;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.dto.CoverageRequests;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.exception.CoverageErrorCodes;
import ai.motoria.coverage.integration.OperationsDeskPort;
import ai.motoria.coverage.repository.ClaimCaseRepository;
import ai.motoria.coverage.repository.ContractRepository;
import ai.motoria.coverage.repository.CoverageEventRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Claims on an active warranty (add-respaldo-aliados, design D4). Motoria receives every report, validates the coverage
 * on the spot, follows the case and measures the target times; the provider decides and pays the workshop. In the pilot
 * the operator records each status (design D10: OmniaBrain will do it through {@link OperationsDeskPort}).
 */
@ApplicationScoped
public class ClaimService {

    private static final int CODE_ATTEMPTS = 8;

    @Inject
    ClaimCaseRepository claims;

    @Inject
    ContractRepository contracts;

    @Inject
    CoverageEventRepository eventRepository;

    @Inject
    CoverageTimeline timeline;

    @Inject
    CoverageNotifier notifier;

    @Inject
    CoverageSettings settings;

    @Inject
    OperationsDeskPort operationsDesk;

    @Inject
    UserContactPort userContactPort;

    @Inject
    MediaPort mediaPort;

    // ---------- Buyer ----------

    @Transactional
    public CoverageViews.ClaimView report(UUID buyerId, CoverageRequests.ReportClaim request) {
        Contract contract = contracts.findByIdOptional(request.contractId()).filter(value -> value.belongsTo(buyerId))
                .orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_CONTRACT_NOT_FOUND,
                        "Warranty not found"));
        Instant now = Instant.now();
        if (contract.getProduct() != CoverageProduct.WARRANTY || !contract.coversAt(now)) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_NO_ACTIVE_WARRANTY,
                    "A claim can only be reported on an active warranty");
        }
        List<UUID> photos = request.photoIds() == null ? List.of() : request.photoIds().stream().distinct().toList();
        for (UUID photo : photos) {
            boolean own = mediaPort.findMedia(photo)
                    .filter(media -> buyerId.equals(media.ownerId()) && media.isConfirmed()).isPresent();
            if (!own) {
                throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA, "Unknown photo");
            }
        }
        ClaimCase claim;
        try {
            claim = ClaimCase.report(newCode(), contract, buyerId, request.component(), request.description(),
                    request.mileage(), photos, now, settings.claimSla());
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA, exception.getMessage());
        } catch (IllegalStateException exception) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_NO_ACTIVE_WARRANTY, exception.getMessage());
        }
        claims.persist(claim);
        timeline.status(CoverageEvent.Subject.CLAIM, claim.getId(), null, ClaimStatus.REPORTED,
                claim.coverageWarnings().isEmpty() ? "Cobertura validada" : "Revisar: "
                        + String.join(", ", claim.coverageWarnings()), now);
        operationsDesk.claimOpened(ticket(claim, contract));
        notifier.notify(buyerId, "Recibimos su reporte " + claim.getCode(),
                "Su caso de avería " + claim.getCode() + " quedó registrado. Le avisaremos cada cambio en «Mis respaldos»."
                        + (claim.isPreexisting() ? " El informe de la venta registraba una falla en ese componente:"
                        + " el caso sigue solo si el proveedor lo autoriza por escrito." : ""));
        Log.infov("coverage.claim.reported claim={0} code={1} preexisting={2}", claim.getId(), claim.getCode(),
                claim.isPreexisting());
        return view(claim, contract, now);
    }

    @Transactional
    public List<CoverageViews.ClaimView> mine(UUID buyerId) {
        List<ClaimCase> list = claims.forBuyer(buyerId);
        return views(list);
    }

    /** One review of a rejection (design D4). */
    @Transactional
    public CoverageViews.ClaimView requestReview(UUID buyerId, UUID claimId) {
        ClaimCase claim = find(claimId, true);
        if (!claim.belongsTo(buyerId)) {
            throw notFound();
        }
        if (!claim.reviewAvailable()) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_REVIEW_NOT_AVAILABLE,
                    "The review is only available once, after a rejection");
        }
        Instant now = Instant.now();
        claim.requestReview(now, settings.claimSla());
        timeline.status(CoverageEvent.Subject.CLAIM, claim.getId(), ClaimStatus.REJECTED, ClaimStatus.IN_REVIEW,
                "Revisión pedida por el comprador", now);
        Contract contract = contracts.findByIdOptional(claim.getContractId()).orElse(null);
        operationsDesk.claimUpdated(ticket(claim, contract));
        return view(claim, contract, now);
    }

    // ---------- Backoffice ----------

    @Transactional
    public PageResponse<CoverageViews.ClaimView> tray(ClaimStatus status, boolean overdueOnly, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        PanacheQuery<ClaimCase> query = claims.tray(status, overdueOnly, safePage, safeSize);
        return new PageResponse<>(views(query.list()), safePage, safeSize, query.count());
    }

    @Transactional
    public CoverageViews.BackofficeClaim detail(UUID claimId) {
        ClaimCase claim = find(claimId, false);
        Contract contract = contracts.findByIdOptional(claim.getContractId()).orElse(null);
        CoverageViews.BuyerContact buyer = userContactPort.findContact(claim.getBuyerId())
                .map(contact -> new CoverageViews.BuyerContact(contact.fullName(), contact.phone(), contact.email()))
                .orElse(null);
        List<ClaimStatus> next = Arrays.stream(ClaimStatus.values()).filter(claim.getStatus()::canMoveTo).toList();
        return new CoverageViews.BackofficeClaim(view(claim, contract, Instant.now()), claim.getBuyerId(), buyer,
                claim.getPreexistingNote(), claim.photoIds(), contract == null ? null : contract.getVehicleLabel(),
                claim.getEscalatedAt(), next);
    }

    @Audited
    @Transactional
    public CoverageViews.BackofficeClaim move(UUID claimId, CoverageRequests.MoveClaim data) {
        ClaimCase claim = find(claimId, true);
        apply(claim, data, true);
        return detail(claimId);
    }

    /**
     * A status that the claims desk (OmniaBrain ticket) sends back (add-integracion-omniabrain D6). Same state machine
     * and buyer notice as a backoffice move; the desk is not told again about its own change.
     *
     * @throws java.util.NoSuchElementException if the case does not exist
     * @throws InvalidStateException if the case cannot take that status
     */
    @Transactional(Transactional.TxType.MANDATORY)
    public void applyFromDesk(String code, CoverageRequests.MoveClaim data) {
        ClaimCase found = claims.findByCode(code)
                .orElseThrow(() -> new java.util.NoSuchElementException("Unknown claim " + code));
        apply(find(found.getId(), true), data, false);
    }

    private void apply(ClaimCase claim, CoverageRequests.MoveClaim data, boolean notifyDesk) {
        Instant now = Instant.now();
        ClaimStatus from = claim.getStatus();
        try {
            claim.move(data.to(), new ClaimCase.Decision(data.note(), data.clause(), data.authorizedAmount(),
                    data.deductible(), data.workshop(), data.preexistingAuthorization()), now, settings.claimSla());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE, exception.getMessage());
        }
        String note = data.to() == ClaimStatus.REJECTED ? data.note() + " (cláusula " + data.clause() + ")" : data.note();
        timeline.status(CoverageEvent.Subject.CLAIM, claim.getId(), from, data.to(), note, now);
        Contract contract = contracts.findByIdOptional(claim.getContractId()).orElse(null);
        if (notifyDesk) {
            operationsDesk.claimUpdated(ticket(claim, contract));
        }
        String body = StatusTexts.claim(data.to()) + " · caso " + claim.getCode() + "."
                + (data.to() == ClaimStatus.REJECTED ? " Motivo: " + data.note() + " Cláusula: " + data.clause()
                + ". Puede pedir una revisión una vez." : "")
                + (data.to() == ClaimStatus.PAID ? " Usted paga solo el deducible del plan." : "");
        notifier.notify(claim.getBuyerId(), "Su caso " + claim.getCode() + ": " + StatusTexts.claim(data.to()), body);
    }

    /**
     * Overdue job (design D4): a case past the target of its status is flagged once, escalated (backoffice highlight
     * and log) and the buyer sees that it is delayed.
     */
    @Transactional
    public int flagOverdue(Instant now, int limit) {
        int flagged = 0;
        for (ClaimCase claim : claims.lateCandidates(now, limit)) {
            if (claim.markOverdueIfLate(now)) {
                flagged++;
                timeline.note(CoverageEvent.Subject.CLAIM, claim.getId(), CoverageEvent.Kind.OVERDUE,
                        "Plazo vencido en " + claim.getStatus(), now);
                notifier.notify(claim.getBuyerId(), "Su caso " + claim.getCode() + " está demorado",
                        "El paso «" + StatusTexts.claim(claim.getStatus()) + "» superó su plazo objetivo. Lo escalamos"
                                + " al responsable y le avisaremos el próximo cambio.");
                Log.warnv("coverage.claim.overdue claim={0} code={1} status={2}", claim.getId(), claim.getCode(),
                        claim.getStatus());
            }
        }
        return flagged;
    }

    // ---------- Helpers ----------

    private List<CoverageViews.ClaimView> views(List<ClaimCase> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Instant now = Instant.now();
        Map<UUID, Contract> contractById = contracts.list("id in ?1",
                list.stream().map(ClaimCase::getContractId).distinct().toList()).stream()
                .collect(Collectors.toMap(Contract::getId, Function.identity()));
        Map<UUID, List<CoverageEvent>> events = eventRepository.forSubjects(list.stream().map(ClaimCase::getId).toList())
                .stream().collect(Collectors.groupingBy(CoverageEvent::getSubjectId));
        return list.stream().map(claim -> CoverageViewMapper.claim(claim, contractById.get(claim.getContractId()),
                events.getOrDefault(claim.getId(), List.of()), now)).toList();
    }

    private CoverageViews.ClaimView view(ClaimCase claim, Contract contract, Instant now) {
        return CoverageViewMapper.claim(claim, contract, eventRepository.forSubject(claim.getId()), now);
    }

    static OperationsDeskPort.ClaimTicket ticket(ClaimCase claim, Contract contract) {
        return new OperationsDeskPort.ClaimTicket(claim.getId(), claim.getCode(),
                contract == null ? null : contract.getNumber(), claim.getComponent(), claim.getStatus(),
                claim.isPreexisting());
    }

    private ClaimCase find(UUID claimId, boolean lock) {
        Optional<ClaimCase> claim = lock ? claims.findForUpdate(claimId) : claims.findByIdOptional(claimId);
        return claim.orElseThrow(this::notFound);
    }

    private NotFoundException notFound() {
        return new NotFoundException(CoverageErrorCodes.COVERAGE_CLAIM_NOT_FOUND, "Claim not found");
    }

    private String newCode() {
        for (int attempt = 0; attempt < CODE_ATTEMPTS; attempt++) {
            String code = CoverageCodes.nextClaim();
            if (claims.findByCode(code).isEmpty()) {
                return code;
            }
        }
        throw new IllegalStateException("Could not find a free claim code");
    }
}
