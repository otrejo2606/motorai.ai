package ai.motoria.notary.service;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.exception.QuotaExceededException;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.notary.domain.DeedDraft;
import ai.motoria.notary.domain.DraftAcceptance;
import ai.motoria.notary.domain.DraftOtp;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.OtpChannel;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.integration.DraftPdfRenderer;
import ai.motoria.notary.repository.CaseEventRepository;
import ai.motoria.notary.repository.DeedDraftRepository;
import ai.motoria.notary.repository.DraftAcceptanceRepository;
import ai.motoria.notary.repository.DraftChangeRequestRepository;
import ai.motoria.notary.repository.DraftOtpRepository;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import ai.motoria.notary.repository.TransferRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Access, acceptance with a one-time code and invalidation by a new version (add-modulo-notarios D2, D10).
 */
class NotaryCaseServicesTest {

    private static final String CONSENT = "2026-12";
    private static final Instant NOW = Instant.now();

    private final UUID sellerId = UUID.randomUUID();
    private final UUID buyerId = UUID.randomUUID();
    private final UUID notaryId = UUID.randomUUID();
    private final UUID strangerId = UUID.randomUUID();

    private final TransferRequestRepository transferRepository = mock(TransferRequestRepository.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final DraftOtpRepository otpRepository = mock(DraftOtpRepository.class);
    private final DraftAcceptanceRepository acceptanceRepository = mock(DraftAcceptanceRepository.class);
    private final DeedDraftRepository draftRepository = mock(DeedDraftRepository.class);
    private final NotaryApplicationRepository applications = mock(NotaryApplicationRepository.class);
    private final NotaryApplication notaryApplication = mock(NotaryApplication.class);
    private final List<DraftAcceptance> acceptances = new ArrayList<>();
    private TransferRequest transfer;
    private CaseAccess access;
    private OtpCodes codes;

    @BeforeEach
    void setUp() {
        transfer = TransferRequest.request(new TransferRequest.Sale("CR", UUID.randomUUID(), UUID.randomUUID(),
                        UUID.randomUUID(), sellerId, buyerId, TransferCostPayer.BUYER, new BigDecimal("18500000"),
                        "CRC"),
                TransferParty.BUYER, buyerId.toString(), NOW);
        transfer.assignNotary(UUID.randomUUID(), notaryId, "operator", NOW);
        transfer.grantConsent(TransferParty.BUYER, CONSENT, NOW);
        transfer.grantConsent(TransferParty.SELLER, CONSENT, NOW);
        when(transferRepository.findByIdOptional(transfer.getId())).thenReturn(Optional.of(transfer));

        access = new CaseAccess();
        access.transferRepository = transferRepository;
        access.currentUser = currentUser;
        access.applications = applications;
        access.settings = mock(NotarySettings.class);
        when(access.settings.today()).thenReturn(LocalDate.of(2026, 12, 1));
        when(notaryApplication.inGoodStanding(any())).thenReturn(true);
        when(applications.findByUser(notaryId)).thenReturn(Optional.of(notaryApplication));
        codes = new OtpCodes(Optional.of("c2VjcmV0LWtleS1mb3ItdGVzdHMtMDEyMzQ1Njc4OWFiY2RlZg=="));

        when(acceptanceRepository.listValid(transfer.getId())).thenAnswer(invocation ->
                acceptances.stream().filter(DraftAcceptance::isValid).toList());
        doAnswer(invocation -> acceptances.add(invocation.getArgument(0))).when(acceptanceRepository)
                .persist(any(DraftAcceptance.class));
    }

    private void callerIs(UUID userId) {
        when(currentUser.id()).thenReturn(userId);
    }

    @Test
    void onlyThePartiesTheAssignedNotaryAndTheBackofficeOpenTheFile() {
        callerIs(strangerId);
        assertThrows(NotFoundException.class, () -> access.forParty(transfer.getId()));
        assertThrows(NotFoundException.class, () -> access.forNotary(transfer.getId()));

        callerIs(buyerId);
        assertEquals(transfer, access.forParty(transfer.getId()));
        NotFoundException asNotary = assertThrows(NotFoundException.class, () -> access.forNotary(transfer.getId()));
        assertEquals(TransferErrorCodes.TRANSFER_NOT_FOUND, asNotary.getCode());

        callerIs(notaryId);
        assertEquals(transfer, access.forNotary(transfer.getId()));
        assertThrows(NotFoundException.class, () -> access.forParty(transfer.getId()));

        UUID other = UUID.randomUUID();
        assertThrows(NotFoundException.class, () -> access.forNotary(other));
    }

    private DraftService draftService() {
        DraftService service = new DraftService();
        service.draftRepository = draftRepository;
        service.acceptanceRepository = acceptanceRepository;
        service.otpRepository = otpRepository;
        service.mediaPort = mock(MediaPort.class);
        service.pdfRenderer = new DraftPdfRenderer();
        service.eventLog = mock(CaseEventLog.class);
        return service;
    }

    /** Accepts the version under review as shown to the party (version and fingerprint of its PDF). */
    private PartyCaseService.Outcome acceptShown(PartyCaseService service, String code) {
        Integer version = transfer.getReviewVersion();
        String sha = version == null ? null
                : draftRepository.findVersion(transfer.getId(), version).map(DeedDraft::getPdfSha256).orElse(null);
        return service.verifyCode(transfer.getId(), code, version, sha);
    }

    private DeedDraft draft(int version, String body) {
        byte[] pdf = new DraftPdfRenderer().render("TR-2026-0142", version, body);
        DeedDraft draft = DeedDraft.create(transfer.getId(), version, body, null, null, "generated/x/v" + version,
                DraftService.sha256(pdf), pdf.length);
        when(draftRepository.findVersion(transfer.getId(), version)).thenReturn(Optional.of(draft));
        return draft;
    }

    private PartyCaseService partyService(DraftService drafts) {
        PartyCaseService service = new PartyCaseService();
        service.access = access;
        service.views = mock(CaseViews.class);
        service.eventLog = mock(CaseEventLog.class);
        service.notifier = mock(CaseNotifier.class);
        service.draftService = drafts;
        service.otpRepository = otpRepository;
        service.acceptanceRepository = acceptanceRepository;
        service.changeRequestRepository = mock(DraftChangeRequestRepository.class);
        service.eventRepository = mock(CaseEventRepository.class);
        service.otpCodes = codes;
        service.caseSettings = NotaryCaseSettings.defaults();
        service.transferRepository = transferRepository;
        service.origin = mock(RequestOrigin.class);
        when(service.origin.ip()).thenReturn("203.0.113.7");
        when(service.origin.userAgent()).thenReturn("Pruebas/1.0");
        return service;
    }

    private DraftOtp openCode(TransferParty party, UUID userId, String code) {
        UUID id = UUID.randomUUID();
        DraftOtp otp = DraftOtp.issue(id, transfer.getId(), transfer.getReviewVersion(), party, userId,
                codes.hash(id, code), OtpChannel.SMS, "••• ••• 1234", Instant.now(),
                java.time.Duration.ofMinutes(10));
        when(otpRepository.findOpen(transfer.getId(), party)).thenReturn(Optional.of(otp));
        when(otpRepository.findOpenForUpdate(transfer.getId(), party)).thenReturn(Optional.of(otp));
        return otp;
    }

    @Test
    void bothAcceptancesWithTheirEvidenceMoveTheFileToTheExpenses() {
        DeedDraft v1 = draft(1, "PRIMERO: texto");
        transfer.sendForReview(1, "notary", NOW);
        PartyCaseService service = partyService(draftService());

        callerIs(sellerId);
        openCode(TransferParty.SELLER, sellerId, "482913");
        PartyCaseService.Outcome seller = acceptShown(service, "482913");
        assertNull(seller.error());
        assertEquals(TransferStatus.PARTIES_REVIEW, transfer.getStatus());
        DraftAcceptance evidence = acceptances.get(0);
        assertEquals(v1.getPdfSha256(), evidence.getPdfSha256());
        assertEquals(1, evidence.getDraftVersion());
        assertEquals(OtpChannel.SMS, evidence.getChannel());
        assertEquals("••• ••• 1234", evidence.getMaskedDestination());
        assertEquals("203.0.113.7", evidence.getIpAddress());
        assertEquals("Pruebas/1.0", evidence.getUserAgent());

        callerIs(buyerId);
        openCode(TransferParty.BUYER, buyerId, "100200");
        assertNull(acceptShown(service, "100200").error());
        assertEquals(TransferStatus.FEES_PENDING, transfer.getStatus());
    }

    @Test
    void aWrongCodeCountsAnAttemptAndIsReported() {
        draft(1, "PRIMERO: texto");
        transfer.sendForReview(1, "notary", NOW);
        PartyCaseService service = partyService(draftService());
        callerIs(buyerId);
        DraftOtp otp = openCode(TransferParty.BUYER, buyerId, "111111");

        PartyCaseService.Outcome outcome = acceptShown(service, "999999");

        InvalidRequestException error = assertInstanceOf(InvalidRequestException.class, outcome.error());
        assertEquals(TransferErrorCodes.CASE_OTP_INVALID, error.getCode());
        assertEquals(1, otp.getAttempts());
        assertTrue(acceptances.isEmpty());
        for (int attempt = 2; attempt < 5; attempt++) {
            acceptShown(service, "999999");
        }
        PartyCaseService.Outcome locked = acceptShown(service, "999999");
        assertEquals(TransferErrorCodes.CASE_OTP_LOCKED,
                assertInstanceOf(QuotaExceededException.class, locked.error()).getCode());
    }

    @Test
    void aNewVersionInvalidatesEarlierAcceptancesAndOpenCodes() {
        draft(1, "PRIMERO: texto");
        draft(2, "PRIMERO: texto corregido");
        transfer.sendForReview(1, "notary", NOW);
        DraftService drafts = draftService();
        PartyCaseService service = partyService(drafts);
        callerIs(sellerId);
        openCode(TransferParty.SELLER, sellerId, "482913");
        assertNull(acceptShown(service, "482913").error());
        callerIs(buyerId);
        DraftOtp buyerCode = openCode(TransferParty.BUYER, buyerId, "100200");
        when(otpRepository.listOpen(transfer.getId())).thenReturn(List.of(buyerCode));

        drafts.send(transfer, 2, notaryId.toString(), CaseAccess.NOTARY);

        assertEquals(2, transfer.getReviewVersion());
        assertEquals(TransferStatus.PARTIES_REVIEW, transfer.getStatus());
        assertFalse(acceptances.get(0).isValid());
        assertFalse(buyerCode.isOpen());
        when(otpRepository.findOpen(transfer.getId(), TransferParty.BUYER)).thenReturn(Optional.empty());
        when(otpRepository.findOpenForUpdate(transfer.getId(), TransferParty.BUYER)).thenReturn(Optional.empty());
        PartyCaseService.Outcome stale = acceptShown(service, "100200");
        assertEquals(TransferErrorCodes.CASE_OTP_NOT_REQUESTED,
                assertInstanceOf(InvalidStateException.class, stale.error()).getCode());
    }

    @Test
    void aPartyCannotAcceptWhenNothingIsUnderReview() {
        PartyCaseService service = partyService(draftService());
        callerIs(buyerId);

        InvalidStateException error = assertThrows(InvalidStateException.class,
                () -> acceptShown(service, "123456"));
        assertEquals(TransferErrorCodes.CASE_DRAFT_NOT_IN_REVIEW, error.getCode());
        callerIs(strangerId);
        assertThrows(NotFoundException.class, () -> acceptShown(service, "123456"));
    }

    @Test
    void anAcceptanceOfAnotherVersionOrPdfIsRefusedWithoutSpendingTheCode() {
        DeedDraft v1 = draft(1, "PRIMERO: texto");
        draft(2, "PRIMERO: texto corregido");
        transfer.sendForReview(2, "notary", NOW);
        PartyCaseService service = partyService(draftService());
        callerIs(buyerId);
        DraftOtp otp = openCode(TransferParty.BUYER, buyerId, "100200");

        PartyCaseService.Outcome older = service.verifyCode(transfer.getId(), "100200", 1, v1.getPdfSha256());
        assertEquals(TransferErrorCodes.CASE_DRAFT_OUTDATED,
                assertInstanceOf(InvalidStateException.class, older.error()).getCode());
        PartyCaseService.Outcome otherPdf = service.verifyCode(transfer.getId(), "100200", 2, v1.getPdfSha256());
        assertEquals(TransferErrorCodes.CASE_DRAFT_OUTDATED,
                assertInstanceOf(InvalidStateException.class, otherPdf.error()).getCode());
        assertEquals(0, otp.getAttempts());
        assertTrue(acceptances.isEmpty());

        InvalidStateException code = assertThrows(InvalidStateException.class,
                () -> service.issueCode(transfer.getId(), OtpChannel.SMS, 1, v1.getPdfSha256()));
        assertEquals(TransferErrorCodes.CASE_DRAFT_OUTDATED, code.getCode());

        assertNull(acceptShown(service, "100200").error());
        assertEquals(2, acceptances.get(0).getDraftVersion());
    }

    @Test
    void theFileAndTheChallengeAreLockedBeforeVerifying() {
        draft(1, "PRIMERO: texto");
        transfer.sendForReview(1, "notary", NOW);
        PartyCaseService service = partyService(draftService());
        callerIs(sellerId);
        openCode(TransferParty.SELLER, sellerId, "482913");

        assertNull(acceptShown(service, "482913").error());

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(transferRepository, otpRepository);
        order.verify(transferRepository).lockForUpdate(transfer);
        order.verify(otpRepository).findOpenForUpdate(transfer.getId(), TransferParty.SELLER);
    }

    @Test
    void resendingTheVersionAlreadyUnderReviewKeepsTheAcceptances() {
        draft(1, "PRIMERO: texto");
        transfer.sendForReview(1, "notary", NOW);
        DraftService drafts = draftService();
        PartyCaseService service = partyService(drafts);
        callerIs(sellerId);
        openCode(TransferParty.SELLER, sellerId, "482913");
        assertNull(acceptShown(service, "482913").error());

        assertFalse(drafts.send(transfer, 1, notaryId.toString(), CaseAccess.NOTARY));

        assertTrue(acceptances.get(0).isValid());
        assertEquals(TransferStatus.PARTIES_REVIEW, transfer.getStatus());
    }

    @Test
    void theCodesOfADayAreCapped() {
        draft(1, "PRIMERO: texto");
        transfer.sendForReview(1, "notary", NOW);
        PartyCaseService service = partyService(draftService());
        service.oneTimeCodePort = mock(ai.motoria.common.port.OneTimeCodePort.class);
        when(service.oneTimeCodePort.maskedDestination(any(), any())).thenReturn("••• 1234");
        callerIs(buyerId);
        when(otpRepository.findOpenForUpdate(transfer.getId(), TransferParty.BUYER)).thenReturn(Optional.empty());
        when(otpRepository.countSince(eq(transfer.getId()), eq(TransferParty.BUYER), any()))
                .thenAnswer(call -> call.<Instant>getArgument(2).isBefore(Instant.now().minus(java.time.Duration.ofHours(2)))
                        ? 6L : 1L);
        String sha = draftRepository.findVersion(transfer.getId(), 1).orElseThrow().getPdfSha256();

        QuotaExceededException error = assertThrows(QuotaExceededException.class,
                () -> service.issueCode(transfer.getId(), OtpChannel.SMS, 1, sha));
        assertEquals(TransferErrorCodes.CASE_OTP_RESEND_LIMIT, error.getCode());
        verify(otpRepository, org.mockito.Mockito.never()).persist(any(DraftOtp.class));
    }

    @Test
    void theCodeIsStoredOnlyAsAKeyedHash() {
        UUID challenge = UUID.randomUUID();
        String code = codes.newCode();

        String hash = codes.hash(challenge, code);

        assertEquals(6, code.length());
        assertEquals(64, hash.length());
        assertFalse(hash.contains(code));
        assertFalse(hash.equals(codes.hash(UUID.randomUUID(), code)));
        assertNotNull(new OtpCodes(Optional.empty()).hash(challenge, code));
    }

    @Test
    void theDraftPdfIsMarkedAndItsHashIsStable() throws Exception {
        byte[] pdf = new DraftPdfRenderer().render("TR-2026-0142", 3, "# ESCRITURA\n\nPRIMERO: ₡18 500 000 **negrita**");
        String text;
        try (org.apache.pdfbox.pdmodel.PDDocument document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            text = new org.apache.pdfbox.text.PDFTextStripper().getText(document);
        }

        assertTrue(text.contains("BORRADOR – NO ES LA ESCRITURA") || text.contains("BORRADOR"), text);
        assertTrue(text.contains("Versión 3"), text);
        assertTrue(text.contains("Aceptar este borrador no es firmar la escritura"), text);
        assertEquals(64, DraftService.sha256(pdf).length());
    }

    @Test
    void theDraftPdfIsDeterministicSoAMissingCopyCanBeRestored() {
        String body = "# ESCRITURA\n\nPRIMERO: texto";
        byte[] first = new DraftPdfRenderer().render("TR-2026-0142", 2, body);
        byte[] second = new DraftPdfRenderer().render("TR-2026-0142", 2, body);
        assertEquals(DraftService.sha256(first), DraftService.sha256(second));

        DraftService service = draftService();
        DeedDraft stored = DeedDraft.create(transfer.getId(), 2, body, null, null, "generated/notary-drafts/x/v2.pdf",
                DraftService.sha256(first), first.length);
        when(service.mediaPort.readGeneratedFile(any(), org.mockito.ArgumentMatchers.anyLong()))
                .thenThrow(new IllegalStateException("missing"));
        transfer.numberCase("TR-2026-0142");
        service.ensureStored(transfer, stored);
        verify(service.mediaPort).storeGeneratedFile(eq("generated/notary-drafts/x/v2.pdf"), any(), eq("application/pdf"));
    }

    @Test
    void sharesOfTheExpensesFollowThePayer() {
        assertEquals(Map.of(TransferParty.BUYER, new BigDecimal("927575")),
                CaseFeesService.shares(TransferCostPayer.BUYER, new BigDecimal("927575")));
        Map<TransferParty, BigDecimal> split = CaseFeesService.shares(TransferCostPayer.SPLIT, new BigDecimal("927575"));
        assertEquals(new BigDecimal("463788"), split.get(TransferParty.BUYER));
        assertEquals(new BigDecimal("463787"), split.get(TransferParty.SELLER));
        assertTrue(CaseFeesService.shares(TransferCostPayer.SELLER, BigDecimal.ZERO).isEmpty());
    }

    @Test
    void reassigningDoesNotLeakTheFileToTheFormerNotary() {
        callerIs(notaryId);
        assertEquals(transfer, access.forNotary(transfer.getId()));
        transfer.assignNotary(UUID.randomUUID(), UUID.randomUUID(), "operator", NOW);

        assertThrows(NotFoundException.class, () -> access.forNotary(transfer.getId()));
        verify(transferRepository, org.mockito.Mockito.atLeastOnce()).findByIdOptional(eq(transfer.getId()));
    }

    /** A suspended notary, or one with a lapsed credential, no longer works the files still assigned to them. */
    @Test
    void aSuspendedNotaryNoLongerWorksTheFile() {
        callerIs(notaryId);
        when(notaryApplication.inGoodStanding(any())).thenReturn(false);

        ForbiddenOperationException refused = assertThrows(ForbiddenOperationException.class,
                () -> access.forNotary(transfer.getId()));
        assertEquals(TransferErrorCodes.NOTARY_NOT_IN_GOOD_STANDING, refused.getCode());

        NotaryCaseService service = new NotaryCaseService();
        service.access = access;
        assertThrows(ForbiddenOperationException.class, () -> service.requestDigitalSignature(transfer.getId()));
    }

    @Test
    void theDigitalSignatureChecksTheFileBeforeAnythingElse() {
        callerIs(strangerId);
        NotaryCaseService service = new NotaryCaseService();
        service.access = access;
        assertThrows(NotFoundException.class, () -> service.requestDigitalSignature(transfer.getId()));
    }

    @Test
    void theNotaryInGoodStandingIsActiveWithCredentialsInForce() {
        NotaryApplication fresh = NotaryApplication.start(UUID.randomUUID(), "CR");
        assertFalse(fresh.inGoodStanding(LocalDate.of(2026, 12, 1)));
        assertTrue(TransferViews.notaryOf(fresh, LocalDate.of(2026, 12, 1)).frozen());
    }
}
