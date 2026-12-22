package ai.motoria.notary.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.port.AppointmentPort;
import ai.motoria.common.port.AppointmentSnapshot;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.dto.CreateTransferRequest;
import ai.motoria.notary.event.NotaryEventProducer;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.TransferRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Request of a transfer by a party (add-citas-y-compraventa, design D7 to D9): it needs a completed visit and a listing
 * that includes the transfer, copies who pays from the listing and records the consent only with the current text; a
 * new text puts every consent out of force until the party consents again.
 */
class TransferServiceTest {

    private static final String CONSENT_VERSION = "2026-12";
    private static final String NEW_CONSENT_VERSION = "2027-03";

    private final TransferRequestRepository transferRepository = mock(TransferRequestRepository.class);
    private final AppointmentPort appointmentPort = mock(AppointmentPort.class);
    private final ListingSalePort listingSalePort = mock(ListingSalePort.class);
    private final TransferViews views = mock(TransferViews.class);
    private final NotaryEventProducer events = mock(NotaryEventProducer.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final UUID buyerId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();
    private final UUID listingId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final UUID appointmentId = UUID.randomUUID();
    private TransferService service;
    private NotarySettings settings;

    @BeforeEach
    void setUp() {
        settings = new NotarySettings();
        settings.country = "CR";
        settings.transferConsentVersion = CONSENT_VERSION;
        settings.zone = "America/Costa_Rica";

        service = new TransferService();
        service.transferRepository = transferRepository;
        service.appointmentPort = appointmentPort;
        service.listingSalePort = listingSalePort;
        service.views = views;
        service.events = events;
        service.settings = settings;
        service.currentUser = currentUser;
        service.caseFees = mock(CaseFeesService.class);

        when(currentUser.id()).thenReturn(buyerId);
    }

    @Test
    void theTransferShouldCopyWhoPaysFromTheListing() {
        when(appointmentPort.findAppointment(appointmentId)).thenReturn(Optional.of(appointment("COMPLETED")));
        when(listingSalePort.findSale(listingId)).thenReturn(Optional.of(sale(true, TransferCostPayer.BUYER)));

        service.request(new CreateTransferRequest(appointmentId, true, CONSENT_VERSION));

        ArgumentCaptor<TransferRequest> captor = ArgumentCaptor.forClass(TransferRequest.class);
        verify(transferRepository).persistAndFlush(captor.capture());
        TransferRequest transfer = captor.getValue();
        assertEquals(TransferCostPayer.BUYER, transfer.getCostPayer());
        assertEquals(TransferParty.BUYER, transfer.getRequestedByParty());
        assertEquals(sellerId, transfer.getSellerId());
        assertTrue(transfer.hasConsent(TransferParty.BUYER, CONSENT_VERSION));
        assertEquals(CONSENT_VERSION, transfer.getBuyerConsentVersion());
        assertFalse(transfer.hasConsent(TransferParty.SELLER, CONSENT_VERSION));
        verify(events).transferRequested(transfer);
    }

    @Test
    void theConsentShouldBeOptionalWhenRequesting() {
        when(appointmentPort.findAppointment(appointmentId)).thenReturn(Optional.of(appointment("COMPLETED")));
        when(listingSalePort.findSale(listingId)).thenReturn(Optional.of(sale(true, TransferCostPayer.SELLER)));

        service.request(new CreateTransferRequest(appointmentId, null, null));

        ArgumentCaptor<TransferRequest> captor = ArgumentCaptor.forClass(TransferRequest.class);
        verify(transferRepository).persistAndFlush(captor.capture());
        assertFalse(captor.getValue().hasConsent(TransferParty.BUYER, CONSENT_VERSION));
    }

    @Test
    void aVisitNotCompletedShouldNotAllowTheTransfer() {
        when(appointmentPort.findAppointment(appointmentId)).thenReturn(Optional.of(appointment("CONFIRMED")));

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.request(new CreateTransferRequest(appointmentId, false, null)));

        assertEquals(TransferErrorCodes.TRANSFER_APPOINTMENT_REQUIRED, error.getCode());
        verify(transferRepository, never()).persistAndFlush(any());
    }

    @Test
    void someoneOutsideTheVisitShouldNotAskForTheTransfer() {
        when(currentUser.id()).thenReturn(UUID.randomUUID());
        when(appointmentPort.findAppointment(appointmentId)).thenReturn(Optional.of(appointment("COMPLETED")));

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.request(new CreateTransferRequest(appointmentId, false, null)));

        assertEquals(TransferErrorCodes.TRANSFER_APPOINTMENT_REQUIRED, error.getCode());
    }

    @Test
    void aListingWithoutTheTransferShouldAnswerNotOffered() {
        when(appointmentPort.findAppointment(appointmentId)).thenReturn(Optional.of(appointment("COMPLETED")));
        when(listingSalePort.findSale(listingId)).thenReturn(Optional.of(sale(false, null)));

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.request(new CreateTransferRequest(appointmentId, false, null)));

        assertEquals(TransferErrorCodes.TRANSFER_NOT_OFFERED, error.getCode());
    }

    @Test
    void aSecondOpenTransferForTheListingShouldBeRejected() {
        when(appointmentPort.findAppointment(appointmentId)).thenReturn(Optional.of(appointment("COMPLETED")));
        when(listingSalePort.findSale(listingId)).thenReturn(Optional.of(sale(true, TransferCostPayer.SPLIT)));
        when(transferRepository.listingHasOpen(listingId)).thenReturn(true);

        InvalidStateException error = assertThrows(InvalidStateException.class,
                () -> service.request(new CreateTransferRequest(appointmentId, false, null)));

        assertEquals(TransferErrorCodes.TRANSFER_ALREADY_REQUESTED, error.getCode());
    }

    @Test
    void aConsentGivenOnAnOldTextShouldBeRejected() {
        when(appointmentPort.findAppointment(appointmentId)).thenReturn(Optional.of(appointment("COMPLETED")));
        when(listingSalePort.findSale(listingId)).thenReturn(Optional.of(sale(true, TransferCostPayer.SPLIT)));

        InvalidRequestException error = assertThrows(InvalidRequestException.class,
                () -> service.request(new CreateTransferRequest(appointmentId, true, "2025-01")));

        assertEquals(TransferErrorCodes.TRANSFER_CONSENT_VERSION_OUTDATED, error.getCode());
        verify(transferRepository, never()).persistAndFlush(any());
    }

    @Test
    void theSellerShouldConsentAndRevokeSeparately() {
        TransferRequest transfer = TransferRequest.request(new TransferRequest.Sale("CR", listingId, vehicleId,
                        appointmentId, sellerId, buyerId, TransferCostPayer.SPLIT, null, null),
                TransferParty.BUYER, buyerId.toString(), Instant.now());
        when(currentUser.id()).thenReturn(sellerId);
        when(transferRepository.findByIdOptional(transfer.getId())).thenReturn(Optional.of(transfer));

        service.consent(transfer.getId(), true, CONSENT_VERSION);
        assertTrue(transfer.hasConsent(TransferParty.SELLER, CONSENT_VERSION));
        assertFalse(transfer.hasConsent(TransferParty.BUYER, CONSENT_VERSION));

        service.consent(transfer.getId(), false, null);
        assertFalse(transfer.hasConsent(TransferParty.SELLER, CONSENT_VERSION));
    }

    @Test
    void aNewConsentTextShouldRequireConsentingAgain() {
        TransferRequest transfer = TransferRequest.request(new TransferRequest.Sale("CR", listingId, vehicleId,
                        appointmentId, sellerId, buyerId, TransferCostPayer.SPLIT, null, null),
                TransferParty.BUYER, buyerId.toString(), Instant.now());
        when(transferRepository.findByIdOptional(transfer.getId())).thenReturn(Optional.of(transfer));
        service.consent(transfer.getId(), true, CONSENT_VERSION);

        settings.transferConsentVersion = NEW_CONSENT_VERSION;

        assertFalse(transfer.hasConsent(TransferParty.BUYER, settings.transferConsentVersion()),
                "the consent given on the old text is no longer in force");
        InvalidRequestException outdated = assertThrows(InvalidRequestException.class,
                () -> service.consent(transfer.getId(), true, CONSENT_VERSION));
        assertEquals(TransferErrorCodes.TRANSFER_CONSENT_VERSION_OUTDATED, outdated.getCode());

        service.consent(transfer.getId(), true, NEW_CONSENT_VERSION);
        assertTrue(transfer.hasConsent(TransferParty.BUYER, settings.transferConsentVersion()));
        assertEquals(NEW_CONSENT_VERSION, transfer.getBuyerConsentVersion());
    }

    private AppointmentSnapshot appointment(String status) {
        return new AppointmentSnapshot(appointmentId, listingId, vehicleId, sellerId, buyerId, status, Instant.now());
    }

    private ListingSaleSnapshot sale(boolean includes, TransferCostPayer payer) {
        return new ListingSaleSnapshot(listingId, sellerId, vehicleId, "CR", ListingStatus.PUBLISHED, "Toyota Corolla",
                "Toyota", "Corolla", 2020, new BigDecimal("12500000.00"), "CRC", includes, payer);
    }
}
