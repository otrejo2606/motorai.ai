package ai.motoria.notary.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.MediaReadUrl;
import ai.motoria.common.port.TransferCostPort.TransferCostQuote;
import ai.motoria.notary.domain.CaseAction;
import ai.motoria.notary.domain.CaseStage;
import ai.motoria.notary.domain.CheckKind;
import ai.motoria.notary.domain.DeedDraft;
import ai.motoria.notary.domain.DraftChangeRequest;
import ai.motoria.notary.domain.TransferDocument;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseDetail;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseSummary;
import ai.motoria.notary.dto.NotaryCaseDtos.CheckRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.DiffView;
import ai.motoria.notary.dto.NotaryCaseDtos.DocumentRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.DraftRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.EventView;
import ai.motoria.notary.dto.NotaryCaseDtos.RegistryRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.ScheduleRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.SignRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.TermsRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.UrlView;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.CaseEventRepository;
import ai.motoria.notary.repository.DraftChangeRequestRepository;
import ai.motoria.notary.repository.TransferRequestRepository;
import ai.motoria.common.port.VehicleFiscalValuePort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * The assigned notary works the file (add-modulo-notarios): list with filters, detail, terms and fees adjustment, checks,
 * documents, draft versions, sending to the parties, change requests, payment recorded outside Motoria, invoice number,
 * in-person signing, signed deed and the steps at the Registro. Every action is logged; a file of another notary is 404.
 */
@ApplicationScoped
public class NotaryCaseService {

    private static final ZoneId CASE_ZONE = ZoneId.of("America/Costa_Rica");
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM, HH:mm",
            Locale.forLanguageTag("es-CR")).withZone(ZoneId.of("America/Costa_Rica"));

    @Inject
    CaseAccess access;

    @Inject
    CaseViews views;

    @Inject
    CaseEventLog eventLog;

    @Inject
    CaseNotifier notifier;

    @Inject
    CaseChecksService checksService;

    @Inject
    CaseDocumentService documentService;

    @Inject
    CaseFeesService feesService;

    @Inject
    DraftService draftService;

    @Inject
    DraftChangeRequestRepository changeRequestRepository;

    @Inject
    CaseEventRepository eventRepository;

    @Inject
    TransferRequestRepository transferRepository;

    @Inject
    NotarySettings settings;

    @Inject
    NotaryCaseSettings caseSettings;

    @Inject
    VehicleFiscalValuePort vehicleFiscalValuePort;

    /**
     * @param stage null for every open file
     * @param due   true: only signings in the next 7 days (or overdue) and Registry defects to correct
     */
    @Transactional
    public List<CaseSummary> list(CaseStage stage, boolean due) {
        Set<TransferStatus> statuses = stage == null ? TransferStatus.OPEN : statusesOf(stage);
        // Like every notary entry point: a suspended notary or one with a lapsed credential does not work files.
        access.requireNotaryInGoodStanding(access.callerId());
        Instant soon = Instant.now().plusSeconds(7 * 86_400L);
        return transferRepository.listByNotary(access.callerId(), statuses, 200).stream()
                .filter(transfer -> stage == null || transfer.stage() == stage)
                .filter(transfer -> !due || transfer.getStatus() == TransferStatus.DEFECTIVE
                        || transfer.getScheduledAt() != null && transfer.getScheduledAt().isBefore(soon)
                        && transfer.getStatus() == TransferStatus.SCHEDULED)
                .peek(this::ensureNumber)
                .map(views::summary)
                .toList();
    }

    static Set<TransferStatus> statusesOf(CaseStage stage) {
        Set<TransferStatus> statuses = EnumSet.noneOf(TransferStatus.class);
        for (TransferStatus status : TransferStatus.values()) {
            if (CaseStage.of(status, false) == stage || CaseStage.of(status, true) == stage) {
                statuses.add(status);
            }
        }
        return statuses;
    }

    @Transactional
    public CaseDetail get(UUID transferId) {
        TransferRequest transfer = access.forNotary(transferId);
        ensureNumber(transfer);
        eventLog.recordView(transfer, actor(), CaseAccess.NOTARY);
        return detail(transfer);
    }

    /**
     * Terms of the deed and the expenses. Refused while a share is being paid or is paid (the amount of an open charge
     * must not change under the payer). A change of the amounts or of who pays after an acceptance invalidates the
     * acceptances and sends the file back to the parties' review. Fees outside the configured range of the tariff wait
     * for the backoffice before anyone can pay.
     */
    @Audited
    @Transactional
    public CaseDetail updateTerms(UUID transferId, TermsRequest request) {
        TransferRequest transfer = access.forNotary(transferId);
        transferRepository.lockForUpdate(transfer);
        if (feesService.hasOpenOrPaidCharge(transfer)) {
            throw new InvalidStateException(TransferErrorCodes.CASE_FEES_CHARGE_OPEN,
                    "A share of the expenses is being paid or is paid; the terms can no longer change");
        }
        boolean feeChanged = request.feeOverride() == null ? transfer.getFeeOverride() != null
                : transfer.getFeeOverride() == null || request.feeOverride().compareTo(transfer.getFeeOverride()) != 0;
        boolean changed = transfer.updateTerms(request.agreedPrice(), request.fiscalValue(), request.costPayer(),
                request.feeOverride(), request.feeOverrideReason());
        if (request.fiscalValue() != null && request.fiscalValue().signum() > 0 && transfer.getVehicleId() != null) {
            // Internal datum of the vehicle for the aggregated statistics (add-valor-fiscal-estadisticas).
            vehicleFiscalValuePort.recordNotaryFiscalValue(transfer.getVehicleId(), request.fiscalValue(),
                    LocalDate.now(CASE_ZONE), transfer.getId().toString());
        }
        eventLog.record(transfer, actor(), CaseAccess.NOTARY, CaseAction.TERMS_UPDATED,
                feeChanged && transfer.getFeeOverride() != null ? "Honorarios ajustados: " + transfer.getFeeOverrideReason()
                        : null);
        if (changed) {
            Instant now = Instant.now();
            if (transfer.getFeeOverride() == null) {
                transfer.feesNeedReview(false);
            } else {
                TransferCostQuote quote = feesService.quote(transfer);
                boolean within = caseSettings.feesWithinRange(transfer.getFeeOverride(),
                        quote == null ? null : quote.referenceFees());
                transfer.feesNeedReview(!within);
                if (!within) {
                    eventLog.record(transfer, actor(), CaseAccess.NOTARY, CaseAction.FEES_REVIEW_REQUESTED,
                            "Honorarios fuera del rango del arancel (" + caseSettings.feeMinPctOfTariff() + "–"
                                    + caseSettings.feeMaxPctOfTariff() + " %)");
                }
            }
            invalidateAcceptances(transfer, actor(), CaseAccess.NOTARY, now);
        }
        if (feeChanged && transfer.getFeeOverride() != null) {
            notifier.parties(transfer, "La notaría ajustó sus honorarios",
                    "En " + CaseNotifier.label(transfer) + " la notaría ajustó los honorarios. Motivo: "
                            + transfer.getFeeOverrideReason());
        }
        return detail(transfer);
    }

    /** The amounts changed: acceptances stop counting and an accepted file goes back to the parties' review. */
    void invalidateAcceptances(TransferRequest transfer, String actor, String role, Instant now) {
        if (transfer.getStatus() != TransferStatus.PARTIES_REVIEW && transfer.getStatus() != TransferStatus.FEES_PENDING) {
            return;
        }
        int invalidated = draftService.invalidateAll(transfer, now);
        boolean wasAccepted = transfer.getStatus() == TransferStatus.FEES_PENDING;
        transfer.backToReview(actor, now);
        if (invalidated > 0 || wasAccepted) {
            eventLog.record(transfer, actor, role, CaseAction.ACCEPTANCES_INVALIDATED,
                    "Cambiaron los montos o quién paga");
            notifier.parties(transfer, "Vuelva a aceptar el borrador",
                    "Cambiaron los montos o quién paga los gastos de " + CaseNotifier.label(transfer)
                            + ". Revise el expediente y acepte de nuevo el borrador.");
        }
    }

    @Audited
    @Transactional
    public CaseDetail check(UUID transferId, CheckKind kind, CheckRequest request) {
        TransferRequest transfer = access.forNotary(transferId);
        if (request.evidenceDocumentId() != null) {
            documentService.find(transfer, request.evidenceDocumentId());
        }
        checksService.manual(transfer, kind, request.status(), request.detail(), request.evidenceDocumentId(), actor());
        eventLog.record(transfer, actor(), CaseAccess.NOTARY, CaseAction.CHECK_UPDATED, kind + " " + request.status());
        return detail(transfer);
    }

    @Audited
    @Transactional
    public CaseDetail uploadDocument(UUID transferId, DocumentRequest request) {
        TransferRequest transfer = access.forNotary(transferId);
        documentService.upload(transfer, request.type(), request.party() == null ? "NOTARY" : request.party(),
                request.mediaId(), access.callerId(), true, CaseAccess.NOTARY);
        return detail(transfer);
    }

    @Audited
    @Transactional
    public CaseDetail reviewDocument(UUID transferId, UUID documentId, boolean approved, String reason) {
        TransferRequest transfer = access.forNotary(transferId);
        TransferDocument document = documentService.find(transfer, documentId);
        if (document.getSupersededAt() != null) {
            throw new InvalidStateException(TransferErrorCodes.CASE_DOCUMENT_INVALID, "A newer file replaced it");
        }
        document.review(approved, reason, actor(), Instant.now());
        eventLog.record(transfer, actor(), CaseAccess.NOTARY, CaseAction.DOCUMENT_REVIEWED,
                document.getDocumentType() + (approved ? " aprobado" : " rechazado"));
        if (!approved) {
            notifier.parties(transfer, "Un documento necesita corrección",
                    "La notaría rechazó un documento de " + CaseNotifier.label(transfer) + ". Motivo: "
                            + document.getRejectionReason());
        }
        return detail(transfer);
    }

    @Transactional
    public UrlView documentUrl(UUID transferId, UUID documentId) {
        TransferRequest transfer = access.forNotary(transferId);
        MediaReadUrl url = documentService.readUrl(transfer, documentService.find(transfer, documentId), actor(),
                CaseAccess.NOTARY);
        return new UrlView(url.url(), url.expiresAt());
    }

    /** Generates the text from a template (not saved: the notary reviews it and saves a version). */
    @Transactional
    public String generate(UUID transferId, UUID templateId) {
        TransferRequest transfer = access.forNotary(transferId);
        return draftService.generate(transfer, templateId, access.callerId());
    }

    @Audited
    @Transactional
    public CaseDetail saveDraft(UUID transferId, DraftRequest request) {
        TransferRequest transfer = access.forNotary(transferId);
        ensureNumber(transfer);
        draftService.newVersion(transfer, request.body(), request.templateId(), request.changeNote(), actor(),
                CaseAccess.NOTARY);
        return detail(transfer);
    }

    @Audited
    @Transactional
    public CaseDetail sendDraft(UUID transferId, int version) {
        TransferRequest transfer = access.forNotary(transferId);
        transferRepository.lockForUpdate(transfer);
        DeedDraft draft = draftService.find(transfer, version);
        if (!draftService.send(transfer, draft.getVersion(), actor(), CaseAccess.NOTARY)) {
            // The same version again: nothing changes (the acceptances stay).
            return detail(transfer);
        }
        changeRequestRepository.listByTransfer(transfer.getId()).stream()
                .filter(request -> request.getResolvedAt() == null && request.getDraftVersion() < version)
                .forEach(request -> request.resolve("Atendido en la versión " + version, actor(), Instant.now()));
        notifier.parties(transfer, "Revise el borrador de su escritura",
                "La notaría envió la versión " + version + " del borrador de " + CaseNotifier.label(transfer)
                        + ". Revíselo y acéptelo con el código que le enviaremos. Aceptar el borrador no es firmar "
                        + "la escritura.");
        return detail(transfer);
    }

    @Transactional
    public DiffView diff(UUID transferId, int from, int to) {
        TransferRequest transfer = access.forNotary(transferId);
        return new DiffView(from, to, draftService.diff(transfer, from, to));
    }

    @Transactional
    public UrlView draftPdf(UUID transferId, int version) {
        TransferRequest transfer = access.forNotary(transferId);
        MediaReadUrl url = draftService.pdfUrl(transfer, version, actor(), CaseAccess.NOTARY);
        return new UrlView(url.url(), url.expiresAt());
    }

    @Audited
    @Transactional
    public CaseDetail resolveChange(UUID transferId, UUID changeRequestId, String resolution) {
        TransferRequest transfer = access.forNotary(transferId);
        DraftChangeRequest request = changeRequestRepository.findByIdOptional(changeRequestId)
                .filter(found -> found.getTransferId().equals(transfer.getId()))
                .orElseThrow(() -> new NotFoundException(TransferErrorCodes.CASE_CHANGE_REQUEST_NOT_FOUND,
                        "Change request not found"));
        request.resolve(resolution, actor(), Instant.now());
        eventLog.record(transfer, actor(), CaseAccess.NOTARY, CaseAction.CHANGE_RESOLVED, request.getResolution());
        return detail(transfer);
    }

    @Audited
    @Transactional
    public CaseDetail recordOfflinePayment(UUID transferId, String reference) {
        TransferRequest transfer = access.forNotary(transferId);
        transferRepository.lockForUpdate(transfer);
        feesService.recordOffline(transfer, reference, actor());
        return detail(transfer);
    }

    @Audited
    @Transactional
    public CaseDetail recordInvoice(UUID transferId, String invoiceNumber) {
        TransferRequest transfer = access.forNotary(transferId);
        if (transfer.getFeesPaidAt() == null) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_FEES_PENDING, "The expenses are not paid");
        }
        transfer.recordInvoice(invoiceNumber);
        eventLog.record(transfer, actor(), CaseAccess.NOTARY, CaseAction.INVOICE_RECORDED, transfer.getInvoiceNumber());
        return detail(transfer);
    }

    @Audited
    @Transactional
    public CaseDetail schedule(UUID transferId, ScheduleRequest request) {
        TransferRequest transfer = access.forNotary(transferId);
        transfer.scheduleSigning(request.scheduledAt(), request.place(), settings.transferConsentVersion(), actor(),
                Instant.now());
        eventLog.record(transfer, actor(), CaseAccess.NOTARY, CaseAction.SIGNING_SCHEDULED,
                WHEN.format(request.scheduledAt()));
        notifier.parties(transfer, "Cita para firmar la escritura",
                "La firma de la escritura de " + CaseNotifier.label(transfer) + " quedó para el "
                        + WHEN.format(request.scheduledAt())
                        + (transfer.getSigningPlace() == null ? "" : " en " + transfer.getSigningPlace())
                        + ". Lleve su documento de identidad vigente.");
        return detail(transfer);
    }

    /** GAUDI Móvil (BCCR): not available until the agreement and the rules allow it. */
    @Transactional
    public void requestDigitalSignature(UUID transferId) {
        // Access first: anyone but the assigned notary gets the same 404 as a missing file.
        access.forNotary(transferId);
        throw new BusinessRuleException(TransferErrorCodes.CASE_DIGITAL_SIGNATURE_DISABLED,
                "Available when the agreement and the rules allow it");
    }

    @Audited
    @Transactional
    public CaseDetail sign(UUID transferId, SignRequest request) {
        TransferRequest transfer = access.forNotary(transferId);
        transfer.markSigned(request.deedNumber(), request.protocolRef(), request.signedOn(), actor(), Instant.now());
        eventLog.record(transfer, actor(), CaseAccess.NOTARY, CaseAction.DEED_SIGNED,
                "Escritura " + transfer.getDeedNumber());
        notifier.parties(transfer, "Escritura firmada",
                "La escritura de " + CaseNotifier.label(transfer) + " quedó firmada. La notaría la presentará al "
                        + "Registro Nacional y le avisaremos cada avance.");
        return detail(transfer);
    }

    @Audited
    @Transactional
    public CaseDetail registry(UUID transferId, RegistryRequest request) {
        TransferRequest transfer = access.forNotary(transferId);
        Instant now = Instant.now();
        switch (request.action()) {
            case "PRESENT" -> {
                transfer.presentToRegistry(request.presentationNumber(), request.date(), actor(), now);
                eventLog.record(transfer, actor(), CaseAccess.NOTARY, CaseAction.REGISTRY_PRESENTED,
                        "Presentación " + transfer.getRegistryPresentationNumber());
                notifier.parties(transfer, "Presentado al Registro",
                        "La notaría presentó " + CaseNotifier.label(transfer) + " al Registro Nacional con el número "
                                + transfer.getRegistryPresentationNumber() + ".");
            }
            case "DEFECTIVE" -> {
                transfer.markDefective(request.defects(), request.date(), actor(), now);
                eventLog.record(transfer, actor(), CaseAccess.NOTARY, CaseAction.REGISTRY_DEFECTIVE, null);
                notifier.parties(transfer, "El Registro pidió correcciones",
                        "El Registro marcó defectos en " + CaseNotifier.label(transfer)
                                + ". La notaría los subsanará y lo presentará de nuevo.");
            }
            case "REGISTER" -> {
                transfer.markRegistered(request.date(), caseSettings.retentionYears(), actor(), now);
                eventLog.record(transfer, actor(), CaseAccess.NOTARY, CaseAction.REGISTRY_REGISTERED, null);
                notifier.parties(transfer, "Traspaso inscrito",
                        "El Registro Nacional inscribió " + CaseNotifier.label(transfer) + ". ¡Listo!");
            }
            default -> throw new InvalidRequestException(TransferErrorCodes.TRANSFER_INVALID_TRANSITION,
                    "Unknown action");
        }
        return detail(transfer);
    }

    @Transactional
    public List<EventView> events(UUID transferId) {
        TransferRequest transfer = access.forNotary(transferId);
        UUID viewer = access.callerId();
        return eventRepository.listByTransfer(transfer.getId(), 500).stream().map(event -> views.event(event, viewer))
                .toList();
    }

    private CaseDetail detail(TransferRequest transfer) {
        return views.detail(transfer, CaseAccess.NOTARY, access.callerId());
    }

    private void ensureNumber(TransferRequest transfer) {
        if (transfer.getCaseNumber() == null) {
            transfer.numberCase(transferRepository.nextCaseNumber(settings.today().getYear()));
        }
    }

    private String actor() {
        return access.callerKey();
    }
}
