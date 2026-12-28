package ai.motoria.postgres;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.notary.domain.AlertFilter;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.NotaryStatus;
import ai.motoria.notary.domain.ProtectedIdNumber;
import ai.motoria.notary.domain.TransferOrigin;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferPartyInvite;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import ai.motoria.notary.repository.TransferPartyInviteRepository;
import ai.motoria.notary.repository.TransferRequestRepository;
import ai.motoria.notary.service.CaseRetentionJob;
import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The notary module against the real PostgreSQL (add-inscripcion-notarios task 3.7 and add-tramite-notarial-externo):
 * the queue of the backoffice with its alert filters, the jsonb lists read through the entity, the partial unique
 * indexes of the bar card and the DNN code (V12), and what V124 adds: the origin of a transfer with its CHECK of
 * coherence, the parties that are linked later, the invitations with their hashed token and the queries of the
 * external files. Every test runs in a transaction that is rolled back; a test that provokes a constraint error does
 * it as its last statement (PostgreSQL aborts the transaction on the first error).
 */
@QuarkusTest
@TestProfile(PostgresIt.Profile.class)
@Tag(PostgresIt.TAG)
class NotaryPostgresTest {

    private static final LocalDate TODAY = LocalDate.now();

    @Inject
    EntityManager entityManager;

    @Inject
    NotaryApplicationRepository applicationRepository;

    @Inject
    TransferRequestRepository transferRepository;

    @Inject
    TransferPartyInviteRepository inviteRepository;

    @Inject
    CaseRetentionJob retentionJob;

    // ---------- add-inscripcion-notarios (V12): queue, jsonb and partial unique indexes ----------

    @Test
    @TestTransaction
    void theQueueOfTheBackofficeFiltersByStatusAndByExpiryAlert() {
        UUID inForce = notary("ACTIVE", TODAY.plusDays(300));
        UUID soon = notary("ACTIVE", TODAY.plusDays(10));
        UUID lapsed = notary("ACTIVE", TODAY.minusDays(3));
        UUID suspended = notary("SUSPENDED", TODAY.plusDays(300));
        UUID draft = notary("DRAFT", TODAY.plusDays(300));
        Set<UUID> mine = Set.of(inForce, soon, lapsed, suspended, draft);
        LocalDate limit = TODAY.plusDays(30);

        assertEquals(Set.of(inForce, soon, lapsed), ids(applicationRepository.search(NotaryStatus.ACTIVE,
                AlertFilter.ANY, TODAY, limit).list(), mine));
        assertEquals(Set.of(inForce, soon, lapsed, suspended), ids(applicationRepository.search(null,
                AlertFilter.ANY, TODAY, limit).list(), mine), "drafts are private to the applicant");
        assertEquals(Set.of(lapsed), ids(applicationRepository.search(null, AlertFilter.EXPIRED, TODAY, limit).list(),
                mine));
        assertEquals(Set.of(soon), ids(applicationRepository.search(NotaryStatus.ACTIVE, AlertFilter.EXPIRING_SOON,
                TODAY, limit).list(), mine));
        assertEquals(Set.of(lapsed), ids(applicationRepository.listActiveLapsedNotMarked(TODAY), mine));
        assertTrue(applicationRepository.search(null, AlertFilter.EXPIRED, TODAY, limit).count() >= 1);
    }

    @Test
    @TestTransaction
    void theJsonbListsOfANotaryAreReadThroughTheEntity() {
        UUID id = notary("ACTIVE", TODAY.plusDays(300));
        UUID userId = (UUID) entityManager.createNativeQuery(
                "select user_id from notary.notary_application where id = :id").setParameter("id", id)
                .getSingleResult();
        entityManager.clear();

        NotaryApplication read = applicationRepository.findByUser(userId).orElseThrow();

        assertEquals(id, read.getId());
        assertEquals(NotaryStatus.ACTIVE, read.getStatus());
        assertEquals("CR", read.getCountryCode());
        assertNotNull(read.getOfficeName());
        // jsonb arrays (office hours, modalities, provinces) map without a cast error; the same notaries are the ones
        // the backoffice offers for a transfer.
        assertTrue(transferRepository.listActiveNotaries("CR").stream()
                .anyMatch(application -> application.getId().equals(id)));
        assertEquals(1L, ((Number) entityManager.createNativeQuery("select count(*) from notary.notary_application "
                        + "where id = :id and service_modalities @> cast('[\"OFFICE\"]' as jsonb) "
                        + "and jsonb_array_length(coverage_provinces) = 2").setParameter("id", id).getSingleResult())
                .longValue());
    }

    @Test
    @TestTransaction
    void aBarCardInUseIsSeenByTheRepositoryAndADraftDoesNotReserveIt() {
        String card = card();
        UUID active = notary("ACTIVE", TODAY.plusDays(300), card, code());
        UUID draft = notary("DRAFT", TODAY.plusDays(300), card, code());

        assertTrue(applicationRepository.barCardTakenByOther(card, draft));
        assertFalse(applicationRepository.barCardTakenByOther(card, active), "its own card");
        assertFalse(applicationRepository.barCardTakenByOther(card(), draft));
        assertFalse(applicationRepository.dnnCodeTakenByOther(code(), draft));
    }

    @Test
    @TestTransaction
    void twoApplicationsInCourseCannotShareABarCard() {
        String card = card();
        notary("ACTIVE", TODAY.plusDays(300), card, code());

        assertViolates("ux_notary_application_bar_card", () -> notary("PENDING", TODAY.plusDays(300), card, code()));
    }

    @Test
    @TestTransaction
    void twoApplicationsInCourseCannotShareADnnCode() {
        String code = code();
        notary("SUSPENDED", TODAY.plusDays(300), card(), code);

        assertViolates("ux_notary_application_dnn_code", () -> notary("ACTIVE", TODAY.plusDays(300), card(), code));
    }

    // ---------- add-tramite-notarial-externo (V124) ----------

    @Test
    @TestTransaction
    void anExternalFileIsStoredWithoutListingNorPartiesAndFoundByItsNotary() {
        UUID notaryUser = UUID.randomUUID();
        TransferRequest transfer = external(notaryUser, "IT" + plateSuffix());
        entityManager.clear();

        TransferRequest read = transferRepository.findById(transfer.getId());

        assertEquals(TransferOrigin.EXTERNAL, read.getOrigin());
        assertNull(read.getListingId());
        assertNull(read.getVehicleId());
        assertNull(read.getAppointmentId());
        assertNull(read.getSellerId());
        assertNull(read.getBuyerId());
        assertNull(read.getRequestedByParty());
        assertEquals(transfer.getExternalPlate(), read.getExternalPlate());
        assertEquals(2018, read.getExternalYear());
        assertEquals(0, new BigDecimal("9800000").compareTo(read.getListingPrice()));
        assertTrue(read.getCaseNumber().startsWith("TR-"));
        assertEquals(1, transferRepository.countOpenExternal(notaryUser, read.getExternalPlate()));
        assertEquals(1, transferRepository.countOpenExternal(notaryUser, null));
        assertEquals(0, transferRepository.countOpenExternal(UUID.randomUUID(), read.getExternalPlate()),
                "another notary has no such file");
        assertEquals(List.of(read.getId()), transferRepository.listByNotary(notaryUser, TransferStatus.OPEN, 50)
                .stream().map(TransferRequest::getId).toList());
        assertEquals(1, transferRepository.pageByNotary(notaryUser, 0, 20).count());
        assertEquals(0, transferRepository.pageByNotary(UUID.randomUUID(), 0, 20).count());
    }

    @Test
    @TestTransaction
    void theTrayOfTheBackofficeFiltersByOrigin() {
        UUID notaryUser = UUID.randomUUID();
        TransferRequest transfer = external(notaryUser, "IT" + plateSuffix());

        List<UUID> externals = transferRepository.pageByStatusesAndOrigin(TransferStatus.OPEN, TransferOrigin.EXTERNAL,
                0, 100).list().stream().map(TransferRequest::getId).toList();
        List<UUID> listings = transferRepository.pageByStatusesAndOrigin(TransferStatus.OPEN, TransferOrigin.LISTING,
                0, 100).list().stream().map(TransferRequest::getId).toList();

        assertTrue(externals.contains(transfer.getId()));
        assertFalse(listings.contains(transfer.getId()));
        assertTrue(transferRepository.pageByStatuses(TransferStatus.OPEN, 0, 100).count()
                >= transferRepository.pageByStatusesAndOrigin(TransferStatus.OPEN, TransferOrigin.EXTERNAL, 0, 100)
                .count());
        assertTrue(transferRepository.pageByStatusesAndOrigin(EnumSet.of(TransferStatus.REGISTERED),
                TransferOrigin.EXTERNAL, 0, 100).list().stream().noneMatch(found -> found.getId()
                .equals(transfer.getId())));
    }

    @Test
    @TestTransaction
    void anInvitationIsFoundByTheHashOfItsTokenAndLinksAnAccountOfTheFile() {
        UUID notaryUser = UUID.randomUUID();
        TransferRequest transfer = external(notaryUser, "IT" + plateSuffix());
        String sellerHash = hash('a');
        String buyerHash = hash('b');
        TransferPartyInvite seller = invite(transfer, TransferParty.SELLER, sellerHash);
        invite(transfer, TransferParty.BUYER, buyerHash);
        entityManager.flush();
        entityManager.clear();

        assertEquals(seller.getId(), inviteRepository.findByTokenHash(sellerHash).orElseThrow().getId());
        assertTrue(inviteRepository.findByTokenHash(hash('c')).isEmpty());
        assertEquals(List.of(TransferParty.BUYER, TransferParty.SELLER), inviteRepository
                .listByTransfer(transfer.getId()).stream().map(TransferPartyInvite::getParty).toList());
        assertEquals(buyerHash, inviteRepository.findByParty(transfer.getId(), TransferParty.BUYER).orElseThrow()
                .getTokenHash());

        // Linking: the row lock of the invitation, the party in the transfer and the consent, all in PostgreSQL.
        UUID sellerUser = UUID.randomUUID();
        TransferPartyInvite locked = inviteRepository.findByTokenHashForUpdate(sellerHash).orElseThrow();
        TransferRequest file = transferRepository.findForUpdate(transfer.getId()).orElseThrow();
        Instant now = Instant.now();
        file.linkParty(TransferParty.SELLER, sellerUser);
        file.grantConsent(TransferParty.SELLER, "2026-12", now);
        locked.link(sellerUser, "2026-12", now);
        entityManager.flush();
        entityManager.clear();

        TransferPartyInvite linked = inviteRepository.findByTokenHash(sellerHash).orElseThrow();
        assertEquals(sellerUser, linked.getLinkedUserId());
        assertEquals("2026-12", linked.getConsentVersion());
        assertTrue(linked.getIdNumberEncrypted().startsWith("v1:"));
        assertEquals(1, transferRepository.pageByParty(sellerUser, 0, 20).count(),
                "the linked party finds the file among their transfers");
        assertEquals(0, transferRepository.pageByParty(UUID.randomUUID(), 0, 20).count());
        assertEquals(TransferParty.SELLER, transferRepository.findById(transfer.getId()).partyOf(sellerUser));
    }

    @Test
    @TestTransaction
    void theRetentionAlsoDeletesTheInvitations() {
        TransferRequest transfer = external(UUID.randomUUID(), "IT" + plateSuffix());
        invite(transfer, TransferParty.SELLER, hash('d'));
        entityManager.flush();
        entityManager.createNativeQuery("update notary.transfer_request set retention_until = :day where id = :id")
                .setParameter("day", TODAY.minusDays(1)).setParameter("id", transfer.getId()).executeUpdate();
        entityManager.clear();

        assertTrue(retentionJob.purge(TODAY) >= 1);

        entityManager.clear();
        assertTrue(inviteRepository.listByTransfer(transfer.getId()).isEmpty());
        assertNull(transferRepository.findById(transfer.getId()).getRetentionUntil());
    }

    @Test
    @TestTransaction
    void anExternalFileCannotPointToAListing() {
        TransferRequest transfer = external(UUID.randomUUID(), "IT" + plateSuffix());

        assertViolates("transfer_request_origin_data_ck", () -> entityManager.createNativeQuery(
                        "update notary.transfer_request set listing_id = :listing where id = :id")
                .setParameter("listing", UUID.randomUUID()).setParameter("id", transfer.getId()).executeUpdate());
    }

    @Test
    @TestTransaction
    void aTransferOfAListingKeepsEverythingItNeeded() {
        UUID application = notary("ACTIVE", TODAY.plusDays(300));

        // origin defaults to LISTING: without listing, vehicle, appointment and both parties the row is refused.
        assertViolates("transfer_request_origin_data_ck", () -> entityManager.createNativeQuery(
                        "insert into notary.transfer_request (id, country_code, status, cost_payer, "
                                + "status_changed_at, status_changed_by, created_at, created_by, updated_at, "
                                + "updated_by) values (:id, 'CR', 'REQUESTED', 'BUYER', now(), 'it', now(), 'it', "
                                + "now(), 'it')")
                .setParameter("id", UUID.randomUUID()).executeUpdate());
        assertNotNull(application);
    }

    @Test
    @TestTransaction
    void anExternalFileDoesNotReachTheReviewWithoutBothParties() {
        TransferRequest transfer = external(UUID.randomUUID(), "IT" + plateSuffix());

        assertViolates("transfer_request_parties_linked_ck", () -> entityManager.createNativeQuery(
                        "update notary.transfer_request set status = 'PARTIES_REVIEW', seller_id = :seller "
                                + "where id = :id")
                .setParameter("seller", UUID.randomUUID()).setParameter("id", transfer.getId()).executeUpdate());
    }

    @Test
    @TestTransaction
    void aNotaryHasOneOpenExternalFilePerPlate() {
        UUID notaryUser = UUID.randomUUID();
        String plate = "IT" + plateSuffix();
        TransferRequest first = external(notaryUser, plate);
        // A cancelled one does not block opening another for the same plate.
        first.cancel("Error en los datos", true, notaryUser.toString(), Instant.now());
        entityManager.flush();
        external(notaryUser, plate);

        assertViolates("ux_transfer_request_external_open", () -> external(notaryUser, plate));
    }

    @Test
    @TestTransaction
    void twoInvitationsCannotShareAToken() {
        TransferRequest transfer = external(UUID.randomUUID(), "IT" + plateSuffix());
        String shared = hash('e');
        invite(transfer, TransferParty.SELLER, shared);
        entityManager.flush();

        assertViolates("ux_transfer_party_invite_token", () -> {
            invite(transfer, TransferParty.BUYER, shared);
            entityManager.flush();
        });
    }

    @Test
    @TestTransaction
    void aLinkedInvitationAlwaysCarriesTheConsentItAccepted() {
        TransferRequest transfer = external(UUID.randomUUID(), "IT" + plateSuffix());
        TransferPartyInvite invite = invite(transfer, TransferParty.SELLER, hash('f'));
        entityManager.flush();

        assertViolates("transfer_party_invite_linked_ck", () -> entityManager.createNativeQuery(
                        "update notary.transfer_party_invite set linked_user_id = :user, linked_at = now() "
                                + "where id = :id")
                .setParameter("user", UUID.randomUUID()).setParameter("id", invite.getId()).executeUpdate());
    }

    // ---------- Rows ----------

    private TransferRequest external(UUID notaryUser, String plate) {
        // One application per account (notary_application_user_key): a second file reuses it.
        UUID application = applicationRepository.findByUser(notaryUser).map(NotaryApplication::getId)
                .orElseGet(() -> notary("ACTIVE", TODAY.plusDays(300), card(), code(), notaryUser));
        TransferRequest transfer = TransferRequest.external(new TransferRequest.ExternalVehicle(plate, "Toyota",
                        "Corolla", 2018), "CR", new BigDecimal("9800000"), "CRC", TransferCostPayer.BUYER, application,
                notaryUser, Instant.now());
        transfer.numberCase(transferRepository.nextCaseNumber(TODAY.getYear()));
        transferRepository.persistAndFlush(transfer);
        return transfer;
    }

    private TransferPartyInvite invite(TransferRequest transfer, TransferParty party, String tokenHash) {
        TransferPartyInvite invite = TransferPartyInvite.invite(transfer.getId(), party,
                new TransferPartyInvite.Person("Persona de prueba", "NATIONAL_ID",
                        new ProtectedIdNumber("v1:cHJ1ZWJh", "0".repeat(64), "0567"), "persona@ejemplo.test", null),
                tokenHash, Instant.now(), Duration.ofDays(14));
        inviteRepository.persist(invite);
        return invite;
    }

    private UUID notary(String status, LocalDate earliestExpiry) {
        return notary(status, earliestExpiry, card(), code());
    }

    private UUID notary(String status, LocalDate earliestExpiry, String barCard, String dnnCode) {
        return notary(status, earliestExpiry, barCard, dnnCode, UUID.randomUUID());
    }

    /** A complete application, as the seed of the demo writes it (every NOT NULL column and CHECK of V12). */
    private UUID notary(String status, LocalDate earliestExpiry, String barCard, String dnnCode, UUID userId) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery("""
                        INSERT INTO notary.notary_application (id, user_id, country_code, status, full_name, id_type,
                            id_number_last4, professional_email, professional_phone, bar_card_number, bar_admission_date,
                            bar_standing_declared, bar_standing_certificate_date, bar_standing_valid_until,
                            dnn_notary_code, dnn_enabled_since, dnn_certificate_expires_on, dnn_no_suspension_declared,
                            office_name, office_province, office_canton, office_district, office_address, office_phone,
                            service_modalities, coverage_provinces, policy_insurer, policy_number, policy_amount,
                            policy_currency, policy_valid_from, policy_valid_until, data_consent_version, data_consent_at,
                            terms_version, terms_accepted_at, bar_verified_by, bar_verified_at, dnn_verified_by,
                            dnn_verified_at, policy_verified_by, policy_verified_at, earliest_expiry_on,
                            created_at, created_by, updated_at, updated_by)
                        VALUES (:id, :user, 'CR', :status, 'Notaria de prueba', 'NATIONAL_ID', '0000',
                            'notaria@ejemplo.test', '+50622220000', :card, DATE '2010-03-01', true, current_date - 30,
                            current_date + 335, :code, DATE '2011-01-15', current_date + 700, true, 'Notaria de prueba',
                            'SAN_JOSE', 'Montes de Oca', 'San Pedro', 'Direccion de prueba', '+50622220000',
                            '["OFFICE","MOTORIA_POINT"]', '["SAN_JOSE","HEREDIA"]', 'Aseguradora de prueba', 'POL-IT',
                            50000000, 'CRC', current_date - 60, current_date + 305, '2026-11', now(), '2026-11', now(),
                            'it', now(), 'it', now(), 'it', now(), :expiry, now(), 'it', now(), 'it')
                        """)
                .setParameter("id", id).setParameter("user", userId).setParameter("status", status)
                .setParameter("card", barCard).setParameter("code", dnnCode).setParameter("expiry", earliestExpiry)
                .executeUpdate();
        return id;
    }

    private static String card() {
        return "IT" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private static String code() {
        return "IT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private static String plateSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    }

    /** 64 hexadecimal characters, different per test run. */
    private static String hash(char mark) {
        return (mark + UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", ""))
                .substring(0, 64);
    }

    private static Set<UUID> ids(List<NotaryApplication> applications, Set<UUID> among) {
        return applications.stream().map(NotaryApplication::getId).filter(among::contains).collect(Collectors.toSet());
    }

    /** The statement is refused by the named constraint or index of the database. */
    private static void assertViolates(String constraint, Executable statement) {
        PersistenceException error = assertThrows(PersistenceException.class, statement);
        Throwable cause = error;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        assertTrue(String.valueOf(cause.getMessage()).contains(constraint),
                "expected " + constraint + " but got: " + cause.getMessage());
    }
}
