package ai.motoria.notary.service;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Retention of the notarial files (add-modulo-notarios D10, Ley 8968): a registered file is kept
 * {@code motoria.notary.case.retention-years} after the registration and then its working data (drafts, codes,
 * acceptances, documents links, checks and log) is deleted; the transfer row keeps only the deed and registry numbers.
 * The deed itself lives in the notary's protocol, not in Motoria. Daily, off in the test profile.
 */
@ApplicationScoped
public class CaseRetentionJob {

    private static final List<String> TABLES = List.of("notary.draft_otp", "notary.draft_acceptance",
            "notary.draft_change_request", "notary.transfer_fee_charge", "notary.transfer_check",
            "notary.transfer_document", "notary.case_event", "notary.deed_draft", "notary.transfer_party_invite");

    @Inject
    EntityManager entityManager;

    @Inject
    NotaryCaseSettings settings;

    @Inject
    NotarySettings notarySettings;

    @Scheduled(cron = "0 30 3 * * ?", timeZone = "America/Costa_Rica", identity = "notary-case-retention")
    void run() {
        if (settings.retentionJobEnabled()) {
            purge(notarySettings.today());
        }
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public int purge(LocalDate today) {
        List<UUID> ids = entityManager.createNativeQuery("select id from notary.transfer_request "
                        + "where retention_until is not null and retention_until < :today")
                .setParameter("today", today).setMaxResults(200).getResultList();
        for (UUID id : ids) {
            for (String table : TABLES) {
                entityManager.createNativeQuery("delete from " + table + " where transfer_id = :id")
                        .setParameter("id", id).executeUpdate();
            }
            entityManager.createNativeQuery("update notary.transfer_request set retention_until = null where id = :id")
                    .setParameter("id", id).executeUpdate();
        }
        if (!ids.isEmpty()) {
            Log.infov("notary.case.retention purged={0}", ids.size());
        }
        return ids.size();
    }
}
