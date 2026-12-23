package ai.motoria.notary.domain;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.QuotaExceededException;
import ai.motoria.notary.NotaryFixtures;
import ai.motoria.notary.exception.TransferErrorCodes;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The transfer a notary opens for a vehicle that was not sold through Motoria, and the invitation of its parties
 * (add-tramite-notarial-externo).
 */
class ExternalTransferTest {

    private static final Instant NOW = Instant.parse("2026-12-01T15:00:00Z");
    private static final String CONSENT = "2026-12";

    private final UUID notary = UUID.randomUUID();
    private final UUID seller = UUID.randomUUID();
    private final UUID buyer = UUID.randomUUID();

    private TransferRequest external() {
        return TransferRequest.external(new TransferRequest.ExternalVehicle("DEM471", "Toyota", "Corolla", 2018), "CR",
                new BigDecimal("9800000"), "CRC", TransferCostPayer.SPLIT, UUID.randomUUID(), notary, NOW);
    }

    private TransferPartyInvite invite(Instant sentAt) {
        return TransferPartyInvite.invite(UUID.randomUUID(), TransferParty.SELLER, new TransferPartyInvite.Person(
                "Persona Vendedora", "NATIONAL_ID", NotaryFixtures.protectedId(), "vende@ejemplo.test", null),
                "a".repeat(64), sentAt, Duration.ofDays(14));
    }

    @Test
    void anExternalFileStartsAssignedToItsNotaryWithoutPartiesNorListing() {
        TransferRequest transfer = external();

        assertTrue(transfer.isExternal());
        assertEquals(TransferStatus.NOTARY_ASSIGNED, transfer.getStatus());
        assertTrue(transfer.isAssignedTo(notary));
        assertNull(transfer.getListingId());
        assertNull(transfer.getRequestedByParty());
        assertFalse(transfer.partiesLinked());
        assertNull(transfer.partyOf(seller));
        assertEquals(TransferCostPayer.SPLIT, transfer.getCostPayer());
        assertEquals(CaseStage.FILE, transfer.stage());
    }

    @Test
    void aDeclaredPriceMustBePositive() {
        assertThrows(InvalidRequestException.class, () -> TransferRequest.external(
                new TransferRequest.ExternalVehicle("DEM471", "Toyota", "Corolla", 2018), "CR", BigDecimal.ZERO, "CRC",
                TransferCostPayer.BUYER, UUID.randomUUID(), notary, NOW));
    }

    @Test
    void theDraftGoesToThePartiesOnlyOnceBothEnteredTheFile() {
        TransferRequest transfer = external();
        transfer.startDrafting(notary.toString(), NOW);
        assertEquals(TransferStatus.DRAFTING, transfer.getStatus());

        assertEquals(TransferErrorCodes.CASE_PARTIES_NOT_LINKED, assertThrows(InvalidStateException.class,
                () -> transfer.sendForReview(1, notary.toString(), NOW)).getCode());
        transfer.linkParty(TransferParty.SELLER, seller);
        assertThrows(InvalidStateException.class, () -> transfer.sendForReview(1, notary.toString(), NOW));
        assertEquals(TransferStatus.DRAFTING, transfer.getStatus());

        transfer.linkParty(TransferParty.BUYER, buyer);
        transfer.sendForReview(1, notary.toString(), NOW);
        assertEquals(TransferStatus.PARTIES_REVIEW, transfer.getStatus());
        assertEquals(TransferParty.SELLER, transfer.partyOf(seller));
        assertEquals(TransferParty.BUYER, transfer.partyOf(buyer));
    }

    @Test
    void aPlaceIsTakenOnceAndNeverByTheNotaryNorByTheOtherParty() {
        TransferRequest transfer = external();
        transfer.linkParty(TransferParty.SELLER, seller);

        for (UUID refused : new UUID[]{seller, notary}) {
            assertEquals(TransferErrorCodes.TRANSFER_INVITE_NOT_USABLE, assertThrows(InvalidStateException.class,
                    () -> transfer.linkParty(TransferParty.BUYER, refused)).getCode());
        }
        assertThrows(InvalidStateException.class, () -> transfer.linkParty(TransferParty.SELLER, buyer));
        assertEquals(seller, transfer.getSellerId());
        assertNull(transfer.getBuyerId());
    }

    @Test
    void aTransferBornFromAListingHasNoPlacesToTake() {
        TransferRequest listing = TransferRequest.request(new TransferRequest.Sale("CR", UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), seller, buyer, TransferCostPayer.BUYER, null, null),
                TransferParty.BUYER, buyer.toString(), NOW);

        assertFalse(listing.isExternal());
        assertEquals(TransferOrigin.LISTING, listing.getOrigin());
        assertTrue(listing.partiesLinked());
        assertThrows(InvalidStateException.class, () -> listing.linkParty(TransferParty.SELLER, UUID.randomUUID()));
    }

    @Test
    void motoriaCannotPutAnotherNotaryInAnExternalFile() {
        TransferRequest transfer = external();

        assertEquals(TransferErrorCodes.TRANSFER_EXTERNAL_NOT_REASSIGNABLE, assertThrows(InvalidStateException.class,
                () -> transfer.assignNotary(UUID.randomUUID(), UUID.randomUUID(), "operator", NOW)).getCode());
        assertTrue(transfer.isAssignedTo(notary));
    }

    @Test
    void aCancelledFileTakesNoParty() {
        TransferRequest transfer = external();
        transfer.cancel("Desistieron", true, notary.toString(), NOW);

        assertThrows(InvalidStateException.class, () -> transfer.linkParty(TransferParty.SELLER, seller));
    }

    @Test
    void anInvitationLinksOneAccountOnceWithTheConsentItAccepted() {
        TransferPartyInvite invite = invite(NOW);
        assertEquals(TransferPartyInvite.PENDING, invite.state(NOW));

        invite.link(seller, CONSENT, NOW.plusSeconds(60));

        assertEquals(TransferPartyInvite.LINKED, invite.state(NOW.plus(Duration.ofDays(30))));
        assertEquals(seller, invite.getLinkedUserId());
        assertEquals(CONSENT, invite.getConsentVersion());
        assertEquals(TransferErrorCodes.TRANSFER_INVITE_USED, assertThrows(InvalidStateException.class,
                () -> invite.link(buyer, CONSENT, NOW.plusSeconds(120))).getCode());
        assertEquals(seller, invite.getLinkedUserId());
    }

    @Test
    void anInvitationExpires() {
        TransferPartyInvite invite = invite(NOW);
        Instant later = NOW.plus(Duration.ofDays(14));

        assertTrue(invite.isExpired(later));
        assertEquals(TransferPartyInvite.EXPIRED, invite.state(later));
        assertEquals(TransferErrorCodes.TRANSFER_INVITE_EXPIRED, assertThrows(InvalidStateException.class,
                () -> invite.link(seller, CONSENT, later)).getCode());
        assertFalse(invite.isLinked());
    }

    @Test
    void aNewLinkReplacesTheHashRenewsTheExpiryAndIsLimited() {
        TransferPartyInvite invite = invite(NOW.minus(Duration.ofDays(20)));
        assertTrue(invite.isExpired(NOW));

        invite.resend("b".repeat(64), null, "+50688882222", NOW, Duration.ofDays(14), 2);

        assertEquals("b".repeat(64), invite.getTokenHash());
        assertEquals("vende@ejemplo.test", invite.getEmail());
        assertEquals("+50688882222", invite.getPhone());
        assertFalse(invite.isExpired(NOW));
        assertEquals(2, invite.getSends());
        assertEquals(TransferErrorCodes.TRANSFER_INVITE_SEND_LIMIT, assertThrows(QuotaExceededException.class,
                () -> invite.resend("c".repeat(64), null, null, NOW, Duration.ofDays(14), 2)).getCode());
        assertEquals("b".repeat(64), invite.getTokenHash());
    }
}
