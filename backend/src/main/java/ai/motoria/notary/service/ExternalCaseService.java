package ai.motoria.notary.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.exception.QuotaExceededException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.ExternalInvitationPort;
import ai.motoria.common.port.NotarialIdentityPort;
import ai.motoria.common.port.NotarialIdentityPort.NotarialIdentity;
import ai.motoria.common.security.IdNumberHasher;
import ai.motoria.common.security.PersonalDataCipher;
import ai.motoria.notary.domain.CaseAction;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.NotaryIdType;
import ai.motoria.notary.domain.ProtectedIdNumber;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferPartyInvite;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.dto.NotaryCaseDtos.AcceptInviteRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseDetail;
import ai.motoria.notary.dto.NotaryCaseDtos.ExternalCaseCreated;
import ai.motoria.notary.dto.NotaryCaseDtos.ExternalCaseRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.ExternalPartyRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.InviteAccepted;
import ai.motoria.notary.dto.NotaryCaseDtos.InviteLink;
import ai.motoria.notary.dto.NotaryCaseDtos.InvitePreview;
import ai.motoria.notary.dto.NotaryCaseDtos.ResendInviteRequest;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import ai.motoria.notary.repository.TransferPartyInviteRepository;
import ai.motoria.notary.repository.TransferRequestRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * «Traspaso de un vehículo fuera de Motoria» (add-tramite-notarial-externo): an allied notary, approved and with every
 * credential in force, opens the notarial file of a vehicle that has no listing in Motoria. The notary declares the
 * vehicle and the two parties; each party gets an invitation to enter the file with their own account, where they
 * consent to share their data with the notary (Ley 8968) and follow the same flow as any file: documents, draft,
 * acceptance with a one-time code and expenses.
 * <p>
 * Nothing the notary declares is verified by Motoria: the vehicle of an external file has no seal nor certification,
 * and its checks stay pending until the notary does them.
 */
@ApplicationScoped
public class ExternalCaseService {

    static final String INVITE_PATH = "/transfers/invite#";
    private static final Pattern PASSPORT = Pattern.compile("[A-Z0-9]{5,20}");
    private static final Pattern PLATE = Pattern.compile("[A-Z0-9]{3,12}");
    private static final int TOKEN_BYTES = 32;

    private final SecureRandom random = new SecureRandom();

    @Inject
    CaseAccess access;

    @Inject
    CaseViews views;

    @Inject
    CaseParties parties;

    @Inject
    CaseEventLog eventLog;

    @Inject
    CaseNotifier notifier;

    @Inject
    CaseFeesService feesService;

    @Inject
    TransferRequestRepository transferRepository;

    @Inject
    TransferPartyInviteRepository inviteRepository;

    @Inject
    NotaryApplicationRepository applications;

    @Inject
    NotarialIdentityPort identityPort;

    @Inject
    ExternalInvitationPort invitationPort;

    @Inject
    PersonalDataCipher cipher;

    @Inject
    IdNumberHasher hasher;

    @Inject
    NotarySettings settings;

    @Inject
    NotaryCaseSettings caseSettings;

    // The notary ------------------------------------------------------------------------------------------------------

    /**
     * Opens the file. Rules:
     * <ul>
     *     <li>the caller is an allied notary that could be assigned a transfer today: ACTIVE, every required credential
     *     verified and in force, consents in force (TRANSFER_EXTERNAL_NOT_ALLOWED otherwise);</li>
     *     <li>the notary declares that both parties authorised sharing their data to invite them;</li>
     *     <li>seller and buyer are two different people, and neither is the notary;</li>
     *     <li>one open external file per notary and plate (TRANSFER_EXTERNAL_DUPLICATE).</li>
     * </ul>
     * The links of the invitations are returned only here (and when resent): Motoria keeps their hash.
     */
    @Audited
    @Transactional
    public ExternalCaseCreated open(ExternalCaseRequest request) {
        if (!caseSettings.externalEnabled()) {
            throw new BusinessRuleException(TransferErrorCodes.TRANSFER_EXTERNAL_DISABLED,
                    "External files are not available");
        }
        UUID notaryUserId = access.callerId();
        NotaryApplication notary = applications.findByUser(notaryUserId)
                .filter(application -> application.isAssignable(settings.today()))
                .orElseThrow(() -> new ForbiddenOperationException(TransferErrorCodes.TRANSFER_EXTERNAL_NOT_ALLOWED,
                        "Only an allied notary with every credential in force can open a file"));
        if (!Boolean.TRUE.equals(request.partiesAuthorized())) {
            throw invalid("The notary must declare that both parties authorised sharing their data");
        }
        String plate = normalizePlate(request.plate());
        int maxYear = settings.today().getYear() + 1;
        if (request.year() > maxYear) {
            throw invalid("The year of the vehicle cannot be after " + maxYear);
        }
        Declared seller = declared(request.seller());
        Declared buyer = declared(request.buyer());
        if (seller.person().idNumber().hash().equals(buyer.person().idNumber().hash())) {
            throw invalid("The seller and the buyer must be two different people");
        }
        if (hasher.hash(seller.number()).equals(notary.getIdNumberHash())
                || hasher.hash(buyer.number()).equals(notary.getIdNumberHash())) {
            throw invalid("The notary cannot be a party of the file");
        }
        if (transferRepository.countOpenExternal(notaryUserId, plate) > 0) {
            throw duplicate();
        }
        if (transferRepository.countOpenExternal(notaryUserId, null) >= caseSettings.externalMaxOpenPerNotary()) {
            throw new QuotaExceededException(TransferErrorCodes.TRANSFER_EXTERNAL_DUPLICATE,
                    "Too many open external files");
        }
        Instant now = Instant.now();
        TransferRequest transfer = TransferRequest.external(
                new TransferRequest.ExternalVehicle(plate, clean(request.brand()), clean(request.model()),
                        request.year()),
                notary.getCountryCode(), request.declaredPrice(), request.currency(),
                request.costPayer() == null ? TransferCostPayer.BUYER : request.costPayer(), notary.getId(),
                notaryUserId, now);
        transfer.numberCase(transferRepository.nextCaseNumber(settings.today().getYear()));
        try {
            transferRepository.persistAndFlush(transfer);
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw duplicate();
            }
            throw exception;
        }
        String actor = notaryUserId.toString();
        eventLog.record(transfer, actor, CaseAccess.NOTARY, CaseAction.EXTERNAL_CASE_OPENED,
                "Vehículo fuera de Motoria, placa " + plate + ". Datos declarados por la notaría, sin verificar.");
        List<InviteLink> links = new ArrayList<>();
        links.add(invite(transfer, TransferParty.SELLER, seller.person(), notary, now, actor));
        links.add(invite(transfer, TransferParty.BUYER, buyer.person(), notary, now, actor));
        return new ExternalCaseCreated(transfer.getId(), transfer.getCaseNumber(), links);
    }

    /** A new link for a party that has not entered yet; the former link stops working. */
    @Audited
    @Transactional
    public InviteLink resendInvite(UUID transferId, TransferParty party, ResendInviteRequest request) {
        TransferRequest transfer = access.forNotary(transferId);
        requireExternal(transfer);
        if (!TransferStatus.BEFORE_SIGNATURE.contains(transfer.getStatus())) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_INVALID_TRANSITION,
                    "The file no longer takes invitations");
        }
        TransferPartyInvite invite = inviteRepository.findByParty(transfer.getId(), party)
                .orElseThrow(ExternalCaseService::inviteNotFound);
        NotaryApplication notary = applications.findByIdOptional(transfer.getNotaryApplicationId()).orElseThrow();
        Instant now = Instant.now();
        String token = newToken();
        String email = request == null || request.email() == null ? null : cleanEmail(request.email());
        String phone = request == null ? null : cleanPhone(request.phone());
        invite.resend(sha256(token), email, phone, now, caseSettings.externalInviteTtl(),
                caseSettings.externalInviteMaxSends());
        return send(transfer, invite, notary, token, access.callerKey());
    }

    /**
     * The notary cancels a file they opened (a mistake in the data, the sale fell through). Only external files: a
     * transfer born from a listing is cancelled by its parties or by Motoria. What was paid online goes back as in any
     * cancellation; the people who never entered the file are forgotten.
     */
    @Audited
    @Transactional
    public CaseDetail cancel(UUID transferId, String reason) {
        TransferRequest transfer = access.forNotary(transferId);
        requireExternal(transfer);
        transferRepository.lockForUpdate(transfer);
        String actor = access.callerKey();
        transfer.cancel(reason, true, actor, Instant.now());
        feesService.refundOnCancel(transfer, actor, CaseAccess.NOTARY);
        notifier.parties(transfer, "Traspaso cancelado",
                "La notaría canceló " + CaseNotifier.label(transfer) + ". Motivo: " + transfer.getCancellationReason());
        parties.forgetUnlinked(transfer);
        return views.detail(transfer, CaseAccess.NOTARY, access.callerId());
    }

    // The invited person ----------------------------------------------------------------------------------------------

    /**
     * What the invitation is for, before accepting it. An unknown token, one of a cancelled file and one already used
     * by another account answer the same 404: holding a token says nothing about a file.
     */
    @Transactional
    public InvitePreview preview(String token) {
        UUID userId = access.callerId();
        TransferPartyInvite invite = inviteRepository.findByTokenHash(sha256(token))
                .orElseThrow(ExternalCaseService::inviteNotFound);
        TransferRequest transfer = usable(invite, userId);
        Instant now = Instant.now();
        boolean mine = invite.isLinked();
        if (!mine && invite.isExpired(now)) {
            throw expired();
        }
        Optional<NotaryApplication> notary = applications.findByIdOptional(transfer.getNotaryApplicationId());
        return new InvitePreview(mine ? "LINKED" : "OPEN", mine ? transfer.getId() : null, transfer.getCaseNumber(),
                invite.getParty().name(), invite.getFullName(), CaseViews.masked(invite.getIdNumberLast4()),
                notary.map(NotaryApplication::getFullName).orElse(null),
                notary.map(NotaryApplication::getOfficeName).orElse(null), transfer.getExternalPlate(),
                transfer.getExternalBrand(), transfer.getExternalModel(), transfer.getExternalYear(),
                settings.transferConsentVersion(), invite.getExpiresAt());
    }

    /**
     * Links the caller's account as the invited party, once, with their consent to share their data with the notary of
     * the file (Ley 8968: express, for the text currently shown). Refused when the account is the notary's or the other
     * party's, and when the verified identity of the account is not the one the notary declared.
     */
    @Audited
    @Transactional
    public InviteAccepted accept(AcceptInviteRequest request) {
        UUID userId = access.callerId();
        TransferPartyInvite invite = inviteRepository.findByTokenHashForUpdate(sha256(request.token()))
                .orElseThrow(ExternalCaseService::inviteNotFound);
        TransferRequest transfer = usable(invite, userId);
        if (invite.isLinked()) {
            // The same account again (a double click, the link opened twice): nothing changes.
            return new InviteAccepted(transfer.getId(), invite.getParty().name());
        }
        Instant now = Instant.now();
        if (invite.isExpired(now)) {
            throw expired();
        }
        if (!Boolean.TRUE.equals(request.consent())) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_CONSENT_PENDING,
                    "Entering the file needs the consent to share the data with the notary");
        }
        String version = settings.transferConsentVersion();
        if (!version.equals(request.consentVersion())) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_CONSENT_VERSION_OUTDATED,
                    "The consent text changed; read it again");
        }
        transferRepository.lockForUpdate(transfer);
        TransferParty party = invite.getParty();
        Optional<String> verifiedNumber = identityPort.findForDeed(userId)
                .filter(identity -> identity.identityRank() >= 2)
                .map(NotarialIdentity::idNumber)
                .filter(number -> number != null && !number.isBlank());
        // Compared by keyed hash: the declared number is never decrypted for this.
        if (verifiedNumber.isPresent() && !hasher.hash(IdNumberHasher.normalize(verifiedNumber.get()))
                .equals(invite.getIdNumberHash())) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_INVITE_IDENTITY_MISMATCH,
                    "The verified identity of this account is not the one of the invited person");
        }
        transfer.linkParty(party, userId);
        transfer.grantConsent(party, version, now);
        invite.link(userId, version, now);
        eventLog.record(transfer, userId.toString(), party.name(), CaseAction.PARTY_LINKED,
                "Consentimiento versión " + version);
        notifier.notary(transfer, "Una parte entró a " + transfer.getCaseNumber(),
                (party == TransferParty.BUYER ? "La parte compradora" : "La parte vendedora")
                        + " aceptó la invitación y dio su consentimiento."
                        + (transfer.partiesLinked() ? " Ya puede enviar el borrador a las dos partes." : ""));
        return new InviteAccepted(transfer.getId(), party.name());
    }

    // ----------------------------------------------------------------------------------------------------------------

    /**
     * The file of the invitation, when this account may still use it. A cancelled file, an invitation used by another
     * account and a caller who is the notary of the file all answer as a missing invitation.
     */
    private TransferRequest usable(TransferPartyInvite invite, UUID userId) {
        TransferRequest transfer = transferRepository.findByIdOptional(invite.getTransferId())
                .filter(found -> found.isExternal() && found.getStatus() != TransferStatus.CANCELLED)
                .orElseThrow(ExternalCaseService::inviteNotFound);
        if (invite.isLinked() && !invite.getLinkedUserId().equals(userId)) {
            throw inviteNotFound();
        }
        if (!invite.isLinked() && userId.equals(transfer.getNotaryUserId())) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_INVITE_NOT_USABLE,
                    "The notary of the file cannot be one of its parties");
        }
        return transfer;
    }

    private InviteLink invite(TransferRequest transfer, TransferParty party, TransferPartyInvite.Person person,
                              NotaryApplication notary, Instant now, String actor) {
        String token = newToken();
        TransferPartyInvite invite = TransferPartyInvite.invite(transfer.getId(), party, person, sha256(token), now,
                caseSettings.externalInviteTtl());
        inviteRepository.persist(invite);
        return send(transfer, invite, notary, token, actor);
    }

    private InviteLink send(TransferRequest transfer, TransferPartyInvite invite, NotaryApplication notary,
                            String token, String actor) {
        String role = invite.getParty() == TransferParty.BUYER ? "compradora" : "vendedora";
        String office = notary.getOfficeName() == null ? notary.getFullName() : notary.getOfficeName();
        boolean emailed = invitationPort.sendEmail(invite.getEmail(), "Invitación a su trámite de traspaso",
                "La notaría " + office + " (" + notary.getFullName() + ") abrió en Motoria el expediente "
                        + transfer.getCaseNumber() + " para el traspaso del vehículo placa "
                        + transfer.getExternalPlate() + " y le invita como parte " + role + ".\n\n"
                        + "Entre con su cuenta de Motoria (si no tiene una, puede crearla en el momento) para revisar "
                        + "el borrador de la escritura, subir sus documentos y seguir el trámite. Antes de entrar "
                        + "le pediremos su consentimiento para compartir sus datos con la notaría.\n\n"
                        + "Este vehículo no se vendió por Motoria: Motoria no ha verificado el vehículo ni los datos "
                        + "del trámite. El enlace es personal, vence y sirve una sola vez.",
                "Entrar al expediente", INVITE_PATH + token);
        // The log never carries the address nor the link.
        eventLog.record(transfer, actor, CaseAccess.NOTARY, CaseAction.PARTY_INVITED,
                "Parte " + role + (emailed ? ", por correo" : ", enlace entregado a la notaría"));
        return new InviteLink(invite.getParty().name(), caseSettings.portalBaseUrl() + INVITE_PATH + token,
                invite.getExpiresAt(), emailed);
    }

    private record Declared(TransferPartyInvite.Person person, String number) {
    }

    private Declared declared(ExternalPartyRequest request) {
        String number = IdNumberHasher.normalize(request.idNumber());
        boolean valid = switch (request.idType()) {
            case "NATIONAL_ID" -> NotaryIdType.NATIONAL_ID.accepts(number);
            case "RESIDENT_ID" -> NotaryIdType.RESIDENT_ID.accepts(number);
            case "PASSPORT" -> PASSPORT.matcher(number).matches();
            default -> false;
        };
        if (!valid) {
            throw invalid("The identity number does not match its type");
        }
        String last4 = number.length() <= 4 ? number : number.substring(number.length() - 4);
        ProtectedIdNumber protectedNumber = new ProtectedIdNumber(cipher.encrypt(number), hasher.hash(number), last4);
        return new Declared(new TransferPartyInvite.Person(clean(request.fullName()), request.idType(),
                protectedNumber, cleanEmail(request.email()), cleanPhone(request.phone())), number);
    }

    static String normalizePlate(String plate) {
        String normalized = plate == null ? "" : plate.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        if (!PLATE.matcher(normalized).matches()) {
            throw invalid("The plate is not valid");
        }
        return normalized;
    }

    private static String clean(String text) {
        return text.trim().replaceAll("\\s+", " ");
    }

    private static String cleanEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String cleanPhone(String phone) {
        return phone == null || phone.isBlank() ? null : phone.trim();
    }

    private String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** The token has 256 random bits: a plain SHA-256 is enough to look it up without storing it. */
    static String sha256(String token) {
        return DraftService.sha256(token.getBytes(StandardCharsets.UTF_8));
    }

    private static void requireExternal(TransferRequest transfer) {
        if (!transfer.isExternal()) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_NOT_EXTERNAL,
                    "Only a file opened by its notary");
        }
    }

    private static InvalidRequestException invalid(String message) {
        return new InvalidRequestException(TransferErrorCodes.TRANSFER_EXTERNAL_INVALID, message);
    }

    private static InvalidStateException duplicate() {
        return new InvalidStateException(TransferErrorCodes.TRANSFER_EXTERNAL_DUPLICATE,
                "There is already an open file for this plate");
    }

    private static InvalidStateException expired() {
        return new InvalidStateException(TransferErrorCodes.TRANSFER_INVITE_EXPIRED,
                "The invitation expired; ask the notary for a new one");
    }

    private static NotFoundException inviteNotFound() {
        return new NotFoundException(TransferErrorCodes.TRANSFER_INVITE_NOT_FOUND, "Invitation not found");
    }
}
