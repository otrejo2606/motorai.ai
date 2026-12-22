package ai.motoria.listing.dto;

import ai.motoria.listing.domain.ListingQuestion;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Requests and responses of the public questions of a listing. */
public final class ListingQuestionViews {

    private ListingQuestionViews() {
    }

    public record AskRequest(@NotBlank @Size(min = 3, max = ListingQuestion.MAX_QUESTION) String text) {
    }

    public record AnswerRequest(@NotBlank @Size(min = 1, max = ListingQuestion.MAX_ANSWER) String text) {
    }

    public record ReportRequest(@Size(max = 200) String reason) {
    }

    /**
     * A question as the caller may see it. The asker is never named. {@code status} and the hold reasons are only for
     * the seller and for the asker of a held question; {@code answer} is null while it is held (except for the seller).
     *
     * @param mine        the caller asked it
     * @param canAnswer   the caller is the seller and it has no answer yet
     * @param canHide     the caller is the seller
     */
    public record Question(UUID id, String question, Instant askedAt, String answer, Instant answeredAt,
                           String status, List<String> holdReasons, boolean answerHeld, List<String> answerHoldReasons,
                           boolean mine, boolean canAnswer, boolean canHide) {
    }

    /** Questions of a listing for the caller, with the daily limit so the portal can say it. */
    public record Page(List<Question> items, int page, int size, long total, int dailyLimit) {
    }

    /** A row of the backoffice queue: held or reported, with the listing so the analyst can open it. */
    public record ReviewItem(UUID id, UUID listingId, String listingTitle, String question, String status,
                             List<String> holdReasons, String answer, boolean answerHeld,
                             List<String> answerHoldReasons, int reportCount, String lastReportReason,
                             Instant reportedAt, Instant askedAt, Instant answeredAt) {
    }
}
