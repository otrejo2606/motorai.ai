package ai.motoria.notary.service;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.TransferCostPort;
import ai.motoria.common.port.TransferCostPort.TransferCostQuote;
import ai.motoria.notary.domain.TransferFeeCharge;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.TransferFeeChargeRepository;
import ai.motoria.notary.repository.TransferRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Payment of the expenses of a notarial file: what a payment may settle and what a cancellation gives back. */
class CaseFeesServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-22T15:00:00Z");
    /** ₡927 575: fees 250 000 + VAT 32 500 + tax 462 500 + registry and stamps 182 575. */
    private static final TransferCostQuote QUOTE = new TransferCostQuote(new BigDecimal("18500000"),
            new BigDecimal("250000"), new BigDecimal("250000"), new BigDecimal("13"), new BigDecimal("32500"),
            new BigDecimal("2.5"), new BigDecimal("462500"), new BigDecimal("182575"), new BigDecimal("927575"), "TEST");

    private final TransferFeeChargeRepository feeCharges = mock(TransferFeeChargeRepository.class);
    private final TransferRequestRepository transfers = mock(TransferRequestRepository.class);
    private final ChargePort chargePort = mock(ChargePort.class);
    private final List<TransferFeeCharge> shares = new ArrayList<>();
    private CaseFeesService service;
    private TransferRequest transfer;

    @BeforeEach
    void setUp() {
        service = new CaseFeesService();
        service.feeChargeRepository = feeCharges;
        service.transferRepository = transfers;
        service.chargePort = chargePort;
        service.transferCostPort = mock(TransferCostPort.class);
        service.eventLog = mock(CaseEventLog.class);
        service.notifier = mock(CaseNotifier.class);
        when(service.transferCostPort.quote(any(), any(), any(), any())).thenReturn(QUOTE);
        transfer = TransferRequest.request(new TransferRequest.Sale("CR", UUID.randomUUID(), UUID.randomUUID(),
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), TransferCostPayer.BUYER,
                        new BigDecimal("18500000"), "CRC"), TransferParty.BUYER, "buyer", NOW);
        transfer.assignNotary(UUID.randomUUID(), UUID.randomUUID(), "operator", NOW);
        transfer.grantConsent(TransferParty.BUYER, "2026-12", NOW);
        transfer.grantConsent(TransferParty.SELLER, "2026-12", NOW);
        when(transfers.findForUpdate(transfer.getId())).thenReturn(Optional.of(transfer));
        when(feeCharges.listByTransfer(transfer.getId())).thenReturn(shares);
    }

    private void toFees() {
        transfer.sendForReview(1, "notary", NOW);
        transfer.partiesAccepted("motoria", NOW);
    }

    private TransferFeeCharge share(BigDecimal amount) {
        TransferFeeCharge share = TransferFeeCharge.open(transfer.getId(), TransferParty.BUYER, amount, "CRC");
        share.linkCharge(UUID.randomUUID());
        shares.add(share);
        when(feeCharges.findByIdOptional(share.getId())).thenReturn(Optional.of(share));
        return share;
    }

    @Test
    void theExactShareOfAnOpenFileIsPaidUnderTheLockOfTheFileAndTheShare() {
        toFees();
        TransferFeeCharge share = share(new BigDecimal("927575"));

        assertTrue(service.onPaid(share.getId(), share.getChargeId()));

        assertEquals(TransferFeeCharge.PAID, share.getStatus());
        assertEquals(TransferStatus.FEES_PENDING, transfer.getStatus());
        assertTrue(transfer.getFeesPaidAt() != null, "the only payer paid everything");
        InOrder order = inOrder(transfers, feeCharges);
        order.verify(transfers).findForUpdate(transfer.getId());
        order.verify(feeCharges).lockForUpdate(share);
    }

    @Test
    void aSecondPaymentOfTheSameShareIsRefused() {
        toFees();
        TransferFeeCharge share = share(new BigDecimal("927575"));
        assertTrue(service.onPaid(share.getId(), share.getChargeId()));

        assertFalse(service.onPaid(share.getId(), share.getChargeId()), "the payment module refunds it");
        assertEquals(TransferFeeCharge.PAID, share.getStatus());
    }

    @Test
    void aShareWhoseAmountIsNoLongerTheCurrentOneIsRefusedAndClosed() {
        toFees();
        TransferFeeCharge share = share(new BigDecimal("900000"));

        assertFalse(service.onPaid(share.getId(), share.getChargeId()));
        assertEquals(TransferFeeCharge.CLOSED, share.getStatus());
        assertNull(transfer.getFeesPaidAt());
    }

    @Test
    void aPaymentForAFileThatIsNotWaitingForTheExpensesIsRefused() {
        transfer.sendForReview(1, "notary", NOW);
        TransferFeeCharge share = share(new BigDecimal("927575"));

        assertFalse(service.onPaid(share.getId(), share.getChargeId()));
        assertEquals(TransferFeeCharge.CLOSED, share.getStatus());
        assertFalse(service.onPaid(share.getId(), UUID.randomUUID()));
    }

    @Test
    void cancellingBeforeTheDraftGivesEverythingBackAndClosesOpenCheckouts() {
        TransferFeeCharge paid = share(new BigDecimal("927575"));
        paid.paid(NOW);
        TransferFeeCharge open = share(new BigDecimal("927575"));

        service.refundOnCancel(transfer, "buyer", "BUYER");

        verify(chargePort).refundPaid(eq(paid.getChargeId()), anyString());
        assertEquals(TransferFeeCharge.REFUNDED, paid.getStatus());
        assertEquals(TransferFeeCharge.CLOSED, open.getStatus());
        verify(chargePort).closePending(open.getChargeId());
    }

    @Test
    void cancellingAfterTheDraftHoldsTheNotaryFeesAndGivesTheRestBack() {
        toFees();
        TransferFeeCharge paid = share(new BigDecimal("927575"));
        paid.paid(NOW);

        service.refundOnCancel(transfer, "buyer", "BUYER");

        assertEquals(TransferFeeCharge.HELD, paid.getStatus());
        assertEquals(new BigDecimal("282500.00"), paid.getRetainedAmount(), "fees and their VAT");
        verify(chargePort).refundPaid(eq(paid.getChargeId()), eq(new BigDecimal("645075.00")), anyString());
        verify(chargePort, never()).refundPaid(eq(paid.getChargeId()), anyString());

        assertThrows(ai.motoria.common.exception.InvalidRequestException.class,
                () -> heldDecision(paid, false, " "));
        TransferFeeCharge decided = heldDecision(paid, false, "La notaría no llegó a preparar la escritura");
        assertEquals(TransferFeeCharge.REFUNDED, decided.getStatus());
        verify(chargePort).refundPaid(eq(paid.getChargeId()), eq(new BigDecimal("282500.00")), anyString());
        InvalidStateException again = assertThrows(InvalidStateException.class,
                () -> heldDecision(paid, true, "Otra vez"));
        assertEquals(TransferErrorCodes.CASE_FEES_NOT_HELD, again.getCode());
    }

    @Test
    void heldFeesCanGoToTheNotaryWithoutMovingMoney() {
        toFees();
        TransferFeeCharge paid = share(new BigDecimal("927575"));
        paid.paid(NOW);
        service.refundOnCancel(transfer, "buyer", "BUYER");

        TransferFeeCharge decided = heldDecision(paid, true, "La escritura estaba lista para firmar");

        assertEquals(TransferFeeCharge.RETAINED, decided.getStatus());
        verify(chargePort, never()).refundPaid(eq(paid.getChargeId()), eq(new BigDecimal("282500.00")), anyString());
    }

    @Test
    void theRetainedPartIsTheNotaryShareOfWhatEachPartyPaid() {
        assertEquals(new BigDecimal("141250.00"), CaseFeesService.retainedOf(new BigDecimal("463787.50"), QUOTE));
        assertEquals(new BigDecimal("1000"), CaseFeesService.retainedOf(new BigDecimal("1000"), null),
                "without a quote the backoffice decides all of it");
    }

    private TransferFeeCharge heldDecision(TransferFeeCharge share, boolean toNotary, String note) {
        when(feeCharges.findForUpdate(share.getId())).thenReturn(Optional.of(share));
        return service.decideHeld(transfer, share.getId(), toNotary, note, "bo");
    }
}
