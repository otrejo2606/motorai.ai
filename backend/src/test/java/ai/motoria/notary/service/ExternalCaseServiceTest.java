package ai.motoria.notary.service;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.exception.QuotaExceededException;
import ai.motoria.common.port.ExternalInvitationPort;
import ai.motoria.common.port.NotarialIdentityPort;
import ai.motoria.common.port.NotarialIdentityPort.NotarialIdentity;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.IdNumberHasher;
import ai.motoria.common.security.PersonalDataCipher;
import ai.motoria.notary.domain.CaseAction;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.TransferOrigin;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferPartyInvite;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.dto.NotaryCaseDtos.AcceptInviteRequest;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * «Traspaso de un vehículo fuera de Motoria» (add-tramite-notarial-externo): opening the file, the invitations (hashed
 * token, expiry, one use), linking an account with its consent, and who may do each thing.
 */
class ExternalCaseServiceTest {

    private static final String CONSENT = "2026-12";
    private static final String KEY = java.util.Base64.getEncoder().encodeToString(new byte[32]);
    private static final String SELLER_NUMBER = "102340567";
    private static final String BUYER_NUMBER = "203450678";

    private final UUID notaryId = UUID.randomUUID();
    private final UUID otherNotaryId = UUID.randomUUID();
    private final UUID sellerUser = UUID.randomUUID();
    private final UUID buyerUser = UUID.randomUUID();

    private final TransferRequestRepository transferRepository = mock(TransferRequestRepository.class);
    private final TransferPartyInviteRepository inviteRepository = mock(TransferPartyInviteRepository.class);
    private final NotaryApplicationRepository applications = mock(NotaryApplicationRepository.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final NotarialIdentityPort identityPort = mock(NotarialIdentityPort.class);
    private final ExternalInvitationPort invitationPort = mock(ExternalInvitationPort.class);
    private final CaseEventLog eventLog = mock(CaseEventLog.class);
    private final CaseNotifier notifier = mock(CaseNotifier.class);
    private final CaseFeesService feesService = mock(CaseFeesService.class);
    private final NotaryApplication notary = notary(notaryId, true);
    private final NotaryApplication otherNotary = notary(otherNotaryId, true);
    private final List<TransferRequest> transfers = new ArrayList<>();
    private final List<TransferPartyInvite> invites = new ArrayList<>();
    private final IdNumberHasher hasher = new IdNumberHasher(Optional.of(KEY));
    private final PersonalDataCipher cipher = new PersonalDataCipher(Optional.of(KEY));
    private ExternalCaseService service;

    @BeforeEach
    void setUp() {
        NotarySettings settings = mock(NotarySettings.class);
        when(settings.today()).thenReturn(LocalDate.of(2026, 12, 1));
        when(settings.transferConsentVersion()).thenReturn(CONSENT);

        CaseAccess access = new CaseAccess();
        access.transferRepository = transferRepository;
        access.currentUser = currentUser;
        access.applications = applications;
        access.settings = settings;

        CaseParties parties = new CaseParties();
        parties.inviteRepository = inviteRepository;
        parties.cipher = cipher;

        service = new ExternalCaseService();
        service.access = access;
        service.views = mock(CaseViews.class);
        service.parties = parties;
        service.eventLog = eventLog;
        service.notifier = notifier;
        service.feesService = feesService;
        service.transferRepository = transferRepository;
        service.inviteRepository = inviteRepository;
        service.applications = applications;
        service.identityPort = identityPort;
        service.invitationPort = invitationPort;
        service.cipher = cipher;
        service.hasher = hasher;
        service.settings = settings;
        service.caseSettings = NotaryCaseSettings.defaults();

        when(applications.findByUser(notaryId)).thenReturn(Optional.of(notary));
        when(applications.findByUser(otherNotaryId)).thenReturn(Optional.of(otherNotary));
        when(applications.findByIdOptional(notary.getId())).thenReturn(Optional.of(notary));
        when(transferRepository.nextCaseNumber(2026)).thenReturn("TR-2026-0200");
        doAnswer(invocation -> transfers.add(invocation.getArgument(0))).when(transferRepository)
                .persistAndFlush(any(TransferRequest.class));
        when(transferRepository.findByIdOptional(any(UUID.class))).thenAnswer(invocation -> transfers.stream()
                .filter(transfer -> transfer.getId().equals(invocation.getArgument(0))).findFirst());
        doAnswer(invocation -> invites.add(invocation.getArgument(0))).when(inviteRepository)
                .persist(any(TransferPartyInvite.class));
        doAnswer(invocation -> invites.remove(invocation.<TransferPartyInvite>getArgument(0))).when(inviteRepository)
                .delete(any(TransferPartyInvite.class));
        when(inviteRepository.findByTokenHash(anyString())).thenAnswer(invocation -> byHash(invocation.getArgument(0)));
        when(inviteRepository.findByTokenHashForUpdate(anyString()))
                .thenAnswer(invocation -> byHash(invocation.getArgument(0)));
        when(inviteRepository.findByParty(any(UUID.class), any(TransferParty.class))).thenAnswer(invocation ->
                invites.stream().filter(invite -> invite.getTransferId().equals(invocation.getArgument(0))
                        && invite.getParty() == invocation.getArgument(1)).findFirst());
        when(inviteRepository.listByTransfer(any(UUID.class))).thenAnswer(invocation -> invites.stream()
                .filter(invite -> invite.getTransferId().equals(invocation.getArgument(0))).toList());
        when(invitationPort.sendEmail(anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(true);
        when(identityPort.findForDeed(any())).thenReturn(Optional.empty());
        callerIs(notaryId);
    }

    private Optional<TransferPartyInvite> byHash(String hash) {
        return invites.stream().filter(invite -> invite.getTokenHash().equals(hash)).findFirst();
    }

    private void callerIs(UUID userId) {
        when(currentUser.id()).thenReturn(userId);
    }

    private static NotaryApplication notary(UUID userId, boolean assignable) {
        NotaryApplication application = mock(NotaryApplication.class);
        when(application.getId()).thenReturn(UUID.randomUUID());
        when(application.getUserId()).thenReturn(userId);
        when(application.getCountryCode()).thenReturn("CR");
        when(application.getFullName()).thenReturn("Lic. Notaria de ejemplo");
        when(application.getOfficeName()).thenReturn("Notaría de ejemplo");
        when(application.isAssignable(any())).thenReturn(assignable);
        when(application.inGoodStanding(any())).thenReturn(assignable);
        return application;
    }

    private static ExternalPartyRequest person(String name, String number, String email) {
        return new ExternalPartyRequest(name, "NATIONAL_ID", number, email, "+50688881111");
    }

    private static ExternalCaseRequest request(String plate, ExternalPartyRequest seller, ExternalPartyRequest buyer,
                                               Boolean authorized) {
        return new ExternalCaseRequest(plate, "Toyota", " Corolla  XEi ", 2018, new BigDecimal("9800000"), "CRC",
                null, seller, buyer, authorized);
    }

    private static ExternalCaseRequest request() {
        return request("dem-471", person("Persona Vendedora", "1-0234-0567", "Vende@Ejemplo.test"),
                person("Persona Compradora", BUYER_NUMBER, "compra@ejemplo.test"), true);
    }

    private static String tokenOf(InviteLink link) {
        return link.url().substring(link.url().indexOf('#') + 1);
    }

    private static InviteLink linkOf(ExternalCaseCreated created, TransferParty party) {
        return created.invites().stream().filter(link -> link.party().equals(party.name())).findFirst().orElseThrow();
    }

    private static AcceptInviteRequest accept(String token) {
        return new AcceptInviteRequest(token, true, CONSENT);
    }

    // Opening ---------------------------------------------------------------------------------------------------------

    @Test
    void anAlliedNotaryOpensTheFileOfAVehicleWithoutAListing() {
        ExternalCaseCreated created = service.open(request());

        TransferRequest transfer = transfers.get(0);
        assertEquals(transfer.getId(), created.id());
        assertEquals("TR-2026-0200", created.caseNumber());
        assertEquals(TransferOrigin.EXTERNAL, transfer.getOrigin());
        assertEquals(TransferStatus.NOTARY_ASSIGNED, transfer.getStatus());
        assertTrue(transfer.isAssignedTo(notaryId));
        assertEquals(notary.getId(), transfer.getNotaryApplicationId());
        assertNull(transfer.getListingId());
        assertNull(transfer.getVehicleId());
        assertNull(transfer.getAppointmentId());
        assertNull(transfer.getSellerId());
        assertNull(transfer.getBuyerId());
        assertEquals("DEM471", transfer.getExternalPlate());
        assertEquals("Corolla XEi", transfer.getExternalModel());
        assertEquals(TransferCostPayer.BUYER, transfer.getCostPayer());
        assertEquals(0, new BigDecimal("9800000").compareTo(transfer.priceForDeed()));
        assertFalse(transfer.partiesLinked());
        verify(eventLog).record(eq(transfer), eq(notaryId.toString()), eq(CaseAccess.NOTARY),
                eq(CaseAction.EXTERNAL_CASE_OPENED), anyString());
    }

    @Test
    void eachPartyIsInvitedWithAOneTimeLinkOfWhichOnlyTheHashIsKept() {
        ExternalCaseCreated created = service.open(request());

        assertEquals(2, invites.size());
        assertEquals(2, created.invites().size());
        TransferPartyInvite seller = invites.stream().filter(invite -> invite.getParty() == TransferParty.SELLER)
                .findFirst().orElseThrow();
        String token = tokenOf(linkOf(created, TransferParty.SELLER));
        assertTrue(linkOf(created, TransferParty.SELLER).url().startsWith("http://localhost:5173/transfers/invite#"));
        assertTrue(token.length() >= 40, "256 random bits");
        assertNotEquals(token, seller.getTokenHash());
        assertEquals(ExternalCaseService.sha256(token), seller.getTokenHash());
        assertNotEquals(tokenOf(linkOf(created, TransferParty.BUYER)), token);
        assertTrue(linkOf(created, TransferParty.SELLER).emailed());
        assertEquals("vende@ejemplo.test", seller.getEmail());
        assertTrue(seller.getExpiresAt().isAfter(Instant.now().plus(Duration.ofDays(13))));
        verify(invitationPort).sendEmail(eq("vende@ejemplo.test"), anyString(), anyString(), anyString(),
                eq("/transfers/invite#" + token));
        verify(invitationPort, times(2)).sendEmail(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void theIdentityNumberIsStoredProtectedNeverInClear() {
        service.open(request());

        TransferPartyInvite seller = invites.get(0);
        assertEquals("0567", seller.getIdNumberLast4());
        assertTrue(seller.getIdNumberEncrypted().startsWith("v1:"));
        assertFalse(seller.getIdNumberEncrypted().contains(SELLER_NUMBER));
        assertEquals(hasher.hash(SELLER_NUMBER), seller.getIdNumberHash());
        assertEquals(SELLER_NUMBER, cipher.decrypt(seller.getIdNumberEncrypted()));
    }

    @Test
    void theLogOfTheFileNeverCarriesTheAddressNorTheLink() {
        ExternalCaseCreated created = service.open(request());
        String token = tokenOf(created.invites().get(0));
        org.mockito.ArgumentCaptor<String> details = org.mockito.ArgumentCaptor.forClass(String.class);

        verify(eventLog, times(3)).record(any(TransferRequest.class), anyString(), anyString(), any(), details.capture());

        for (String detail : details.getAllValues()) {
            assertFalse(detail.contains("ejemplo.test"), detail);
            assertFalse(detail.contains(token), detail);
            assertFalse(detail.contains(SELLER_NUMBER), detail);
        }
    }

    @Test
    void aNotaryWhoIsNotApprovedAndInForceCannotOpenAFile() {
        NotaryApplication suspended = notary(notaryId, false);
        when(applications.findByUser(notaryId)).thenReturn(Optional.of(suspended));

        ForbiddenOperationException error = assertThrows(ForbiddenOperationException.class,
                () -> service.open(request()));

        assertEquals(TransferErrorCodes.TRANSFER_EXTERNAL_NOT_ALLOWED, error.getCode());
        assertTrue(transfers.isEmpty());

        callerIs(UUID.randomUUID());
        assertThrows(ForbiddenOperationException.class, () -> service.open(request()));
    }

    @Test
    void theNotaryMustDeclareThatThePartiesAuthorisedSharingTheirData() {
        ExternalCaseRequest request = request("DEM471", person("A B", SELLER_NUMBER, "a@ejemplo.test"),
                person("C D", BUYER_NUMBER, "c@ejemplo.test"), false);

        InvalidRequestException error = assertThrows(InvalidRequestException.class, () -> service.open(request));

        assertEquals(TransferErrorCodes.TRANSFER_EXTERNAL_INVALID, error.getCode());
        assertTrue(invites.isEmpty());
    }

    @Test
    void theSellerAndTheBuyerMustBeTwoPeopleWithValidNumbers() {
        ExternalCaseRequest same = request("DEM471", person("A B", SELLER_NUMBER, "a@ejemplo.test"),
                person("A B", "1-0234-0567", "otra@ejemplo.test"), true);
        assertThrows(InvalidRequestException.class, () -> service.open(same));

        ExternalCaseRequest badNumber = request("DEM471", person("A B", "12", "a@ejemplo.test"),
                person("C D", BUYER_NUMBER, "c@ejemplo.test"), true);
        assertThrows(InvalidRequestException.class, () -> service.open(badNumber));

        ExternalCaseRequest badPlate = request("??", person("A B", SELLER_NUMBER, "a@ejemplo.test"),
                person("C D", BUYER_NUMBER, "c@ejemplo.test"), true);
        assertThrows(InvalidRequestException.class, () -> service.open(badPlate));
        assertTrue(transfers.isEmpty());
    }

    @Test
    void theNotaryCannotBeAPartyOfTheirOwnFile() {
        when(notary.getIdNumberHash()).thenReturn(hasher.hash(BUYER_NUMBER));

        assertThrows(InvalidRequestException.class, () -> service.open(request()));
    }

    @Test
    void oneOpenFilePerNotaryAndPlate() {
        when(transferRepository.countOpenExternal(notaryId, "DEM471")).thenReturn(1L);

        InvalidStateException error = assertThrows(InvalidStateException.class, () -> service.open(request()));

        assertEquals(TransferErrorCodes.TRANSFER_EXTERNAL_DUPLICATE, error.getCode());
    }

    @Test
    void theFeatureCanBeTurnedOff() {
        service.caseSettings.externalEnabled = false;

        assertEquals(TransferErrorCodes.TRANSFER_EXTERNAL_DISABLED, assertThrows(
                ai.motoria.common.exception.BusinessRuleException.class, () -> service.open(request())).getCode());
    }

    // Invitation ------------------------------------------------------------------------------------------------------

    @Test
    void theInvitedPersonSeesWhatTheInvitationIsForWithoutPersonalDataInClear() {
        ExternalCaseCreated created = service.open(request());
        callerIs(sellerUser);

        InvitePreview preview = service.preview(tokenOf(linkOf(created, TransferParty.SELLER)));

        assertEquals("OPEN", preview.state());
        assertNull(preview.transferId());
        assertEquals("SELLER", preview.party());
        assertEquals("TR-2026-0200", preview.caseNumber());
        assertEquals("DEM471", preview.plate());
        assertEquals("Notaría de ejemplo", preview.officeName());
        assertEquals("•••••0567", preview.maskedIdNumber());
        assertEquals(CONSENT, preview.consentVersion());
    }

    @Test
    void acceptingLinksTheAccountAndRecordsTheConsent() {
        ExternalCaseCreated created = service.open(request());
        TransferRequest transfer = transfers.get(0);
        callerIs(sellerUser);

        InviteAccepted accepted = service.accept(accept(tokenOf(linkOf(created, TransferParty.SELLER))));

        assertEquals(transfer.getId(), accepted.transferId());
        assertEquals("SELLER", accepted.party());
        assertEquals(sellerUser, transfer.getSellerId());
        assertEquals(TransferParty.SELLER, transfer.partyOf(sellerUser));
        assertTrue(transfer.hasConsent(TransferParty.SELLER, CONSENT));
        assertFalse(transfer.hasConsent(TransferParty.BUYER, CONSENT));
        assertFalse(transfer.partiesLinked());
        TransferPartyInvite invite = invites.get(0);
        assertEquals(sellerUser, invite.getLinkedUserId());
        assertEquals(CONSENT, invite.getConsentVersion());
        verify(eventLog).record(eq(transfer), eq(sellerUser.toString()), eq("SELLER"), eq(CaseAction.PARTY_LINKED),
                anyString());
        verify(notifier).notary(eq(transfer), anyString(), anyString());

        callerIs(buyerUser);
        service.accept(accept(tokenOf(linkOf(created, TransferParty.BUYER))));
        assertTrue(transfer.partiesLinked());
    }

    @Test
    void withoutTheConsentOrWithAnOutdatedTextNobodyEnters() {
        ExternalCaseCreated created = service.open(request());
        String token = tokenOf(linkOf(created, TransferParty.SELLER));
        callerIs(sellerUser);

        assertEquals(TransferErrorCodes.TRANSFER_CONSENT_PENDING, assertThrows(InvalidRequestException.class,
                () -> service.accept(new AcceptInviteRequest(token, false, CONSENT))).getCode());
        assertEquals(TransferErrorCodes.TRANSFER_CONSENT_VERSION_OUTDATED, assertThrows(
                InvalidRequestException.class,
                () -> service.accept(new AcceptInviteRequest(token, true, "2025-01"))).getCode());
        assertNull(transfers.get(0).getSellerId());
        assertFalse(invites.get(0).isLinked());
    }

    @Test
    void anUnknownTokenAnswersNotFound() {
        service.open(request());
        callerIs(sellerUser);

        assertEquals(TransferErrorCodes.TRANSFER_INVITE_NOT_FOUND, assertThrows(NotFoundException.class,
                () -> service.preview("un-token-que-no-existe-0123456789")).getCode());
        assertThrows(NotFoundException.class, () -> service.accept(accept("un-token-que-no-existe-0123456789")));
    }

    @Test
    void anExpiredInvitationIsRefused() {
        ExternalCaseCreated created = service.open(request());
        String token = tokenOf(linkOf(created, TransferParty.SELLER));
        TransferPartyInvite expired = TransferPartyInvite.invite(transfers.get(0).getId(), TransferParty.SELLER,
                new TransferPartyInvite.Person("Persona Vendedora", "NATIONAL_ID", ai.motoria.notary.NotaryFixtures
                        .protectedId(), "vende@ejemplo.test", null),
                ExternalCaseService.sha256(token), Instant.now().minus(Duration.ofDays(15)), Duration.ofDays(14));
        invites.set(0, expired);
        callerIs(sellerUser);

        assertEquals(TransferErrorCodes.TRANSFER_INVITE_EXPIRED, assertThrows(InvalidStateException.class,
                () -> service.preview(token)).getCode());
        assertEquals(TransferErrorCodes.TRANSFER_INVITE_EXPIRED, assertThrows(InvalidStateException.class,
                () -> service.accept(accept(token))).getCode());
        assertNull(transfers.get(0).getSellerId());
    }

    @Test
    void aUsedInvitationCannotLinkAnotherAccount() {
        ExternalCaseCreated created = service.open(request());
        String token = tokenOf(linkOf(created, TransferParty.SELLER));
        callerIs(sellerUser);
        service.accept(accept(token));

        UUID intruder = UUID.randomUUID();
        callerIs(intruder);
        assertEquals(TransferErrorCodes.TRANSFER_INVITE_NOT_FOUND, assertThrows(NotFoundException.class,
                () -> service.accept(accept(token))).getCode());
        assertThrows(NotFoundException.class, () -> service.preview(token));
        assertEquals(sellerUser, transfers.get(0).getSellerId());
        assertNull(transfers.get(0).partyOf(intruder));
    }

    @Test
    void theSameAccountOpeningItsUsedLinkGoesToItsFile() {
        ExternalCaseCreated created = service.open(request());
        String token = tokenOf(linkOf(created, TransferParty.SELLER));
        callerIs(sellerUser);
        service.accept(accept(token));

        InvitePreview preview = service.preview(token);
        InviteAccepted again = service.accept(accept(token));

        assertEquals("LINKED", preview.state());
        assertEquals(transfers.get(0).getId(), preview.transferId());
        assertEquals(transfers.get(0).getId(), again.transferId());
        verify(eventLog, times(1)).record(any(TransferRequest.class), anyString(), anyString(),
                eq(CaseAction.PARTY_LINKED), anyString());
    }

    @Test
    void oneAccountCannotBeBothPartiesNorTheNotaryAParty() {
        ExternalCaseCreated created = service.open(request());
        callerIs(sellerUser);
        service.accept(accept(tokenOf(linkOf(created, TransferParty.SELLER))));

        String buyerToken = tokenOf(linkOf(created, TransferParty.BUYER));
        assertEquals(TransferErrorCodes.TRANSFER_INVITE_NOT_USABLE, assertThrows(InvalidStateException.class,
                () -> service.accept(accept(buyerToken))).getCode());

        callerIs(notaryId);
        assertEquals(TransferErrorCodes.TRANSFER_INVITE_NOT_USABLE, assertThrows(InvalidStateException.class,
                () -> service.accept(accept(buyerToken))).getCode());
        assertNull(transfers.get(0).getBuyerId());
    }

    @Test
    void anAccountWithAnotherVerifiedIdentityCannotTakeThePlace() {
        ExternalCaseCreated created = service.open(request());
        String token = tokenOf(linkOf(created, TransferParty.SELLER));
        callerIs(sellerUser);
        when(identityPort.findForDeed(sellerUser)).thenReturn(Optional.of(new NotarialIdentity(sellerUser,
                "Otra Persona", "NATIONAL_ID", "9-0999-0999", "0999", 2)));

        assertEquals(TransferErrorCodes.TRANSFER_INVITE_IDENTITY_MISMATCH, assertThrows(InvalidStateException.class,
                () -> service.accept(accept(token))).getCode());
        assertNull(transfers.get(0).getSellerId());

        when(identityPort.findForDeed(sellerUser)).thenReturn(Optional.of(new NotarialIdentity(sellerUser,
                "Persona Vendedora", "NATIONAL_ID", "1-0234-0567", "0567", 2)));
        service.accept(accept(token));
        assertEquals(sellerUser, transfers.get(0).getSellerId());
    }

    @Test
    void aNewLinkReplacesTheFormerOneUpToALimit() {
        ExternalCaseCreated created = service.open(request());
        TransferRequest transfer = transfers.get(0);
        String first = tokenOf(linkOf(created, TransferParty.BUYER));

        InviteLink again = service.resendInvite(transfer.getId(), TransferParty.BUYER,
                new ResendInviteRequest("Corregido@Ejemplo.test", null));

        String second = tokenOf(again);
        assertNotEquals(first, second);
        TransferPartyInvite invite = invites.get(1);
        assertEquals("corregido@ejemplo.test", invite.getEmail());
        assertEquals(2, invite.getSends());
        callerIs(buyerUser);
        assertThrows(NotFoundException.class, () -> service.accept(accept(first)));
        service.accept(accept(second));
        assertEquals(buyerUser, transfer.getBuyerId());

        callerIs(notaryId);
        assertEquals(TransferErrorCodes.TRANSFER_INVITE_ALREADY_LINKED, assertThrows(InvalidStateException.class,
                () -> service.resendInvite(transfer.getId(), TransferParty.BUYER, null)).getCode());
        for (int send = 2; send <= 5; send++) {
            service.resendInvite(transfer.getId(), TransferParty.SELLER, null);
        }
        assertEquals(TransferErrorCodes.TRANSFER_INVITE_SEND_LIMIT, assertThrows(QuotaExceededException.class,
                () -> service.resendInvite(transfer.getId(), TransferParty.SELLER, null)).getCode());
    }

    // Isolation and cancellation ---------------------------------------------------------------------------------------

    @Test
    void anotherNotaryCannotTouchTheFile() {
        ExternalCaseCreated created = service.open(request());
        UUID id = created.id();
        callerIs(otherNotaryId);

        assertEquals(TransferErrorCodes.TRANSFER_NOT_FOUND, assertThrows(NotFoundException.class,
                () -> service.resendInvite(id, TransferParty.SELLER, null)).getCode());
        assertEquals(TransferErrorCodes.TRANSFER_NOT_FOUND, assertThrows(NotFoundException.class,
                () -> service.cancel(id, "No es mío")).getCode());
        assertEquals(TransferStatus.NOTARY_ASSIGNED, transfers.get(0).getStatus());
        assertEquals(1, invites.get(0).getSends());
    }

    @Test
    void theNotaryCancelsTheirFileAndThePeopleWhoNeverEnteredAreForgotten() {
        ExternalCaseCreated created = service.open(request());
        TransferRequest transfer = transfers.get(0);
        callerIs(sellerUser);
        service.accept(accept(tokenOf(linkOf(created, TransferParty.SELLER))));
        String buyerToken = tokenOf(linkOf(created, TransferParty.BUYER));
        callerIs(notaryId);

        assertThrows(InvalidRequestException.class, () -> service.cancel(transfer.getId(), " "));
        service.cancel(transfer.getId(), "Las partes desistieron");

        assertEquals(TransferStatus.CANCELLED, transfer.getStatus());
        verify(feesService).refundOnCancel(transfer, notaryId.toString(), CaseAccess.NOTARY);
        assertEquals(1, invites.size());
        assertEquals(TransferParty.SELLER, invites.get(0).getParty());
        callerIs(buyerUser);
        assertThrows(NotFoundException.class, () -> service.preview(buyerToken));
    }

    @Test
    void theNotaryCannotCancelATransferBornFromAListing() {
        TransferRequest listing = TransferRequest.request(new TransferRequest.Sale("CR", UUID.randomUUID(),
                        UUID.randomUUID(), UUID.randomUUID(), sellerUser, buyerUser, TransferCostPayer.BUYER,
                        new BigDecimal("18500000"), "CRC"), TransferParty.BUYER, buyerUser.toString(), Instant.now());
        listing.assignNotary(notary.getId(), notaryId, "operator", Instant.now());
        transfers.add(listing);

        assertEquals(TransferErrorCodes.TRANSFER_NOT_EXTERNAL, assertThrows(InvalidStateException.class,
                () -> service.cancel(listing.getId(), "No")).getCode());
        assertEquals(TransferErrorCodes.TRANSFER_NOT_EXTERNAL, assertThrows(InvalidStateException.class,
                () -> service.resendInvite(listing.getId(), TransferParty.SELLER, null)).getCode());
        verify(feesService, never()).refundOnCancel(any(), anyString(), anyString());
    }

    @Test
    void aCancelledFileNoLongerTakesAnInvitation() {
        ExternalCaseCreated created = service.open(request());
        String token = tokenOf(linkOf(created, TransferParty.SELLER));
        transfers.get(0).cancel("Motivo", true, "motoria", Instant.now());
        callerIs(sellerUser);

        assertThrows(NotFoundException.class, () -> service.accept(accept(token)));
        verify(transferRepository, never()).lockForUpdate(any());
        verify(inviteRepository, never()).findByParty(any(), isNull());
    }
}
