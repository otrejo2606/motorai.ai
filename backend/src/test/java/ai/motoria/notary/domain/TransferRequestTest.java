package ai.motoria.notary.domain;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.notary.exception.TransferErrorCodes;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Transfer by an allied notary (add-citas-y-compraventa, design D7 to D9): states, consents for the current text
 * version and the payer copied from the listing.
 */
class TransferRequestTest {

    private static final Instant NOW = Instant.parse("2026-12-02T15:00:00Z");
    private static final String VERSION = "2026-12";
    private static final String NEW_VERSION = "2027-03";
    private final UUID buyerId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();
    private final UUID notaryUser = UUID.randomUUID();

    @Test
    void aRequestShouldCopyThePayerAndPriceOfTheListing() {
        TransferRequest transfer = requested();

        assertEquals(TransferStatus.REQUESTED, transfer.getStatus());
        assertEquals(TransferCostPayer.SPLIT, transfer.getCostPayer());
        assertEquals(new BigDecimal("12500000.00"), transfer.getListingPrice());
        assertEquals(TransferParty.BUYER, transfer.getRequestedByParty());
        assertEquals(TransferParty.SELLER, transfer.partyOf(sellerId));
        assertNull(transfer.partyOf(UUID.randomUUID()));
        assertFalse(transfer.isAssignedTo(notaryUser));
    }

    @Test
    void theGenericMoveOnlyMarksDocumentsPending() {
        TransferRequest transfer = assigned();
        transfer.grantConsent(TransferParty.BUYER, VERSION, NOW);
        transfer.grantConsent(TransferParty.SELLER, VERSION, NOW);

        transfer.advance(TransferStatus.DOCUMENTS_PENDING, null, "Traer cedula y RTV", VERSION, "notary", NOW);
        assertEquals("Traer cedula y RTV", transfer.getStatusNote());
        assertEquals(TransferStatus.DOCUMENTS_PENDING, transfer.getStatus());
        assertTrue(transfer.getStatus().notaryMoves().isEmpty());
    }

    @Test
    void theGenericMoveCannotSkipTheDraftTheAcceptanceThePaymentOrTheRegistry() {
        TransferRequest transfer = assigned();
        transfer.grantConsent(TransferParty.BUYER, VERSION, NOW);
        transfer.grantConsent(TransferParty.SELLER, VERSION, NOW);

        for (TransferStatus target : Set.of(TransferStatus.SCHEDULED, TransferStatus.SIGNED, TransferStatus.REGISTERED)) {
            InvalidStateException error = assertThrows(InvalidStateException.class,
                    () -> transfer.advance(target, NOW.plus(Duration.ofDays(3)), null, VERSION, "notary", NOW));
            assertEquals(TransferErrorCodes.TRANSFER_INVALID_TRANSITION, error.getCode());
        }
        assertEquals(Set.of(TransferStatus.DOCUMENTS_PENDING), TransferStatus.NOTARY_ASSIGNED.notaryMoves());
        assertTrue(TransferStatus.DOCUMENTS_PENDING.notaryMoves().isEmpty());
        assertTrue(TransferStatus.SCHEDULED.notaryMoves().isEmpty());
        assertTrue(TransferStatus.SIGNED.notaryMoves().isEmpty(), "registering needs the presentation to the Registry");

        TransferRequest signed = paid();
        signed.scheduleSigning(NOW.plus(Duration.ofDays(1)), null, VERSION, "notary", NOW);
        signed.markSigned("142", null, java.time.LocalDate.of(2026, 12, 3), "notary", NOW);
        assertThrows(InvalidStateException.class,
                () -> signed.advance(TransferStatus.REGISTERED, null, null, VERSION, "notary", NOW));
        assertThrows(InvalidStateException.class,
                () -> signed.markRegistered(java.time.LocalDate.of(2026, 12, 4), 10, "notary", NOW));
        assertEquals(TransferStatus.SIGNED, signed.getStatus());
    }

    @Test
    void schedulingShouldNeedAFutureDateAndBothConsents() {
        TransferRequest transfer = paid();

        InvalidRequestException missing = assertThrows(InvalidRequestException.class,
                () -> transfer.scheduleSigning(null, null, VERSION, "notary", NOW));
        assertEquals(TransferErrorCodes.TRANSFER_SCHEDULE_REQUIRED, missing.getCode());

        InvalidRequestException past = assertThrows(InvalidRequestException.class,
                () -> transfer.scheduleSigning(NOW.minusSeconds(60), null, VERSION, "notary", NOW));
        assertEquals(TransferErrorCodes.TRANSFER_SCHEDULE_IN_PAST, past.getCode());

        transfer.revokeConsent(TransferParty.SELLER, NOW);
        InvalidStateException consent = assertThrows(InvalidStateException.class,
                () -> transfer.scheduleSigning(NOW.plus(Duration.ofDays(1)), null, VERSION, "notary", NOW));
        assertEquals(TransferErrorCodes.TRANSFER_CONSENT_PENDING, consent.getCode());
        assertEquals(TransferStatus.FEES_PENDING, transfer.getStatus());
    }

    @Test
    void schedulingShouldNeedConsentsForTheCurrentTextVersion() {
        TransferRequest transfer = paid();

        InvalidStateException outdated = assertThrows(InvalidStateException.class,
                () -> transfer.scheduleSigning(NOW.plus(Duration.ofDays(1)), null, NEW_VERSION, "notary", NOW));
        assertEquals(TransferErrorCodes.TRANSFER_CONSENT_PENDING, outdated.getCode(),
                "consents given for an older text are not in force after the text changes");

        transfer.grantConsent(TransferParty.BUYER, NEW_VERSION, NOW);
        transfer.grantConsent(TransferParty.SELLER, NEW_VERSION, NOW);
        transfer.scheduleSigning(NOW.plus(Duration.ofDays(1)), null, NEW_VERSION, "notary", NOW);
        assertEquals(TransferStatus.SCHEDULED, transfer.getStatus());
    }

    @Test
    void aConsentShouldKeepItsVersionAndDateAndBeRevocable() {
        TransferRequest transfer = requested();
        assertFalse(transfer.hasConsent(TransferParty.BUYER, VERSION));

        transfer.grantConsent(TransferParty.BUYER, VERSION, NOW);
        assertTrue(transfer.hasConsent(TransferParty.BUYER, VERSION));
        assertFalse(transfer.hasConsent(TransferParty.SELLER, VERSION), "each party consents separately");
        assertFalse(transfer.hasConsent(TransferParty.BUYER, NEW_VERSION), "a consent covers only its own text");
        assertEquals(VERSION, transfer.getBuyerConsentVersion());
        assertEquals(NOW, transfer.getBuyerConsentAt());

        Instant later = NOW.plus(Duration.ofHours(1));
        transfer.revokeConsent(TransferParty.BUYER, later);
        assertFalse(transfer.hasConsent(TransferParty.BUYER, VERSION));
        assertEquals(later, transfer.getBuyerConsentRevokedAt());
        assertEquals(VERSION, transfer.getBuyerConsentVersion(), "the record of the consent is kept");
    }

    @Test
    void reassigningShouldGoBackToNotaryAssignedAndClearTheDate() {
        TransferRequest transfer = paid();
        transfer.scheduleSigning(NOW.plus(Duration.ofDays(2)), null, VERSION, "notary", NOW);
        UUID other = UUID.randomUUID();

        transfer.assignNotary(UUID.randomUUID(), other, "operator", NOW);

        assertEquals(TransferStatus.NOTARY_ASSIGNED, transfer.getStatus());
        assertNull(transfer.getScheduledAt());
        assertTrue(transfer.isAssignedTo(other));
        assertFalse(transfer.isAssignedTo(notaryUser));
    }

    @Test
    void cancellingShouldOnlyHappenBeforeTheSignatureAndMotoriaNeedsAReason() {
        TransferRequest byParty = requested();
        byParty.cancel(null, false, "buyer", NOW);
        assertEquals(TransferStatus.CANCELLED, byParty.getStatus());
        assertThrows(InvalidStateException.class, () -> byParty.assignNotary(UUID.randomUUID(), notaryUser,
                "operator", NOW));

        TransferRequest byMotoria = requested();
        InvalidRequestException reason = assertThrows(InvalidRequestException.class,
                () -> byMotoria.cancel(" ", true, "operator", NOW));
        assertEquals(TransferErrorCodes.TRANSFER_REASON_REQUIRED, reason.getCode());

        TransferRequest signed = paid();
        signed.scheduleSigning(NOW.plus(Duration.ofDays(1)), null, VERSION, "notary", NOW);
        signed.markSigned("142", null, java.time.LocalDate.of(2026, 12, 3), "notary", NOW);
        InvalidStateException late = assertThrows(InvalidStateException.class,
                () -> signed.cancel("Cambio de opinion", false, "buyer", NOW));
        assertEquals(TransferErrorCodes.TRANSFER_INVALID_TRANSITION, late.getCode());
    }

    private TransferRequest requested() {
        return TransferRequest.request(new TransferRequest.Sale("CR", UUID.randomUUID(), UUID.randomUUID(),
                        UUID.randomUUID(), sellerId, buyerId, TransferCostPayer.SPLIT, new BigDecimal("12500000.00"),
                        "CRC"),
                TransferParty.BUYER, buyerId.toString(), NOW);
    }

    /** Draft accepted by both parties and expenses paid: ready to schedule the signing. */
    private TransferRequest paid() {
        TransferRequest transfer = assigned();
        transfer.grantConsent(TransferParty.BUYER, VERSION, NOW);
        transfer.grantConsent(TransferParty.SELLER, VERSION, NOW);
        transfer.sendForReview(1, "notary", NOW);
        transfer.partiesAccepted("motoria", NOW);
        transfer.feesSettled("ONLINE", null, NOW);
        return transfer;
    }

    private TransferRequest assigned() {
        TransferRequest transfer = requested();
        transfer.assignNotary(UUID.randomUUID(), notaryUser, "operator", NOW);
        return transfer;
    }
}
