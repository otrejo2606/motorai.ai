package ai.motoria.notary.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.QuotaExceededException;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.MediaReadUrl;
import ai.motoria.common.port.OneTimeCodePort;
import ai.motoria.notary.domain.CaseAction;
import ai.motoria.notary.domain.CaseDocumentType;
import ai.motoria.notary.domain.DeedDraft;
import ai.motoria.notary.domain.DraftAcceptance;
import ai.motoria.notary.domain.DraftChangeRequest;
import ai.motoria.notary.domain.DraftOtp;
import ai.motoria.notary.domain.OtpChannel;
import ai.motoria.notary.domain.TransferDocument;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseDetail;
import ai.motoria.notary.dto.NotaryCaseDtos.CheckoutView;
import ai.motoria.notary.dto.NotaryCaseDtos.DiffView;
import ai.motoria.notary.dto.NotaryCaseDtos.EventView;
import ai.motoria.notary.dto.NotaryCaseDtos.UrlView;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.CaseEventRepository;
import ai.motoria.notary.repository.DraftAcceptanceRepository;
import ai.motoria.notary.repository.DraftChangeRequestRepository;
import ai.motoria.notary.repository.DraftOtpRepository;
import ai.motoria.notary.repository.TransferRequestRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The buyer and the seller in their file (add-modulo-notarios D2, D3): read the draft under review, see what changed,
 * ask for a change, accept it with a one-time code, upload their documents and pay their share of the expenses.
 * Accepting the draft is NOT signing the deed: the deed is signed before the notary.
 */
@ApplicationScoped
public class PartyCaseService {

    static final String CODE_PURPOSE = "Código para aceptar el borrador de la escritura de su traspaso en Motoria. "
            + "Aceptar el borrador no es firmar la escritura.";

    /** New challenges per party and hour (each allows a few resends), so locking one does not reset the limit. */
    static final int MAX_CHALLENGES_PER_HOUR = 3;

    @Inject
    CaseAccess access;

    @Inject
    CaseViews views;

    @Inject
    CaseEventLog eventLog;

    @Inject
    CaseNotifier notifier;

    @Inject
    DraftService draftService;

    @Inject
    CaseDocumentService documentService;

    @Inject
    CaseFeesService feesService;

    @Inject
    DraftOtpRepository otpRepository;

    @Inject
    DraftAcceptanceRepository acceptanceRepository;

    @Inject
    DraftChangeRequestRepository changeRequestRepository;

    @Inject
    CaseEventRepository eventRepository;

    @Inject
    TransferRequestRepository transferRepository;

    @Inject
    OneTimeCodePort oneTimeCodePort;

    @Inject
    OtpCodes otpCodes;

    @Inject
    NotaryCaseSettings caseSettings;

    @Inject
    RequestOrigin origin;

    @Transactional
    public CaseDetail get(UUID transferId) {
        TransferRequest transfer = access.forParty(transferId);
        eventLog.recordView(transfer, actor(), role(transfer));
        return detail(transfer);
    }

    @Transactional
    public UrlView draftPdf(UUID transferId) {
        TransferRequest transfer = access.forParty(transferId);
        int version = reviewVersion(transfer);
        MediaReadUrl url = draftService.pdfUrl(transfer, version, actor(), role(transfer));
        return new UrlView(url.url(), url.expiresAt());
    }

    /** What changed from the previous version the parties saw to the one under review. */
    @Transactional
    public DiffView diff(UUID transferId) {
        TransferRequest transfer = access.forParty(transferId);
        int version = reviewVersion(transfer);
        int from = Math.max(version - 1, 1);
        return new DiffView(from, version, draftService.diff(transfer, from, version));
    }

    @Audited
    @Transactional
    public CaseDetail requestChange(UUID transferId, String comment) {
        TransferRequest transfer = access.forParty(transferId);
        requireReview(transfer);
        TransferParty party = access.partyOfCaller(transfer);
        DraftChangeRequest request = DraftChangeRequest.create(transfer.getId(), transfer.getReviewVersion(), party,
                access.callerId(), comment);
        changeRequestRepository.persist(request);
        eventLog.record(transfer, actor(), party.name(), CaseAction.CHANGE_REQUESTED,
                "Versión " + transfer.getReviewVersion());
        notifier.notary(transfer, "Cambio pedido en " + transfer.getCaseNumber(),
                (party == TransferParty.BUYER ? "La parte compradora" : "La parte vendedora")
                        + " pidió un cambio en la versión " + transfer.getReviewVersion() + " del borrador.");
        return detail(transfer);
    }

    /**
     * Sends a code for the version under review (a new challenge, or a resend of the open one within its limits). The
     * code goes only to the contact of the caller's profile; only its hash is kept. The request names the version and
     * the SHA-256 of the PDF the party is looking at: if the notary sent another one meanwhile, it is refused.
     */
    @Audited
    public CaseDetail requestCode(UUID transferId, OtpChannel channel, Integer version, String pdfSha256) {
        if (!caseSettings.otpChannels().contains(channel.name())) {
            throw new InvalidRequestException(TransferErrorCodes.CASE_OTP_CHANNEL_UNAVAILABLE, "Channel not offered");
        }
        return QuarkusTransaction.requiringNew().call(() -> issueCode(transferId, channel, version, pdfSha256));
    }

    /** Body of {@link #requestCode}, in the caller's transaction (package-private for tests). */
    CaseDetail issueCode(UUID transferId, OtpChannel channel, Integer version, String pdfSha256) {
        TransferRequest transfer = access.forParty(transferId);
        transferRepository.lockForUpdate(transfer);
        requireReview(transfer);
        requireShown(transfer, version, pdfSha256);
        TransferParty party = access.partyOfCaller(transfer);
        if (hasValidAcceptance(transfer, party)) {
            throw new InvalidStateException(TransferErrorCodes.CASE_ALREADY_ACCEPTED, "You already accepted");
        }
        Instant now = Instant.now();
        Optional<DraftOtp> open = otpRepository.findOpenForUpdate(transfer.getId(), party);
        open.filter(otp -> otp.getDraftVersion() != transfer.getReviewVersion()).ifPresent(otp -> otp.close(now));
        DraftOtp current = open.filter(DraftOtp::isOpen).orElse(null);
        String code = otpCodes.newCode();
        UUID challengeId = current == null ? UUID.randomUUID() : current.getId();
        String masked = oneTimeCodePort.maskedDestination(access.callerId(), channel.name());
        if (masked == null) {
            throw new BusinessRuleException(TransferErrorCodes.CASE_OTP_CHANNEL_UNAVAILABLE,
                    "Your profile has no contact for this channel");
        }
        if (current == null) {
            if (otpRepository.countSince(transfer.getId(), party, now.minus(java.time.Duration.ofHours(1)))
                    >= MAX_CHALLENGES_PER_HOUR) {
                throw new QuotaExceededException(TransferErrorCodes.CASE_OTP_RESEND_LIMIT,
                        "Too many codes; try again in an hour or contact the notary");
            }
            if (otpRepository.countSince(transfer.getId(), party, now.minus(java.time.Duration.ofDays(1)))
                    >= caseSettings.otpMaxChallengesPerDay()) {
                throw new QuotaExceededException(TransferErrorCodes.CASE_OTP_RESEND_LIMIT,
                        "Too many codes today; try again tomorrow or contact the notary");
            }
            current = DraftOtp.issue(challengeId, transfer.getId(), transfer.getReviewVersion(), party,
                    access.callerId(), otpCodes.hash(challengeId, code), channel, masked, now,
                    caseSettings.otpTtl());
            otpRepository.persist(current);
        } else {
            current.resend(otpCodes.hash(challengeId, code), channel, masked, now, caseSettings.otpTtl(),
                    caseSettings.otpMaxSends(), caseSettings.otpResendInterval());
        }
        OneTimeCodePort.Delivery delivery = oneTimeCodePort.send(access.callerId(), channel.name(), CODE_PURPOSE,
                code);
        if (!delivery.sent()) {
            eventLog.record(transfer, actor(), party.name(), CaseAction.CODE_FAILED, channel + " " + delivery.failure());
            throw new BusinessRuleException(TransferErrorCodes.CASE_OTP_CHANNEL_UNAVAILABLE,
                    "The code could not be sent by " + channel + "; try another channel");
        }
        eventLog.record(transfer, actor(), party.name(), CaseAction.CODE_SENT, channel + " " + masked);
        return detail(transfer);
    }

    /**
     * Accepts the version under review with the code. Wrong codes count attempts and are committed even though the
     * request fails (a separate transaction), so the limit cannot be bypassed.
     */
    @Audited
    public CaseDetail accept(UUID transferId, String code, Integer version, String pdfSha256) {
        Outcome outcome = QuarkusTransaction.requiringNew().call(() -> verifyCode(transferId, code, version,
                pdfSha256));
        if (outcome.error != null) {
            throw outcome.error;
        }
        return outcome.detail;
    }

    record Outcome(CaseDetail detail, RuntimeException error) {
    }

    /**
     * Body of {@link #accept} in its own transaction (package-private for tests). The file is locked first and then the
     * challenge: two acceptances of the same file (both parties at once, or the same code twice) run one after the
     * other, so both are counted and the file moves to the expenses exactly once.
     */
    Outcome verifyCode(UUID transferId, String code, Integer version, String pdfSha256) {
        TransferRequest transfer = access.forParty(transferId);
        transferRepository.lockForUpdate(transfer);
        requireReview(transfer);
        try {
            requireShown(transfer, version, pdfSha256);
        } catch (InvalidStateException outdated) {
            return new Outcome(null, outdated);
        }
        TransferParty party = access.partyOfCaller(transfer);
        if (hasValidAcceptance(transfer, party)) {
            return new Outcome(null, new InvalidStateException(TransferErrorCodes.CASE_ALREADY_ACCEPTED,
                    "You already accepted"));
        }
        Optional<DraftOtp> found = otpRepository.findOpenForUpdate(transfer.getId(), party)
                .filter(otp -> otp.getDraftVersion() == transfer.getReviewVersion());
        if (found.isEmpty()) {
            return new Outcome(null, new InvalidStateException(TransferErrorCodes.CASE_OTP_NOT_REQUESTED,
                    "Ask for a code first"));
        }
        DraftOtp otp = found.get();
        Instant now = Instant.now();
        DraftOtp.Result result = otp.verify(otpCodes.hash(otp.getId(), code), now, caseSettings.otpMaxAttempts());
        switch (result) {
            case ACCEPTED -> {
                DeedDraft draft = draftService.find(transfer, transfer.getReviewVersion());
                DraftAcceptance acceptance = DraftAcceptance.record(otp, draft.getPdfSha256(), origin.ip(),
                        origin.userAgent(), now);
                acceptanceRepository.persist(acceptance);
                eventLog.record(transfer, actor(), party.name(), CaseAction.DRAFT_ACCEPTED,
                        "Versión " + draft.getVersion() + " · " + otp.getChannel() + " · huella "
                                + draft.getPdfSha256().substring(0, 12));
                acceptanceRepository.flush();
                boolean both = acceptanceRepository.listValid(transfer.getId()).stream()
                        .filter(valid -> valid.getDraftVersion() == draft.getVersion())
                        .map(DraftAcceptance::getParty).distinct().count() == 2;
                if (both) {
                    transfer.partiesAccepted("motoria", now);
                    notifier.parties(transfer, "Ambas partes aceptaron el borrador",
                            "Las dos partes aceptaron la versión " + draft.getVersion() + " del borrador de "
                                    + CaseNotifier.label(transfer) + ". Sigue el pago de los gastos del traspaso.");
                    notifier.notary(transfer, "Borrador aceptado " + transfer.getCaseNumber(),
                            "Ambas partes aceptaron la versión " + draft.getVersion() + ".");
                } else {
                    notifier.notary(transfer, "Aceptación del borrador " + transfer.getCaseNumber(),
                            (party == TransferParty.BUYER ? "La parte compradora" : "La parte vendedora")
                                    + " aceptó la versión " + draft.getVersion() + ".");
                }
                return new Outcome(detail(transfer), null);
            }
            case EXPIRED -> {
                return new Outcome(null, new InvalidStateException(TransferErrorCodes.CASE_OTP_EXPIRED,
                        "The code expired; ask for a new one"));
            }
            case LOCKED -> {
                eventLog.record(transfer, actor(), party.name(), CaseAction.CODE_FAILED, "Intentos agotados");
                return new Outcome(null, new QuotaExceededException(TransferErrorCodes.CASE_OTP_LOCKED,
                        "Too many wrong codes; ask for a new one"));
            }
            default -> {
                return new Outcome(null, new InvalidRequestException(TransferErrorCodes.CASE_OTP_INVALID,
                        "Wrong code; " + otp.remainingAttempts(caseSettings.otpMaxAttempts()) + " attempts left"));
            }
        }
    }

    @Audited
    @Transactional
    public CaseDetail uploadDocument(UUID transferId, CaseDocumentType type, UUID mediaId) {
        TransferRequest transfer = access.forParty(transferId);
        if (transfer.getStatus() == TransferStatus.REQUESTED || transfer.getStatus() == TransferStatus.CANCELLED
                || transfer.getStatus() == TransferStatus.REGISTERED) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_INVALID_TRANSITION,
                    "Documents are uploaded once a notary is assigned");
        }
        TransferParty party = access.partyOfCaller(transfer);
        documentService.upload(transfer, type, party.name(), mediaId, access.callerId(), false, party.name());
        notifier.notary(transfer, "Documento nuevo " + transfer.getCaseNumber(),
                "Una parte subió un documento para revisar.");
        return detail(transfer);
    }

    /** Only documents of the caller's own side. */
    @Transactional
    public UrlView documentUrl(UUID transferId, UUID documentId) {
        TransferRequest transfer = access.forParty(transferId);
        TransferParty party = access.partyOfCaller(transfer);
        TransferDocument document = documentService.find(transfer, documentId);
        if (!document.getParty().equals(party.name()) && !document.getUploadedBy().equals(access.callerId())) {
            throw CaseAccess.notFound();
        }
        MediaReadUrl url = documentService.readUrl(transfer, document, actor(), party.name());
        return new UrlView(url.url(), url.expiresAt());
    }

    @Audited
    @Transactional
    public CheckoutView checkout(UUID transferId) {
        TransferRequest transfer = access.forParty(transferId);
        transferRepository.lockForUpdate(transfer);
        ChargeSnapshot charge = feesService.checkout(transfer, access.partyOfCaller(transfer), access.callerId());
        return new CheckoutView(charge.id(), charge.checkoutUrl(), charge.amount(), charge.currency());
    }

    /** The caller's own activity in the file. */
    @Transactional
    public List<EventView> events(UUID transferId) {
        TransferRequest transfer = access.forParty(transferId);
        UUID viewer = access.callerId();
        return eventRepository.listByActor(transfer.getId(), viewer.toString(), 200).stream()
                .map(event -> views.event(event, viewer)).toList();
    }

    private boolean hasValidAcceptance(TransferRequest transfer, TransferParty party) {
        return acceptanceRepository.listValid(transfer.getId()).stream()
                .anyMatch(acceptance -> acceptance.getParty() == party
                        && Objects.equals(acceptance.getDraftVersion(), transfer.getReviewVersion()));
    }

    private static void requireReview(TransferRequest transfer) {
        if (transfer.getStatus() != TransferStatus.PARTIES_REVIEW || transfer.getReviewVersion() == null) {
            throw new InvalidStateException(TransferErrorCodes.CASE_DRAFT_NOT_IN_REVIEW,
                    "There is no draft waiting for your review");
        }
    }

    /**
     * The acceptance covers exactly the text the party saw: the version and the SHA-256 of its PDF must be the ones
     * under review now (a new version sent meanwhile is refused, the party must read it).
     */
    void requireShown(TransferRequest transfer, Integer version, String pdfSha256) {
        DeedDraft draft = draftService.find(transfer, transfer.getReviewVersion());
        if (version == null || version != draft.getVersion() || pdfSha256 == null
                || !pdfSha256.trim().equalsIgnoreCase(draft.getPdfSha256())) {
            throw new InvalidStateException(TransferErrorCodes.CASE_DRAFT_OUTDATED,
                    "The draft under review changed; read the current version before accepting");
        }
    }

    private static int reviewVersion(TransferRequest transfer) {
        if (transfer.getReviewVersion() == null) {
            throw new InvalidStateException(TransferErrorCodes.CASE_DRAFT_NOT_IN_REVIEW, "No draft was sent yet");
        }
        return transfer.getReviewVersion();
    }

    private String role(TransferRequest transfer) {
        return access.partyOfCaller(transfer).name();
    }

    private CaseDetail detail(TransferRequest transfer) {
        return views.detail(transfer, role(transfer), access.callerId());
    }

    private String actor() {
        return access.callerKey();
    }
}
