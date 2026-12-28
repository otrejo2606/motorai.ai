package ai.motoria.notary.service;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.dto.AssignableNotaryResponse;
import ai.motoria.notary.event.NotaryEventProducer;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import ai.motoria.notary.repository.TransferRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Assignment of the notary in the backoffice (add-citas-y-compraventa, design D7): only notaries with habilitation and
 * policy in force ({@link NotaryApplication#isAssignable}) and never a party of the sale.
 */
class TransferBackofficeServiceTest {

    private final TransferRequestRepository transferRepository = mock(TransferRequestRepository.class);
    private final NotaryApplicationRepository applicationRepository = mock(NotaryApplicationRepository.class);
    private final NotaryEventProducer events = mock(NotaryEventProducer.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final UUID buyerId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();
    private TransferBackofficeService service;
    private TransferRequest transfer;

    @BeforeEach
    void setUp() {
        NotarySettings settings = new NotarySettings();
        settings.country = "CR";
        settings.transferConsentVersion = "2026-12";
        settings.zone = "America/Costa_Rica";

        service = new TransferBackofficeService();
        service.transferRepository = transferRepository;
        service.applicationRepository = applicationRepository;
        service.views = mock(TransferViews.class);
        service.events = events;
        service.settings = settings;
        service.currentUser = currentUser;
        service.draftService = mock(DraftService.class);
        service.eventLog = mock(CaseEventLog.class);
        service.caseFees = mock(CaseFeesService.class);

        when(currentUser.id()).thenReturn(UUID.randomUUID());
        transfer = TransferRequest.request(new TransferRequest.Sale("CR", UUID.randomUUID(), UUID.randomUUID(),
                        UUID.randomUUID(), sellerId, buyerId, TransferCostPayer.SELLER, null, null),
                TransferParty.SELLER, sellerId.toString(), Instant.now());
        when(transferRepository.findByIdOptional(transfer.getId())).thenReturn(Optional.of(transfer));
    }

    @Test
    void anAssignableNotaryShouldBeAssignedAndTheEventPublished() {
        NotaryApplication notary = notary(true, UUID.randomUUID());
        when(applicationRepository.findByIdOptional(notary.getId())).thenReturn(Optional.of(notary));

        service.assign(transfer.getId(), notary.getId());

        assertEquals(TransferStatus.NOTARY_ASSIGNED, transfer.getStatus());
        assertTrue(transfer.isAssignedTo(notary.getUserId()));
        verify(events).transferAssigned(transfer);
    }

    @Test
    void aNotaryWithoutHabilitationOrPolicyInForceShouldBeRejected() {
        NotaryApplication notary = notary(false, UUID.randomUUID());
        when(applicationRepository.findByIdOptional(notary.getId())).thenReturn(Optional.of(notary));

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.assign(transfer.getId(), notary.getId()));

        assertEquals(TransferErrorCodes.TRANSFER_NOTARY_NOT_ASSIGNABLE, error.getCode());
        assertEquals(TransferStatus.REQUESTED, transfer.getStatus());
        verify(events, never()).transferAssigned(any());
    }

    @Test
    void aNotaryWhoIsAPartyOfTheSaleShouldNotBeAssigned() {
        NotaryApplication notary = notary(true, sellerId);
        when(applicationRepository.findByIdOptional(notary.getId())).thenReturn(Optional.of(notary));

        assertThrows(BusinessRuleException.class, () -> service.assign(transfer.getId(), notary.getId()));
    }

    @Test
    void theListShouldOnlyOfferAssignableNotaries() {
        NotaryApplication inForce = notary(true, UUID.randomUUID());
        NotaryApplication lapsed = notary(false, UUID.randomUUID());
        when(transferRepository.listActiveNotaries("CR")).thenReturn(List.of(inForce, lapsed));

        List<AssignableNotaryResponse> options = service.assignableNotaries(transfer.getId());

        assertEquals(List.of(inForce.getId()), options.stream().map(AssignableNotaryResponse::applicationId).toList());
    }

    private static NotaryApplication notary(boolean assignable, UUID userId) {
        NotaryApplication application = mock(NotaryApplication.class);
        when(application.getId()).thenReturn(UUID.randomUUID());
        when(application.getUserId()).thenReturn(userId);
        when(application.getCountryCode()).thenReturn("CR");
        when(application.getFullName()).thenReturn("Notaria de Prueba");
        when(application.isAssignable(any())).thenReturn(assignable);
        return application;
    }
}
