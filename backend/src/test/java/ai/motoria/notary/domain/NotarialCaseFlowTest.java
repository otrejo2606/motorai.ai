package ai.motoria.notary.domain;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.notary.exception.TransferErrorCodes;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The notarial file over the transfer (add-modulo-notarios): Expediente → Documentos → Borrador → Aceptación → Pago de
 * gastos → Firma → Presentación al Registro → Inscrito, keeping the states of add-citas-y-compraventa.
 */
class NotarialCaseFlowTest {

    private static final Instant NOW = Instant.parse("2026-12-22T15:00:00Z");
    private static final String VERSION = "2026-12";

    private TransferRequest assigned() {
        TransferRequest transfer = TransferRequest.request(new TransferRequest.Sale("CR", UUID.randomUUID(),
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                        TransferCostPayer.BUYER, new BigDecimal("18500000"), "CRC"),
                TransferParty.BUYER, "buyer", NOW);
        transfer.assignNotary(UUID.randomUUID(), UUID.randomUUID(), "operator", NOW);
        transfer.grantConsent(TransferParty.BUYER, VERSION, NOW);
        transfer.grantConsent(TransferParty.SELLER, VERSION, NOW);
        return transfer;
    }

    @Test
    void theWholeFileWalksTheEightStages() {
        TransferRequest transfer = assigned();
        assertEquals(CaseStage.FILE, transfer.stage());

        transfer.startDrafting("notary", NOW);
        assertEquals(CaseStage.DRAFT, transfer.stage());
        transfer.sendForReview(1, "notary", NOW);
        assertEquals(CaseStage.ACCEPTANCE, transfer.stage());
        assertEquals(1, transfer.getReviewVersion());
        transfer.sendForReview(2, "notary", NOW);
        assertEquals(2, transfer.getReviewVersion());
        transfer.partiesAccepted("motoria", NOW);
        assertEquals(CaseStage.FEES, transfer.stage());
        transfer.feesSettled("ONLINE", null, NOW);
        assertEquals(CaseStage.SIGNATURE, transfer.stage());
        transfer.scheduleSigning(NOW.plus(Duration.ofDays(7)), "Notaría, San José", VERSION, "notary", NOW);
        assertEquals(TransferStatus.SCHEDULED, transfer.getStatus());
        transfer.markSigned("142", "Tomo 12, folio 34", LocalDate.of(2026, 12, 29), "notary", NOW);
        assertEquals(CaseStage.REGISTRY, transfer.stage());
        transfer.presentToRegistry("2026-555-0001", LocalDate.of(2026, 12, 30), "notary", NOW);
        transfer.markDefective("Falta timbre", LocalDate.of(2027, 1, 4), "notary", NOW);
        assertEquals(TransferStatus.DEFECTIVE, transfer.getStatus());
        transfer.presentToRegistry("2026-555-0001", LocalDate.of(2027, 1, 5), "notary", NOW);
        transfer.markRegistered(LocalDate.of(2027, 1, 10), 10, "notary", NOW);

        assertEquals(CaseStage.REGISTERED, transfer.stage());
        assertEquals(LocalDate.of(2037, 1, 10), transfer.getRetentionUntil());
    }

    @Test
    void stepsCannotBeSkipped() {
        TransferRequest transfer = assigned();

        assertThrows(InvalidStateException.class, () -> transfer.partiesAccepted("x", NOW));
        assertThrows(InvalidStateException.class, () -> transfer.feesSettled("ONLINE", null, NOW));
        InvalidStateException schedule = assertThrows(InvalidStateException.class,
                () -> transfer.scheduleSigning(NOW.plus(Duration.ofDays(1)), null, VERSION, "notary", NOW));
        assertEquals(TransferErrorCodes.TRANSFER_FEES_PENDING, schedule.getCode());
        assertThrows(InvalidStateException.class,
                () -> transfer.markSigned("1", null, LocalDate.of(2026, 12, 29), "notary", NOW));
        assertThrows(InvalidStateException.class,
                () -> transfer.presentToRegistry("1", LocalDate.of(2026, 12, 29), "notary", NOW));
    }

    @Test
    void termsAndTheDraftLockOnceTheExpensesArePaid() {
        TransferRequest transfer = assigned();
        transfer.updateTerms(new BigDecimal("18000000"), new BigDecimal("16900000"), TransferCostPayer.SPLIT,
                new BigDecimal("250000"), "Cliente frecuente");
        assertEquals(new BigDecimal("18000000"), transfer.priceForDeed());
        assertThrows(InvalidRequestException.class, () -> transfer.updateTerms(null, null, null,
                new BigDecimal("1"), " "));
        transfer.sendForReview(1, "notary", NOW);
        transfer.partiesAccepted("motoria", NOW);
        transfer.feesSettled("OFFLINE", "Transferencia 123", NOW);

        InvalidStateException terms = assertThrows(InvalidStateException.class,
                () -> transfer.updateTerms(null, null, null, null, null));
        assertEquals(TransferErrorCodes.TRANSFER_FEES_ALREADY_PAID, terms.getCode());
        assertThrows(InvalidStateException.class, () -> transfer.startDrafting("notary", NOW));
    }

    @Test
    void theNewStatesBeforeTheSignatureCanStillBeCancelled() {
        TransferRequest transfer = assigned();
        transfer.sendForReview(1, "notary", NOW);

        transfer.cancel("Ya no", false, "buyer", NOW);

        assertEquals(TransferStatus.CANCELLED, transfer.getStatus());
        assertTrue(TransferStatus.BEFORE_SIGNATURE.contains(TransferStatus.FEES_PENDING));
    }

    @Test
    void signingNeedsTheDeedData() {
        TransferRequest transfer = assigned();
        transfer.sendForReview(1, "notary", NOW);
        transfer.partiesAccepted("motoria", NOW);
        transfer.feesSettled("ONLINE", null, NOW);
        transfer.scheduleSigning(NOW.plus(Duration.ofDays(2)), null, VERSION, "notary", NOW);

        InvalidRequestException missing = assertThrows(InvalidRequestException.class,
                () -> transfer.markSigned(" ", null, null, "notary", NOW));
        assertEquals(TransferErrorCodes.TRANSFER_DEED_DATA_REQUIRED, missing.getCode());
    }
}
