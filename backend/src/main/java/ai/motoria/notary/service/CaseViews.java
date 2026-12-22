package ai.motoria.notary.service;

import ai.motoria.common.port.FiscalDeviation;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.port.NotarialIdentityPort;
import ai.motoria.common.port.NotarialIdentityPort.NotarialIdentity;
import ai.motoria.common.port.OneTimeCodePort;
import ai.motoria.common.port.TransferCostPort.TransferCostQuote;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.VehicleFiscalValuePort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.notary.domain.DeedDraft;
import ai.motoria.notary.domain.DeedText;
import ai.motoria.notary.domain.DraftAcceptance;
import ai.motoria.notary.domain.DraftChangeRequest;
import ai.motoria.notary.domain.FiscalPriceCheck;
import ai.motoria.notary.domain.OtpChannel;
import ai.motoria.notary.domain.TransferCheck;
import ai.motoria.notary.domain.TransferDocument;
import ai.motoria.notary.domain.TransferFeeCharge;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.dto.NotaryCaseDtos.AcceptanceView;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseDetail;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseSummary;
import ai.motoria.notary.dto.NotaryCaseDtos.ChangeRequestView;
import ai.motoria.notary.dto.NotaryCaseDtos.ChannelOption;
import ai.motoria.notary.dto.NotaryCaseDtos.CheckView;
import ai.motoria.notary.dto.NotaryCaseDtos.CodeChallengeView;
import ai.motoria.notary.dto.NotaryCaseDtos.DocumentView;
import ai.motoria.notary.dto.NotaryCaseDtos.DraftVersionView;
import ai.motoria.notary.dto.NotaryCaseDtos.DraftView;
import ai.motoria.notary.dto.NotaryCaseDtos.EventView;
import ai.motoria.notary.dto.NotaryCaseDtos.FeeShareView;
import ai.motoria.notary.dto.NotaryCaseDtos.FeesView;
import ai.motoria.notary.dto.NotaryCaseDtos.PartyAcceptanceView;
import ai.motoria.notary.dto.NotaryCaseDtos.PartyView;
import ai.motoria.notary.dto.NotaryCaseDtos.RegistryView;
import ai.motoria.notary.dto.NotaryCaseDtos.SigningView;
import ai.motoria.notary.dto.NotaryCaseDtos.TermsView;
import ai.motoria.notary.dto.NotaryCaseDtos.VehicleView;
import ai.motoria.notary.dto.TransferContactResponse;
import ai.motoria.notary.dto.TransferNotaryResponse;
import ai.motoria.notary.repository.CaseEventRepository;
import ai.motoria.notary.repository.DeedDraftRepository;
import ai.motoria.notary.repository.DraftAcceptanceRepository;
import ai.motoria.notary.repository.DraftChangeRequestRepository;
import ai.motoria.notary.repository.DraftOtpRepository;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import ai.motoria.notary.repository.TransferDocumentRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Builds the notarial file for each viewer (add-modulo-notarios D10):
 * <ul>
 *     <li>NOTARY: everything of the file; a party's identity number and contact only with that party's consent in
 *     force (Ley 8968).</li>
 *     <li>SELLER / BUYER: the file without the other party's contact; identity numbers masked; the draft under review,
 *     their own code challenge and their share of the expenses.</li>
 *     <li>MOTORIA (backoffice): everything but identity numbers, which stay masked.</li>
 * </ul>
 */
@ApplicationScoped
public class CaseViews {

    @Inject
    CaseChecksService checksService;

    @Inject
    CaseFeesService feesService;

    @Inject
    DeedDraftRepository draftRepository;

    @Inject
    DraftAcceptanceRepository acceptanceRepository;

    @Inject
    DraftChangeRequestRepository changeRequestRepository;

    @Inject
    DraftOtpRepository otpRepository;

    @Inject
    TransferDocumentRepository documentRepository;

    @Inject
    CaseEventRepository eventRepository;

    @Inject
    NotaryApplicationRepository applicationRepository;

    @Inject
    ListingSalePort listingSalePort;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    NotarialIdentityPort identityPort;

    @Inject
    UserContactPort userContactPort;

    @Inject
    OneTimeCodePort oneTimeCodePort;

    @Inject
    NotarySettings settings;

    @Inject
    NotaryCaseSettings caseSettings;

    @Inject
    DigitalSignaturePort digitalSignaturePort;

    @Inject
    VehicleFiscalValuePort vehicleFiscalValuePort;

    /** Agreed price below this share of the fiscal value: notice to the notary (add-valor-fiscal-estadisticas). */
    @ConfigProperty(name = "motoria.notary.fiscal-warning.min-ratio", defaultValue = "0.5")
    BigDecimal fiscalWarningMinRatio;

    public CaseSummary summary(TransferRequest transfer) {
        Optional<ListingSaleSnapshot> sale = listingSalePort.findSale(transfer.getListingId());
        String plate = vehicleRegistryPort.findVehicle(transfer.getVehicleId()).map(VehicleSnapshot::plate)
                .orElse(null);
        int accepted = (int) acceptanceRepository.listValid(transfer.getId()).stream()
                .filter(acceptance -> Objects.equals(acceptance.getDraftVersion(), transfer.getReviewVersion()))
                .count();
        long openRequests = changeRequestRepository.listByTransfer(transfer.getId()).stream()
                .filter(request -> request.getResolvedAt() == null).count();
        long toReview = documentRepository.listCurrent(transfer.getId()).stream()
                .filter(document -> TransferDocument.PENDING.equals(document.getReviewStatus())).count();
        String version = settings.transferConsentVersion();
        return new CaseSummary(transfer.getId(), transfer.getCaseNumber(), sale.map(TransferViews::titleOf).orElse(null),
                plate, transfer.getStatus(), transfer.stage(), transfer.getScheduledAt(), accepted,
                transfer.getReviewVersion(), openRequests, toReview,
                transfer.hasConsent(TransferParty.SELLER, version) ? name(transfer.getSellerId()) : null,
                transfer.hasConsent(TransferParty.BUYER, version) ? name(transfer.getBuyerId()) : null,
                notary(transfer).map(TransferNotaryResponse::fullName).orElse(null),
                transfer.getStatusChangedAt(), transfer.getCreatedAt());
    }

    public CaseDetail detail(TransferRequest transfer, String role, UUID viewerId) {
        boolean notaryView = CaseAccess.NOTARY.equals(role);
        boolean backoffice = CaseAccess.MOTORIA.equals(role);
        boolean partyView = !notaryView && !backoffice;
        String consentVersion = settings.transferConsentVersion();
        Optional<ListingSaleSnapshot> sale = listingSalePort.findSale(transfer.getListingId());
        Optional<VehicleSnapshot> vehicle = vehicleRegistryPort.findVehicle(transfer.getVehicleId());

        List<DeedDraft> drafts = draftRepository.listByTransfer(transfer.getId());
        List<DraftAcceptance> acceptances = acceptanceRepository.listByTransfer(transfer.getId());
        List<DraftChangeRequest> changeRequests = changeRequestRepository.listByTransfer(transfer.getId());
        List<TransferDocument> documents = documentRepository.listCurrent(transfer.getId());
        List<TransferCheck> checks = transfer.getStatus() == TransferStatus.CANCELLED ? List.of()
                : checksService.refresh(transfer);
        TransferCostQuote quote = feesService.quote(transfer);
        List<TransferFeeCharge> charges = feesService.charges(transfer);
        TransferParty viewerParty = partyView ? transfer.partyOf(viewerId) : null;

        VehicleView vehicleView = new VehicleView(
                vehicle.map(VehicleSnapshot::plate).orElse(null),
                vehicle.flatMap(v -> v.attribute("BRAND")).orElse(sale.map(ListingSaleSnapshot::brand).orElse(null)),
                vehicle.flatMap(v -> v.attribute("STYLE")).orElse(null),
                sale.map(ListingSaleSnapshot::model).orElse(null),
                vehicle.flatMap(v -> v.attribute("YEAR"))
                        .orElse(sale.map(s -> s.modelYear() == null ? null : s.modelYear().toString()).orElse(null)),
                vehicle.flatMap(v -> v.attribute("VIN")).orElse(null),
                vehicle.flatMap(v -> v.attribute("COLOR")).orElse(null),
                transfer.getListingPrice(), transfer.getListingCurrency());

        PartyView seller = party(transfer, TransferParty.SELLER, role, viewerParty, consentVersion);
        PartyView buyer = party(transfer, TransferParty.BUYER, role, viewerParty, consentVersion);

        DraftView draftView = draftView(transfer, drafts, partyView);
        AcceptanceView acceptanceView = acceptanceView(transfer, drafts, acceptances, changeRequests, viewerParty,
                viewerId);
        FeesView feesView = feesView(transfer, quote, charges, viewerParty);

        List<CheckView> checkViews = checks.stream().map(check -> new CheckView(check.getKind(), check.getStatus(),
                check.getSource(), check.getDetail(), check.getEvidenceDocumentId(), check.getCheckedAt())).toList();
        List<DocumentView> documentViews = documents.stream()
                .filter(document -> !partyView || document.getUploadedBy().equals(viewerId)
                        || document.getParty().equals(viewerParty.name()))
                .map(document -> new DocumentView(document.getId(), document.getDocumentType(), document.getParty(),
                        document.getReviewStatus(), document.getRejectionReason(), document.getUploadedAt(),
                        document.getReviewedAt(), document.getUploadedBy().equals(viewerId)))
                .toList();
        List<ChangeRequestView> changeViews = changeRequests.stream()
                .filter(request -> !partyView || request.getParty() == viewerParty)
                .map(request -> new ChangeRequestView(request.getId(), request.getDraftVersion(),
                        request.getParty().name(), request.getComment(), request.getCreatedAt(),
                        request.getResolvedAt(), request.getResolution()))
                .toList();

        SigningView signing = new SigningView(transfer.getSigningMode(), transfer.getScheduledAt(),
                transfer.getSigningPlace(), transfer.getDeedNumber(), transfer.getDeedProtocolRef(),
                transfer.getDeedSignedOn(), digitalSignaturePort.available());
        RegistryView registry = new RegistryView(transfer.getRegistryPresentationNumber(),
                transfer.getRegistryPresentedOn(), transfer.getRegistryDefects(), transfer.getRegistryDefectNotedOn(),
                transfer.getRegistryRegisteredOn());
        long eventCount = partyView ? eventRepository.listByActor(transfer.getId(), viewerId.toString(), 500).size()
                : eventRepository.countByTransfer(transfer.getId());

        return new CaseDetail(transfer.getId(), transfer.getCaseNumber(),
                sale.map(TransferViews::titleOf).orElse(null), transfer.getStatus(), transfer.stage(), role,
                transfer.getCreatedAt(), transfer.getStatusChangedAt(), transfer.getCancellationReason(), vehicleView,
                seller, buyer, notary(transfer).orElse(null),
                new TermsView(transfer.getAgreedPrice(), transfer.getFiscalValue(), transfer.getCostPayer(),
                        transfer.getFeeOverride(), transfer.getFeeOverrideReason(), transfer.getFeeReviewStatus(),
                        transfer.getFeeReviewNote(), partyView ? null : fiscalCheck(transfer, vehicleView)),
                checkViews, documentViews, caseSettings.requiredDocuments(), draftView, acceptanceView, feesView,
                signing, registry, changeViews, eventCount,
                actions(transfer, role, drafts, acceptances, viewerParty, quote, charges));
    }

    /**
     * Notice of an agreed price far below the fiscal value, against similar vehicles (add-valor-fiscal-estadisticas).
     * Never fails the file: without statistics only the configured floor applies.
     */
    FiscalPriceCheck fiscalCheck(TransferRequest transfer, VehicleView vehicle) {
        if (transfer.getAgreedPrice() == null || transfer.getFiscalValue() == null) {
            return null;
        }
        Optional<FiscalDeviation> expected;
        try {
            expected = vehicleFiscalValuePort.expectedDeviation(transfer.getCountryCode(), vehicle.brand(),
                    vehicle.model(), year(vehicle.year()));
        } catch (RuntimeException exception) {
            Log.warnv("Expected fiscal deviation not available for transfer {0}: {1}", transfer.getId(),
                    exception.getClass().getSimpleName());
            expected = Optional.empty();
        }
        return FiscalPriceCheck.evaluate(transfer.getAgreedPrice(), transfer.getFiscalValue(), expected,
                fiscalWarningMinRatio);
    }

    private static Integer year(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value.trim().replaceFirst("\\.0+$", ""));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private PartyView party(TransferRequest transfer, TransferParty party, String role, TransferParty viewerParty,
                            String consentVersion) {
        UUID userId = party == TransferParty.SELLER ? transfer.getSellerId() : transfer.getBuyerId();
        boolean consent = transfer.hasConsent(party, consentVersion);
        boolean notaryView = CaseAccess.NOTARY.equals(role);
        boolean backoffice = CaseAccess.MOTORIA.equals(role);
        if (notaryView && !consent) {
            return new PartyView(party.name(), null, null, null, false, false, null);
        }
        Optional<NotarialIdentity> identity = identityPort.findForDeed(userId);
        String number = identity.map(found -> notaryView ? found.idNumber() : masked(found.idNumberLast4()))
                .orElse(null);
        TransferContactResponse contact = notaryView || backoffice ? userContactPort.findContact(userId)
                .map(found -> new TransferContactResponse(found.fullName(), found.phone(), found.email()))
                .orElse(null) : null;
        return new PartyView(party.name(), identity.map(NotarialIdentity::fullName).orElse(null),
                identity.map(NotarialIdentity::idType).orElse(null), number,
                identity.map(found -> found.identityRank() >= 2).orElse(false), consent, contact);
    }

    static String masked(String last4) {
        return last4 == null ? null : "•••••" + last4;
    }

    private DraftView draftView(TransferRequest transfer, List<DeedDraft> drafts, boolean partyView) {
        Integer latest = drafts.isEmpty() ? null : drafts.get(drafts.size() - 1).getVersion();
        Integer review = transfer.getReviewVersion();
        DeedDraft shown = null;
        if (partyView) {
            shown = review == null ? null
                    : drafts.stream().filter(draft -> draft.getVersion() == review).findFirst().orElse(null);
        } else if (!drafts.isEmpty()) {
            shown = drafts.get(drafts.size() - 1);
        }
        List<DraftVersionView> versions = drafts.stream()
                .filter(draft -> !partyView || review != null && draft.getVersion() <= review)
                .map(draft -> new DraftVersionView(draft.getVersion(), draft.getCreatedAt(), draft.getChangeNote(),
                        draft.getPdfSha256(), draft.getPdfSize(), review != null && draft.getVersion() <= review))
                .toList();
        boolean editable = !partyView && TransferStatus.DRAFT_EDITABLE.contains(transfer.getStatus())
                && transfer.getFeesPaidAt() == null;
        return new DraftView(latest, review, transfer.getReviewSentAt(), shown == null ? null : shown.getBody(),
                shown == null ? null : shown.getVersion(),
                shown == null ? List.of() : DeedText.pending(shown.getBody()), versions, editable);
    }

    private AcceptanceView acceptanceView(TransferRequest transfer, List<DeedDraft> drafts,
                                          List<DraftAcceptance> acceptances, List<DraftChangeRequest> changeRequests,
                                          TransferParty viewerParty, UUID viewerId) {
        Integer review = transfer.getReviewVersion();
        String sha = review == null ? null : drafts.stream().filter(draft -> draft.getVersion() == review)
                .map(DeedDraft::getPdfSha256).findFirst().orElse(null);
        List<PartyAcceptanceView> parties = new ArrayList<>();
        for (TransferParty party : List.of(TransferParty.SELLER, TransferParty.BUYER)) {
            Optional<DraftAcceptance> accepted = acceptances.stream()
                    .filter(acceptance -> acceptance.isValid() && acceptance.getParty() == party
                            && Objects.equals(acceptance.getDraftVersion(), review))
                    .findFirst();
            Optional<DraftChangeRequest> asked = changeRequests.stream()
                    .filter(request -> request.getParty() == party && request.getResolvedAt() == null
                            && Objects.equals(request.getDraftVersion(), review))
                    .findFirst();
            if (accepted.isPresent()) {
                DraftAcceptance found = accepted.get();
                parties.add(new PartyAcceptanceView(party.name(), "ACCEPTED", found.getAcceptedAt(), found.getChannel(),
                        found.getMaskedDestination(), found.getPdfSha256(), null));
            } else if (asked.isPresent()) {
                parties.add(new PartyAcceptanceView(party.name(), "CHANGES_REQUESTED", asked.get().getCreatedAt(), null,
                        null, null, asked.get().getComment()));
            } else {
                parties.add(new PartyAcceptanceView(party.name(), "PENDING", null, null, null, null, null));
            }
        }
        CodeChallengeView code = null;
        List<ChannelOption> options = List.of();
        if (viewerParty != null) {
            code = otpRepository.findOpen(transfer.getId(), viewerParty)
                    .filter(otp -> Objects.equals(otp.getDraftVersion(), review))
                    .map(otp -> new CodeChallengeView(otp.getChannel(), otp.getMaskedDestination(), otp.getExpiresAt(),
                            otp.remainingAttempts(caseSettings.otpMaxAttempts()),
                            Math.max(caseSettings.otpMaxSends() - otp.getSends(), 0)))
                    .orElse(null);
            options = channels().stream()
                    .map(channel -> new ChannelOption(channel, oneTimeCodePort.maskedDestination(viewerId,
                            channel.name())))
                    .filter(option -> option.maskedDestination() != null)
                    .toList();
        }
        return new AcceptanceView(review, sha, parties, code, channels(), options);
    }

    List<OtpChannel> channels() {
        return caseSettings.otpChannels().stream().map(OtpChannel::valueOf).toList();
    }

    private static final java.util.Set<String> AFTER_CANCEL = java.util.Set.of(TransferFeeCharge.HELD,
            TransferFeeCharge.RETAINED, TransferFeeCharge.REFUNDED);

    private FeesView feesView(TransferRequest transfer, TransferCostQuote quote, List<TransferFeeCharge> charges,
                              TransferParty viewerParty) {
        if (quote == null) {
            return new FeesView(null, null, null, null, null, null, null, null, null, CaseFeesService.CURRENCY,
                    transfer.getCostPayer(), transfer.getFeeOverrideReason(), null, List.of(), null,
                    transfer.getFeesPaidAt(), transfer.getFeesPaidVia(), transfer.getInvoiceNumber());
        }
        Map<TransferParty, BigDecimal> shares = CaseFeesService.shares(transfer.getCostPayer(), quote.total());
        List<FeeShareView> shareViews = shares.entrySet().stream().map(entry -> {
            Optional<TransferFeeCharge> after = charges.stream()
                    .filter(charge -> charge.getParty() == entry.getKey())
                    .filter(charge -> AFTER_CANCEL.contains(charge.getStatus()))
                    .findFirst();
            if (after.isPresent()) {
                return new FeeShareView(entry.getKey().name(), entry.getValue(), after.get().getStatus(),
                        after.get().getId(), after.get().getRetainedAmount());
            }
            String status = transfer.getFeesPaidAt() != null ? "PAID" : charges.stream()
                    .filter(charge -> charge.getParty() == entry.getKey())
                    .map(TransferFeeCharge::getStatus)
                    .filter(found -> !TransferFeeCharge.CLOSED.equals(found))
                    .reduce((first, second) -> TransferFeeCharge.PAID.equals(second) ? second : first)
                    .orElse("DUE");
            return new FeeShareView(entry.getKey().name(), entry.getValue(), status, null, null);
        }).toList();
        return new FeesView(quote.base(), quote.referenceFees(), quote.notaryFees(), quote.vatPct(), quote.vat(),
                quote.transferTaxPct(), quote.transferTax(), quote.registryAndStamps(), quote.total(),
                CaseFeesService.CURRENCY, transfer.getCostPayer(), transfer.getFeeOverrideReason(), quote.source(),
                shareViews, viewerParty == null ? null : shares.getOrDefault(viewerParty, BigDecimal.ZERO),
                transfer.getFeesPaidAt(), transfer.getFeesPaidVia(), transfer.getInvoiceNumber());
    }

    private List<String> actions(TransferRequest transfer, String role, List<DeedDraft> drafts,
                                 List<DraftAcceptance> acceptances, TransferParty viewerParty,
                                 TransferCostQuote quote, List<TransferFeeCharge> charges) {
        TransferStatus status = transfer.getStatus();
        boolean paid = transfer.getFeesPaidAt() != null;
        boolean open = status != TransferStatus.CANCELLED && status != TransferStatus.REGISTERED;
        List<String> actions = new ArrayList<>();
        if (CaseAccess.NOTARY.equals(role)) {
            if (TransferStatus.BEFORE_SIGNATURE.contains(status) && !paid) {
                actions.add("EDIT_TERMS");
            }
            if (open) {
                actions.add("CHECKS");
                actions.add("DOCUMENTS");
            }
            if (TransferStatus.DRAFT_EDITABLE.contains(status) && !paid) {
                actions.add("EDIT_DRAFT");
                Integer latest = drafts.isEmpty() ? null : drafts.get(drafts.size() - 1).getVersion();
                if (latest != null && (transfer.getReviewVersion() == null || latest > transfer.getReviewVersion())) {
                    actions.add("SEND_DRAFT");
                }
            }
            if (status == TransferStatus.FEES_PENDING && !paid && !transfer.feesAwaitReview()) {
                actions.add("RECORD_PAYMENT");
            }
            if (paid && open) {
                actions.add("INVOICE");
            }
            if (status == TransferStatus.FEES_PENDING && paid || status == TransferStatus.SCHEDULED) {
                actions.add("SCHEDULE");
            }
            if (status == TransferStatus.SCHEDULED) {
                actions.add("SIGN");
            }
            if (status == TransferStatus.SIGNED || status == TransferStatus.DEFECTIVE) {
                actions.add("PRESENT");
            }
            if (status == TransferStatus.PRESENTED) {
                actions.add("DEFECTIVE");
                actions.add("REGISTER");
            }
        } else if (CaseAccess.MOTORIA.equals(role)) {
            if (status.isAssignable() && status != TransferStatus.REQUESTED) {
                actions.add("REASSIGN");
            }
            if (status.isCancellable()) {
                actions.add("CANCEL");
            }
            if (transfer.feesAwaitReview()) {
                actions.add("REVIEW_FEES");
            }
            if (charges.stream().anyMatch(charge -> TransferFeeCharge.HELD.equals(charge.getStatus()))) {
                actions.add("DECIDE_HELD_FEES");
            }
        } else if (viewerParty != null) {
            boolean accepted = acceptances.stream().anyMatch(acceptance -> acceptance.isValid()
                    && acceptance.getParty() == viewerParty
                    && Objects.equals(acceptance.getDraftVersion(), transfer.getReviewVersion()));
            if (status == TransferStatus.PARTIES_REVIEW && !accepted) {
                actions.add("ACCEPT");
                actions.add("REQUEST_CHANGE");
            }
            if (status == TransferStatus.FEES_PENDING && !paid && quote != null && !transfer.feesAwaitReview()
                    && CaseFeesService.shares(transfer.getCostPayer(), quote.total()).containsKey(viewerParty)
                    && charges.stream().noneMatch(charge -> charge.getParty() == viewerParty
                    && TransferFeeCharge.PAID.equals(charge.getStatus()))) {
                actions.add("PAY_FEES");
            }
            if (open && status != TransferStatus.REQUESTED) {
                actions.add("DOCUMENTS");
            }
            if (status.isCancellable()) {
                actions.add("CANCEL");
            }
        }
        return actions;
    }

    public EventView event(ai.motoria.notary.domain.CaseEvent event, UUID viewerId) {
        return new EventView(event.getOccurredAt(), event.getActorRole(), event.getAction(), event.getDetail(),
                viewerId != null && event.getActorId().equals(viewerId.toString()));
    }

    private Optional<TransferNotaryResponse> notary(TransferRequest transfer) {
        return transfer.getNotaryApplicationId() == null ? Optional.empty()
                : applicationRepository.findByIdOptional(transfer.getNotaryApplicationId())
                        .map(application -> TransferViews.notaryOf(application, settings.today()))
                        .map(found -> found.frozen() && !TransferStatus.OPEN.contains(transfer.getStatus())
                                ? new TransferNotaryResponse(found.applicationId(), found.fullName(), found.officeName(),
                                        found.officeProvince(), found.professionalPhone(), found.professionalEmail())
                                : found);
    }

    private String name(UUID userId) {
        return userContactPort.findContact(userId).map(found -> found.fullName()).orElse(null);
    }
}
