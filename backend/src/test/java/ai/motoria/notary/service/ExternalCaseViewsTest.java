package ai.motoria.notary.service;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.NotarialIdentityPort;
import ai.motoria.common.port.NotarialIdentityPort.NotarialIdentity;
import ai.motoria.common.port.OneTimeCodePort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserIdentityPort;
import ai.motoria.common.port.VehicleFiscalValuePort;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.PersonalDataCipher;
import ai.motoria.notary.domain.CheckKind;
import ai.motoria.notary.domain.CheckStatus;
import ai.motoria.notary.domain.DeedTemplate;
import ai.motoria.notary.domain.ProtectedIdNumber;
import ai.motoria.notary.domain.TransferCheck;
import ai.motoria.notary.domain.TransferOrigin;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferPartyInvite;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseDetail;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseSummary;
import ai.motoria.notary.dto.NotaryCaseDtos.InviteView;
import ai.motoria.notary.dto.NotaryCaseDtos.TemplateRequest;
import ai.motoria.notary.dto.TransferResponse;
import ai.motoria.notary.repository.CaseEventRepository;
import ai.motoria.notary.repository.DeedDraftRepository;
import ai.motoria.notary.repository.DeedTemplateRepository;
import ai.motoria.notary.repository.DraftAcceptanceRepository;
import ai.motoria.notary.repository.DraftChangeRequestRepository;
import ai.motoria.notary.repository.DraftOtpRepository;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import ai.motoria.notary.repository.TransferCheckRepository;
import ai.motoria.notary.repository.TransferDocumentRepository;
import ai.motoria.notary.repository.TransferPartyInviteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * What each viewer sees of an external file (add-tramite-notarial-externo): the vehicle and the parties are what the
 * notary declared, nothing comes from a listing nor from Motoria's registry, and the Ley 8968 rule of the module holds.
 */
class ExternalCaseViewsTest {

    private static final String CONSENT = "2026-12";
    private static final Instant NOW = Instant.now();
    private static final String SELLER_NUMBER = "102340567";

    private final UUID notaryId = UUID.randomUUID();
    private final UUID sellerUser = UUID.randomUUID();
    private final UUID buyerUser = UUID.randomUUID();

    private final PersonalDataCipher cipher = new PersonalDataCipher(
            Optional.of(Base64.getEncoder().encodeToString(new byte[32])));
    private final TransferPartyInviteRepository inviteRepository = mock(TransferPartyInviteRepository.class);
    private final ListingSalePort listingSalePort = mock(ListingSalePort.class);
    private final VehicleRegistryPort vehicleRegistryPort = mock(VehicleRegistryPort.class);
    private final NotarialIdentityPort identityPort = mock(NotarialIdentityPort.class);
    private final UserContactPort userContactPort = mock(UserContactPort.class);
    private final UserIdentityPort userIdentityPort = mock(UserIdentityPort.class);
    private final TransferCheckRepository checkRepository = mock(TransferCheckRepository.class);
    private final List<TransferCheck> checks = new ArrayList<>();
    private final NotarySettings settings = mock(NotarySettings.class);
    private CaseParties parties;
    private CaseViews views;
    private TransferRequest transfer;
    private TransferPartyInvite sellerInvite;
    private TransferPartyInvite buyerInvite;

    @BeforeEach
    void setUp() {
        when(settings.today()).thenReturn(LocalDate.of(2026, 12, 1));
        when(settings.transferConsentVersion()).thenReturn(CONSENT);
        parties = new CaseParties();
        parties.inviteRepository = inviteRepository;
        parties.cipher = cipher;

        transfer = TransferRequest.external(new TransferRequest.ExternalVehicle("DEM471", "Toyota", "Corolla", 2018),
                "CR", new BigDecimal("9800000"), "CRC", TransferCostPayer.BUYER, UUID.randomUUID(), notaryId, NOW);
        transfer.numberCase("TR-2026-0200");
        sellerInvite = invite(TransferParty.SELLER, "Persona Vendedora", SELLER_NUMBER, "vende@ejemplo.test");
        buyerInvite = invite(TransferParty.BUYER, "Persona Compradora", "203450678", "compra@ejemplo.test");
        when(inviteRepository.findByParty(transfer.getId(), TransferParty.SELLER))
                .thenReturn(Optional.of(sellerInvite));
        when(inviteRepository.findByParty(transfer.getId(), TransferParty.BUYER)).thenReturn(Optional.of(buyerInvite));
        when(inviteRepository.listByTransfer(transfer.getId())).thenReturn(List.of(buyerInvite, sellerInvite));
        when(identityPort.findForDeed(any())).thenReturn(Optional.empty());
        when(userIdentityPort.findIdentity(any())).thenReturn(Optional.empty());

        CaseChecksService checksService = new CaseChecksService();
        checksService.checkRepository = checkRepository;
        checksService.userIdentityPort = userIdentityPort;
        checksService.vehicleRegistryPort = vehicleRegistryPort;
        when(checkRepository.listByTransfer(transfer.getId())).thenAnswer(invocation -> List.copyOf(checks));
        org.mockito.Mockito.doAnswer(invocation -> checks.add(invocation.getArgument(0))).when(checkRepository)
                .persist(any(TransferCheck.class));

        CaseFeesService feesService = mock(CaseFeesService.class);
        when(feesService.charges(transfer)).thenReturn(List.of());

        views = new CaseViews();
        views.checksService = checksService;
        views.feesService = feesService;
        views.draftRepository = mock(DeedDraftRepository.class);
        views.acceptanceRepository = mock(DraftAcceptanceRepository.class);
        views.changeRequestRepository = mock(DraftChangeRequestRepository.class);
        views.otpRepository = mock(DraftOtpRepository.class);
        views.documentRepository = mock(TransferDocumentRepository.class);
        views.eventRepository = mock(CaseEventRepository.class);
        views.applicationRepository = mock(NotaryApplicationRepository.class);
        views.listingSalePort = listingSalePort;
        views.vehicleRegistryPort = vehicleRegistryPort;
        views.identityPort = identityPort;
        views.userContactPort = userContactPort;
        views.oneTimeCodePort = mock(OneTimeCodePort.class);
        views.settings = settings;
        views.caseSettings = NotaryCaseSettings.defaults();
        views.digitalSignaturePort = mock(DigitalSignaturePort.class);
        views.vehicleFiscalValuePort = mock(VehicleFiscalValuePort.class);
        views.fiscalWarningMinRatio = new BigDecimal("0.5");
        views.caseParties = parties;
        views.inviteRepository = inviteRepository;
    }

    private TransferPartyInvite invite(TransferParty party, String name, String number, String email) {
        ProtectedIdNumber protectedNumber = new ProtectedIdNumber(cipher.encrypt(number), "h".repeat(64),
                number.substring(number.length() - 4));
        return TransferPartyInvite.invite(transfer.getId(), party, new TransferPartyInvite.Person(name, "NATIONAL_ID",
                protectedNumber, email, "+50688881111"), "a".repeat(64), NOW, Duration.ofDays(14));
    }

    private void link(TransferParty party, UUID userId, TransferPartyInvite invite) {
        transfer.linkParty(party, userId);
        transfer.grantConsent(party, CONSENT, NOW);
        invite.link(userId, CONSENT, NOW);
    }

    @Test
    void theNotarySeesWhatTheyDeclaredWhileThePartiesHaveNotEntered() {
        CaseDetail detail = views.detail(transfer, CaseAccess.NOTARY, notaryId);

        assertEquals(TransferOrigin.EXTERNAL, detail.origin());
        assertEquals("Toyota Corolla 2018", detail.title());
        assertEquals("DEM471", detail.vehicle().plate());
        assertEquals("Toyota", detail.vehicle().brand());
        assertEquals("2018", detail.vehicle().year());
        assertNull(detail.vehicle().vin());
        assertEquals("Persona Vendedora", detail.seller().fullName());
        assertEquals(SELLER_NUMBER, detail.seller().idNumber());
        assertEquals("vende@ejemplo.test", detail.seller().contact().email());
        assertFalse(detail.seller().linked());
        assertFalse(detail.seller().identityVerified());
        assertFalse(detail.seller().consentInForce());
        assertEquals(2, detail.invites().size());
        InviteView invite = detail.invites().get(0);
        assertEquals("PENDING", invite.state());
        assertEquals(4, invite.sendsLeft());
        assertTrue(detail.actions().contains("RESEND_INVITE"));
        assertTrue(detail.actions().contains("CANCEL"));
        assertFalse(detail.actions().contains("SEND_DRAFT"));
    }

    @Test
    void nothingIsReadFromAListingNorFromMotoriasRegistry() {
        views.detail(transfer, CaseAccess.NOTARY, notaryId);
        views.summary(transfer);

        verifyNoInteractions(listingSalePort, vehicleRegistryPort, userContactPort);
    }

    @Test
    void theChecksOfAnExternalVehicleStayPendingForTheNotary() {
        CaseDetail detail = views.detail(transfer, CaseAccess.NOTARY, notaryId);

        assertEquals(CheckKind.values().length, detail.checks().size());
        assertTrue(detail.checks().stream().allMatch(check -> check.status() == CheckStatus.PENDING),
                "Motoria verified nothing of a vehicle that is not in Motoria");
    }

    @Test
    void aPartyThatEnteredAndRevokedItsConsentIsHiddenFromTheNotary() {
        link(TransferParty.SELLER, sellerUser, sellerInvite);
        CaseDetail withConsent = views.detail(transfer, CaseAccess.NOTARY, notaryId);
        assertTrue(withConsent.seller().linked());
        assertTrue(withConsent.seller().consentInForce());
        assertEquals(SELLER_NUMBER, withConsent.seller().idNumber());

        transfer.revokeConsent(TransferParty.SELLER, NOW);
        CaseDetail revoked = views.detail(transfer, CaseAccess.NOTARY, notaryId);

        assertNull(revoked.seller().fullName());
        assertNull(revoked.seller().idNumber());
        assertNull(revoked.seller().contact());
        assertTrue(revoked.seller().linked());
        assertNull(views.summary(transfer).sellerName());
        assertEquals("Persona Compradora", views.summary(transfer).buyerName());
    }

    @Test
    void theIdentityCountsAsVerifiedOnlyWithAVerifiedAccount() {
        link(TransferParty.SELLER, sellerUser, sellerInvite);
        assertFalse(views.detail(transfer, CaseAccess.NOTARY, notaryId).seller().identityVerified());

        when(identityPort.findForDeed(sellerUser)).thenReturn(Optional.of(new NotarialIdentity(sellerUser,
                "Persona Vendedora", "NATIONAL_ID", SELLER_NUMBER, "0567", 2)));
        assertTrue(views.detail(transfer, CaseAccess.NOTARY, notaryId).seller().identityVerified());
    }

    @Test
    void theBackofficeSeesTheNumberMaskedTheOriginAndCannotReassign() {
        CaseDetail detail = views.detail(transfer, CaseAccess.MOTORIA, UUID.randomUUID());

        assertEquals(TransferOrigin.EXTERNAL, detail.origin());
        assertEquals("•••••0567", detail.seller().idNumber());
        assertEquals("vende@ejemplo.test", detail.seller().contact().email());
        assertEquals(2, detail.invites().size());
        assertFalse(detail.actions().contains("REASSIGN"));
        assertTrue(detail.actions().contains("CANCEL"));
    }

    @Test
    void aPartySeesNeitherContactsNorNumbersInClearNorTheInvitations() {
        link(TransferParty.SELLER, sellerUser, sellerInvite);
        link(TransferParty.BUYER, buyerUser, buyerInvite);
        when(views.eventRepository.listByActor(any(), any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of());

        CaseDetail detail = views.detail(transfer, CaseAccess.BUYER, buyerUser);

        assertEquals("•••••0567", detail.seller().idNumber());
        assertNull(detail.seller().contact());
        assertNull(detail.buyer().contact());
        assertTrue(detail.invites().isEmpty());
        assertEquals(TransferOrigin.EXTERNAL, detail.origin());
    }

    @Test
    void theDraftCanBeSentOnceBothPartiesEntered() {
        when(views.draftRepository.listByTransfer(transfer.getId())).thenReturn(List.of(
                ai.motoria.notary.domain.DeedDraft.create(transfer.getId(), 1, "PRIMERO: texto", null, null, "k",
                        "0".repeat(64), 10)));
        assertFalse(views.detail(transfer, CaseAccess.NOTARY, notaryId).actions().contains("SEND_DRAFT"));

        link(TransferParty.SELLER, sellerUser, sellerInvite);
        link(TransferParty.BUYER, buyerUser, buyerInvite);
        List<String> actions = views.detail(transfer, CaseAccess.NOTARY, notaryId).actions();

        assertTrue(actions.contains("SEND_DRAFT"));
        assertFalse(actions.contains("RESEND_INVITE"));
        CaseSummary summary = views.summary(transfer);
        assertEquals(2, summary.partiesLinked());
        assertEquals(TransferOrigin.EXTERNAL, summary.origin());
        assertEquals("DEM471", summary.plate());
    }

    @Test
    void theDraftIsFilledWithTheDeclaredDataAndNeverInventsTheVin() {
        DraftService drafts = new DraftService();
        drafts.applicationRepository = mock(NotaryApplicationRepository.class);
        drafts.listingSalePort = listingSalePort;
        drafts.vehicleRegistryPort = vehicleRegistryPort;
        drafts.identityPort = identityPort;
        drafts.settings = settings;
        drafts.caseParties = parties;

        Map<String, String> values = drafts.values(transfer);

        assertEquals("Persona Vendedora", values.get("vendedor.nombre"));
        assertEquals(SELLER_NUMBER, values.get("vendedor.cedula"));
        assertEquals("cédula de identidad", values.get("comprador.tipo_identificacion"));
        assertEquals("DEM471", values.get("vehiculo.placa"));
        assertEquals("2018", values.get("vehiculo.anio"));
        assertTrue(values.containsKey("vehiculo.vin"));
        assertNull(values.get("vehiculo.vin"));
        assertNull(values.get("vehiculo.color"));
        assertNotNull(values.get("precio.letras"));
        verifyNoInteractions(listingSalePort, vehicleRegistryPort);
    }

    @Test
    void aPriceDeclaredInDollarsIsNotWrittenAsColones() {
        TransferRequest dollars = TransferRequest.external(new TransferRequest.ExternalVehicle("DEM472", "Toyota",
                "Hilux", 2020), "CR", new BigDecimal("25000"), "USD", TransferCostPayer.BUYER, UUID.randomUUID(),
                notaryId, NOW);
        DraftService drafts = new DraftService();
        drafts.applicationRepository = mock(NotaryApplicationRepository.class);
        drafts.settings = settings;
        drafts.caseParties = parties;

        assertNull(drafts.values(dollars).get("precio.numero"));
    }

    @Test
    void theTrayOfTheBackofficeCarriesTheOriginAndTheDeclaredVehicle() {
        TransferViews trayViews = new TransferViews();
        trayViews.applicationRepository = mock(NotaryApplicationRepository.class);
        trayViews.listingSalePort = listingSalePort;
        trayViews.userContactPort = userContactPort;
        trayViews.settings = settings;
        trayViews.caseParties = parties;

        TransferResponse row = trayViews.forBackoffice(transfer);

        assertEquals(TransferOrigin.EXTERNAL, row.origin());
        assertEquals("DEM471", row.externalPlate());
        assertEquals("Toyota Corolla 2018", row.listingTitle());
        assertNull(row.listingId());
        assertNull(row.appointmentId());
        assertEquals("vende@ejemplo.test", row.sellerContact().email());
        verifyNoInteractions(listingSalePort, userContactPort);
    }

    @Test
    void aNumberThatCannotBeDecryptedIsShownMaskedInsteadOfFailingTheFile() {
        ProtectedIdNumber broken = new ProtectedIdNumber("v1:ZGVtbw==", "h".repeat(64), "0471");
        TransferPartyInvite seeded = TransferPartyInvite.invite(transfer.getId(), TransferParty.SELLER,
                new TransferPartyInvite.Person("Persona", "NATIONAL_ID", broken, "p@ejemplo.test", null),
                "b".repeat(64), NOW, Duration.ofDays(14));

        assertEquals("•••••0471", parties.idNumber(seeded));
    }

    // Templates: a notary neither edits nor uses the template of another notary --------------------------------------

    @Test
    void aNotaryNeitherEditsNorUsesTheTemplateOfAnotherNotary() {
        UUID otherNotary = UUID.randomUUID();
        DeedTemplate template = DeedTemplate.create("CR", "Mi plantilla", null, "PRIMERO: {{vehiculo.placa}}",
                otherNotary);
        DeedTemplateRepository templates = mock(DeedTemplateRepository.class);
        when(templates.findByIdOptional(template.getId())).thenReturn(Optional.of(template));
        CurrentUser currentUser = mock(CurrentUser.class);
        when(currentUser.id()).thenReturn(notaryId);
        DeedTemplateService templateService = new DeedTemplateService();
        templateService.templateRepository = templates;
        templateService.settings = settings;
        templateService.currentUser = currentUser;
        DraftService drafts = new DraftService();
        drafts.templateRepository = templates;

        assertThrows(NotFoundException.class, () -> templateService.update(template.getId(),
                new TemplateRequest("Robada", null, "PRIMERO: texto", true), false));
        assertThrows(NotFoundException.class, () -> drafts.generate(transfer, template.getId(), notaryId));
        assertEquals("Mi plantilla", template.getName());
        verify(templates, never()).persist(any(DeedTemplate.class));
    }
}
