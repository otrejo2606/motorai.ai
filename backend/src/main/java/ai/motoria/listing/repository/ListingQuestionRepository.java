package ai.motoria.listing.repository;

import ai.motoria.listing.domain.ListingQuestion;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class ListingQuestionRepository implements PanacheRepositoryBase<ListingQuestion, UUID> {

    /** What everyone sees: published questions of the listing, newest first. */
    public PanacheQuery<ListingQuestion> published(UUID listingId) {
        return find("listingId = ?1 and status = ?2", Sort.descending("createdAt"), listingId,
                ListingQuestion.Status.PUBLISHED);
    }

    /** The seller's view: everything but what the backoffice removed. */
    public PanacheQuery<ListingQuestion> forSeller(UUID listingId) {
        return find("listingId = ?1 and status <> ?2", Sort.descending("createdAt"), listingId,
                ListingQuestion.Status.REMOVED);
    }

    /** Questions of the asker on the listing that are not public yet (held), so they see them «in review». */
    public List<ListingQuestion> heldOf(UUID listingId, UUID askerId) {
        return list("listingId = ?1 and askerId = ?2 and status = ?3", Sort.descending("createdAt"), listingId,
                askerId, ListingQuestion.Status.HELD);
    }

    /**
     * Records the report of a user on a question once: true the first time, false when that user already reported it
     * (primary key (question_id, user_id), V103).
     */
    public boolean recordReport(UUID questionId, UUID userId, Instant now) {
        return getEntityManager().createNativeQuery("INSERT INTO listing.listing_question_report "
                        + "(question_id, user_id, reported_at) VALUES (?1, ?2, ?3) ON CONFLICT DO NOTHING")
                .setParameter(1, questionId)
                .setParameter(2, userId)
                .setParameter(3, now)
                .executeUpdate() == 1;
    }

    public long countAskedSince(UUID askerId, Instant since) {
        return count("askerId = ?1 and createdAt >= ?2", askerId, since);
    }

    /** Backoffice queue: held questions or answers and reported questions, oldest first. */
    public PanacheQuery<ListingQuestion> toReview() {
        return find("status = ?1 or answerHeld = true or (reportCount > 0 and status <> ?2)",
                Sort.ascending("createdAt"), ListingQuestion.Status.HELD, ListingQuestion.Status.REMOVED);
    }

    public static Page page(int page, int size) {
        return Page.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50));
    }
}
