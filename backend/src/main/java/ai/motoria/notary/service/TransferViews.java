package ai.motoria.notary.service;

import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.dto.TransferConsentResponse;
import ai.motoria.notary.dto.TransferContactResponse;
import ai.motoria.notary.dto.TransferNotaryResponse;
import ai.motoria.notary.dto.TransferResponse;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Builds the transfer views and applies the privacy rule (add-citas-y-compraventa, design D8): the notary sees a
 * party's contact only while that party's consent is in force for the current text version; the backoffice sees both;
 * the parties see the notary's professional data, never each other's contact here. {@code granted} in each consent
 * view is false when the stored version is not the current one, so the portal asks for the consent again.
 */
@ApplicationScoped
public class TransferViews {

    public static final String BUYER = "BUYER";
    public static final String SELLER = "SELLER";
    public static final String NOTARY = "NOTARY";
    public static final String MOTORIA = "MOTORIA";

    @Inject
    NotaryApplicationRepository applicationRepository;

    @Inject
    ListingSalePort listingSalePort;

    @Inject
    UserContactPort userContactPort;

    @Inject
    NotarySettings settings;

    @Inject
    CaseParties caseParties;

    public List<TransferResponse> forParty(List<TransferRequest> transfers, UUID viewerId) {
        Lookups lookups = new Lookups();
        return transfers.stream().map(transfer -> forParty(transfer, viewerId, lookups)).toList();
    }

    public TransferResponse forParty(TransferRequest transfer, UUID viewerId) {
        return forParty(transfer, viewerId, new Lookups());
    }

    public List<TransferResponse> forNotary(List<TransferRequest> transfers) {
        Lookups lookups = new Lookups();
        return transfers.stream().map(transfer -> forNotary(transfer, lookups)).toList();
    }

    public TransferResponse forNotary(TransferRequest transfer) {
        return forNotary(transfer, new Lookups());
    }

    public List<TransferResponse> forBackoffice(List<TransferRequest> transfers) {
        Lookups lookups = new Lookups();
        return transfers.stream().map(transfer -> forBackoffice(transfer, lookups)).toList();
    }

    public TransferResponse forBackoffice(TransferRequest transfer) {
        return forBackoffice(transfer, new Lookups());
    }

    private TransferResponse forParty(TransferRequest transfer, UUID viewerId, Lookups lookups) {
        String role = transfer.partyOf(viewerId) == TransferParty.SELLER ? SELLER : BUYER;
        return build(transfer, role, null, null, List.of(), lookups);
    }

    private TransferResponse forNotary(TransferRequest transfer, Lookups lookups) {
        String version = settings.transferConsentVersion();
        TransferContactResponse buyer = notaryContact(transfer, TransferParty.BUYER, version);
        TransferContactResponse seller = notaryContact(transfer, TransferParty.SELLER, version);
        return build(transfer, NOTARY, buyer, seller, List.copyOf(transfer.getStatus().notaryMoves()), lookups);
    }

    private TransferResponse forBackoffice(TransferRequest transfer, Lookups lookups) {
        return build(transfer, MOTORIA, backofficeContact(transfer, TransferParty.BUYER),
                backofficeContact(transfer, TransferParty.SELLER), List.of(), lookups);
    }

    /**
     * The notary sees a party's contact only with that party's consent in force. In an external file
     * (add-tramite-notarial-externo) the contact is the one the notary declared, visible to them also while the party
     * has not entered the file.
     */
    private TransferContactResponse notaryContact(TransferRequest transfer, TransferParty party, String version) {
        if (transfer.isExternal()) {
            return CaseParties.visibleToNotary(transfer, party, version)
                    ? caseParties.declared(transfer, party).map(CaseParties::contact).orElse(null) : null;
        }
        return transfer.hasConsent(party, version) ? contact(transfer.partyUserId(party)) : null;
    }

    private TransferContactResponse backofficeContact(TransferRequest transfer, TransferParty party) {
        if (transfer.isExternal()) {
            return caseParties.declared(transfer, party).map(CaseParties::contact).orElse(null);
        }
        return contact(transfer.partyUserId(party));
    }

    private TransferResponse build(TransferRequest transfer, String viewerRole, TransferContactResponse buyerContact,
                                   TransferContactResponse sellerContact, List<TransferStatus> moves,
                                   Lookups lookups) {
        String title = transfer.isExternal() ? CaseParties.vehicleTitle(transfer)
                : lookups.titles.computeIfAbsent(transfer.getListingId(),
                        id -> listingSalePort.findSale(id).map(TransferViews::titleOf).orElse(""));
        TransferNotaryResponse notary = transfer.getNotaryApplicationId() == null ? null
                : lookups.notaries.computeIfAbsent(transfer.getNotaryApplicationId(),
                        id -> applicationRepository.findByIdOptional(id)
                                .map(application -> notaryOf(application, settings.today())).orElse(null));
        if (notary != null && notary.frozen() && !TransferStatus.OPEN.contains(transfer.getStatus())) {
            // A closed file is not frozen: nothing is left to reassign.
            notary = new TransferNotaryResponse(notary.applicationId(), notary.fullName(), notary.officeName(),
                    notary.officeProvince(), notary.professionalPhone(), notary.professionalEmail(), false);
        }
        String currentVersion = settings.transferConsentVersion();
        return new TransferResponse(
                transfer.getId(),
                transfer.getListingId(),
                title.isEmpty() ? null : title,
                transfer.getAppointmentId(),
                transfer.getStatus(),
                transfer.getRequestedByParty(),
                transfer.getCostPayer(),
                transfer.getListingPrice(),
                transfer.getListingCurrency(),
                viewerRole,
                notary,
                transfer.getScheduledAt(),
                transfer.getStatusNote(),
                transfer.getCancellationReason(),
                new TransferConsentResponse(transfer.hasConsent(TransferParty.BUYER, currentVersion),
                        transfer.getBuyerConsentVersion(), transfer.getBuyerConsentAt(),
                        transfer.getBuyerConsentRevokedAt()),
                new TransferConsentResponse(transfer.hasConsent(TransferParty.SELLER, currentVersion),
                        transfer.getSellerConsentVersion(), transfer.getSellerConsentAt(),
                        transfer.getSellerConsentRevokedAt()),
                buyerContact,
                sellerContact,
                moves,
                currentVersion,
                transfer.getStatusChangedAt(),
                transfer.getCreatedAt(),
                transfer.getOrigin(),
                transfer.getExternalPlate());
    }

    private TransferContactResponse contact(UUID userId) {
        return userContactPort.findContact(userId)
                .map(snapshot -> new TransferContactResponse(snapshot.fullName(), snapshot.phone(), snapshot.email()))
                .orElse(null);
    }

    /** {@code frozen}: the notary is suspended or has a lapsed credential, so the backoffice reassigns the file. */
    static TransferNotaryResponse notaryOf(NotaryApplication application, LocalDate today) {
        return new TransferNotaryResponse(application.getId(), application.getFullName(), application.getOfficeName(),
                application.getOfficeProvince(), application.getProfessionalPhone(),
                application.getProfessionalEmail(), !application.inGoodStanding(today));
    }

    static String titleOf(ListingSaleSnapshot sale) {
        if (sale.title() != null && !sale.title().isBlank()) {
            return sale.title();
        }
        return Stream.of(sale.brand(), sale.model(), sale.modelYear() == null ? null : String.valueOf(sale.modelYear()))
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" "));
    }

    /** Per-call caches so a page reads each listing and notary once. */
    private static final class Lookups {
        private final Map<UUID, String> titles = new HashMap<>();
        private final Map<UUID, TransferNotaryResponse> notaries = new HashMap<>();
    }
}
