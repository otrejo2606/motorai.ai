package ai.motoria.notary.service;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.port.VehicleFiscalValuePort;
import ai.motoria.common.port.TransferCostPort.TransferCostQuote;
import ai.motoria.notary.domain.DraftAcceptance;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.dto.NotaryCaseDtos.TermsRequest;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.DraftAcceptanceRepository;
import ai.motoria.notary.repository.DraftOtpRepository;
import ai.motoria.notary.repository.TransferRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Terms of a notarial file (amounts, who pays, fees): what they may change and what a change undoes. */
class NotaryCaseTermsTest {

    private static final Instant NOW = Instant.parse("2026-12-22T15:00:00Z");

    private final CaseFeesService fees = mock(CaseFeesService.class);
    private final DraftAcceptanceRepository acceptances = mock(DraftAcceptanceRepository.class);
    private final VehicleFiscalValuePort fiscalValuePort = mock(VehicleFiscalValuePort.class);
    private NotaryCaseService service;
    private TransferRequest transfer;

    @BeforeEach
    void setUp() {
        transfer = TransferRequest.request(new TransferRequest.Sale("CR", UUID.randomUUID(), UUID.randomUUID(),
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), TransferCostPayer.BUYER,
                        new BigDecimal("18500000"), "CRC"), TransferParty.BUYER, "buyer", NOW);
        transfer.assignNotary(UUID.randomUUID(), UUID.randomUUID(), "operator", NOW);
        transfer.grantConsent(TransferParty.BUYER, "2026-12", NOW);
        transfer.grantConsent(TransferParty.SELLER, "2026-12", NOW);
        transfer.sendForReview(1, "notary", NOW);
        transfer.partiesAccepted("motoria", NOW);

        service = new NotaryCaseService();
        service.access = mock(CaseAccess.class);
        when(service.access.forNotary(transfer.getId())).thenReturn(transfer);
        when(service.access.callerKey()).thenReturn("notary");
        service.views = mock(CaseViews.class);
        service.eventLog = mock(CaseEventLog.class);
        service.notifier = mock(CaseNotifier.class);
        service.feesService = fees;
        service.transferRepository = mock(TransferRequestRepository.class);
        service.caseSettings = NotaryCaseSettings.defaults();
        service.vehicleFiscalValuePort = fiscalValuePort;
        DraftService drafts = new DraftService();
        drafts.acceptanceRepository = acceptances;
        drafts.otpRepository = mock(DraftOtpRepository.class);
        service.draftService = drafts;
        when(fees.quote(any())).thenReturn(new TransferCostQuote(new BigDecimal("18500000"), new BigDecimal("250000"),
                new BigDecimal("250000"), null, null, null, null, null, new BigDecimal("927575"), "TEST"));
    }

    @Test
    void theTermsCannotChangeWhileAShareIsBeingPaidOrPaid() {
        when(fees.hasOpenOrPaidCharge(transfer)).thenReturn(true);

        InvalidStateException error = assertThrows(InvalidStateException.class, () -> service.updateTerms(
                transfer.getId(), new TermsRequest(null, null, TransferCostPayer.SPLIT, null, null)));

        assertEquals(TransferErrorCodes.CASE_FEES_CHARGE_OPEN, error.getCode());
        assertEquals(TransferCostPayer.BUYER, transfer.getCostPayer());
        verify(service.transferRepository).lockForUpdate(transfer);
    }

    @Test
    void changingWhoPaysSendsTheFileBackToTheParties() {
        DraftAcceptance accepted = mock(DraftAcceptance.class);
        when(acceptances.listValid(transfer.getId())).thenReturn(List.of(accepted));

        service.updateTerms(transfer.getId(), new TermsRequest(null, null, TransferCostPayer.SPLIT, null, null));

        assertEquals(TransferStatus.PARTIES_REVIEW, transfer.getStatus());
        verify(accepted).invalidate(any());
    }

    @Test
    void theFiscalValueConfirmedByTheNotaryIsKeptForTheVehicle() {
        service.updateTerms(transfer.getId(), new TermsRequest(null, new BigDecimal("16000000"), null, null, null));

        verify(fiscalValuePort).recordNotaryFiscalValue(eq(transfer.getVehicleId()), eq(new BigDecimal("16000000")),
                any(), eq(transfer.getId().toString()));
    }

    @Test
    void termsWithoutFiscalValueStoreNothing() {
        service.updateTerms(transfer.getId(), new TermsRequest(null, null, TransferCostPayer.SPLIT, null, null));

        verify(fiscalValuePort, never()).recordNotaryFiscalValue(any(), any(), any(), any());
    }

    @Test
    void savingTheSameTermsKeepsTheAcceptances() {
        service.updateTerms(transfer.getId(), new TermsRequest(null, null, TransferCostPayer.BUYER, null, null));

        assertEquals(TransferStatus.FEES_PENDING, transfer.getStatus());
    }

    @Test
    void feesOutsideTheRangeOfTheTariffWaitForTheBackoffice() {
        service.updateTerms(transfer.getId(), new TermsRequest(null, null, null, new BigDecimal("400000"),
                "Traspaso con gravamen"));

        assertTrue(transfer.feesAwaitReview(), "160 % of the tariff");
        assertEquals(TransferStatus.PARTIES_REVIEW, transfer.getStatus());
        assertThrows(InvalidStateException.class, () -> CaseFeesService.requireFeesReviewed(transfer));

        transfer.reviewFees(false, "Honorarios sin justificación", "bo", NOW);
        assertFalse(transfer.feesAwaitReview());
        assertNull(transfer.getFeeOverride(), "a rejection goes back to the tariff");
    }

    @Test
    void feesWithinTheRangeNeedNoReview() {
        service.updateTerms(transfer.getId(), new TermsRequest(null, null, null, new BigDecimal("300000"),
                "Traspaso con gravamen"));

        assertFalse(transfer.feesAwaitReview(), "120 % of the tariff");
        assertTrue(NotaryCaseSettings.defaults().feesWithinRange(new BigDecimal("312500"), new BigDecimal("250000")));
        assertFalse(NotaryCaseSettings.defaults().feesWithinRange(new BigDecimal("240000"), new BigDecimal("250000")));
        assertFalse(NotaryCaseSettings.defaults().feesWithinRange(new BigDecimal("1"), null));
    }
}
