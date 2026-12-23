package ai.motoria.notary.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.AppointmentPort;
import ai.motoria.common.port.AppointmentSnapshot;
import ai.motoria.common.port.ListingContactGates;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.dto.CreateTransferRequest;
import ai.motoria.notary.dto.TransferResponse;
import ai.motoria.notary.event.NotaryEventProducer;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.TransferRequestRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * «Mis traspasos»: the buyer or the seller of a completed visit asks for the transfer by an allied notary, gives or
 * revokes the consent to share their data with the notary and may cancel before the signature
 * (add-citas-y-compraventa, design D7, D8 and D9).
 */
@ApplicationScoped
public class TransferService {

    @Inject
    TransferRequestRepository transferRepository;

    @Inject
    AppointmentPort appointmentPort;

    @Inject
    ListingSalePort listingSalePort;

    @Inject
    TransferViews views;

    @Inject
    NotaryEventProducer events;

    @Inject
    NotarySettings settings;

    @Inject
    CurrentUser currentUser;

    @Inject
    CaseFeesService caseFees;

    @Inject
    CaseParties caseParties;

    /** add-gama-alta-coleccion: «Solo compradores verificados». */
    @Inject
    ListingContactGates contactGates;

    /**
     * Rules:
     * <ul>
     *     <li>the appointment must be COMPLETED and the user one of its parties (TRANSFER_APPOINTMENT_REQUIRED);</li>
     *     <li>the listing must include the transfer with the allied notary (TRANSFER_NOT_OFFERED);</li>
     *     <li>only one transfer not cancelled per listing (TRANSFER_ALREADY_REQUESTED);</li>
     *     <li>who pays is copied from the listing, never from the request.</li>
     * </ul>
     */
    @Audited
    @Transactional
    public TransferResponse request(CreateTransferRequest request) {
        UUID userId = currentUser.id();
        Instant now = Instant.now();
        AppointmentSnapshot appointment = appointmentPort.findAppointment(request.appointmentId())
                .filter(found -> found.involves(userId))
                .filter(AppointmentSnapshot::isCompleted)
                .orElseThrow(() -> new BusinessRuleException(TransferErrorCodes.TRANSFER_APPOINTMENT_REQUIRED,
                        "The transfer needs a completed visit of the requester"));
        ListingSaleSnapshot sale = listingSalePort.findSale(appointment.listingId())
                .filter(ListingSaleSnapshot::includesNotarialTransfer)
                .filter(found -> found.transferCostPayer() != null)
                .orElseThrow(() -> new BusinessRuleException(TransferErrorCodes.TRANSFER_NOT_OFFERED,
                        "The listing does not include the transfer with an allied notary"));
        if (transferRepository.listingHasOpen(sale.listingId())) {
            throw alreadyRequested();
        }
        TransferParty party = userId.equals(appointment.buyerId()) ? TransferParty.BUYER : TransferParty.SELLER;
        if (contactGates != null) {
            // «Solo compradores verificados»: the buyer of the transfer must be verified, whoever asks for it.
            contactGates.requireBuyerAllowed(sale.listingId(), appointment.buyerId());
        }
        TransferRequest transfer = TransferRequest.request(new TransferRequest.Sale(
                        sale.countryCode(), sale.listingId(), appointment.vehicleId(), appointment.appointmentId(),
                        appointment.sellerId(), appointment.buyerId(), sale.transferCostPayer(), sale.price(),
                        sale.currency()),
                party, userId.toString(), now);
        transfer.numberCase(transferRepository.nextCaseNumber(settings.today().getYear()));
        if (Boolean.TRUE.equals(request.shareContactWithNotary())) {
            transfer.grantConsent(party, currentConsentVersion(request.consentVersion()), now);
        }
        try {
            transferRepository.persistAndFlush(transfer);
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw alreadyRequested();
            }
            throw exception;
        }
        events.transferRequested(transfer);
        return views.forParty(transfer, userId);
    }

    @Transactional
    public PageResponse<TransferResponse> mine(int page, int size) {
        UUID userId = currentUser.id();
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        PanacheQuery<TransferRequest> query = transferRepository.pageByParty(userId, safePage, safeSize);
        return new PageResponse<>(views.forParty(query.list(), userId), safePage, safeSize, query.count());
    }

    @Transactional
    public TransferResponse get(UUID transferId) {
        UUID userId = currentUser.id();
        return views.forParty(findForParty(transferId, userId), userId);
    }

    /** Separate and express: granting needs the version of the text shown; revoking keeps the record. */
    @Audited
    @Transactional
    public TransferResponse consent(UUID transferId, boolean granted, String version) {
        UUID userId = currentUser.id();
        TransferRequest transfer = findForParty(transferId, userId);
        TransferParty party = transfer.partyOf(userId);
        Instant now = Instant.now();
        if (granted) {
            transfer.grantConsent(party, currentConsentVersion(version), now);
        } else {
            transfer.revokeConsent(party, now);
        }
        return views.forParty(transfer, userId);
    }

    @Audited
    @Transactional
    public TransferResponse cancel(UUID transferId, String reason) {
        UUID userId = currentUser.id();
        TransferRequest transfer = findForParty(transferId, userId);
        transferRepository.lockForUpdate(transfer);
        transfer.cancel(reason, false, userId.toString(), Instant.now());
        caseFees.refundOnCancel(transfer, userId.toString(), transfer.partyOf(userId).name());
        if (transfer.isExternal()) {
            caseParties.forgetUnlinked(transfer);
        }
        return views.forParty(transfer, userId);
    }

    /** Someone who is not a party gets the same 404 as a missing transfer. */
    TransferRequest findForParty(UUID transferId, UUID userId) {
        return transferRepository.findByIdOptional(transferId)
                .filter(transfer -> transfer.partyOf(userId) != null)
                .orElseThrow(() -> new NotFoundException(TransferErrorCodes.TRANSFER_NOT_FOUND, "Transfer not found"));
    }

    public String consentVersion() {
        return settings.transferConsentVersion();
    }

    /** The consent is valid only for the text currently shown (Ley 8968: informed consent). */
    String currentConsentVersion(String version) {
        String current = settings.transferConsentVersion();
        if (version == null || !version.equals(current)) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_CONSENT_VERSION_OUTDATED,
                    "The consent text changed; read it again");
        }
        return current;
    }

    private static InvalidStateException alreadyRequested() {
        return new InvalidStateException(TransferErrorCodes.TRANSFER_ALREADY_REQUESTED,
                "There is already a transfer for this listing");
    }
}
