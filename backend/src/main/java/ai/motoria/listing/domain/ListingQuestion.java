package ai.motoria.listing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * A public question about a listing and the seller's answer. Anyone signed in asks; only the seller answers; both are
 * public once they pass the automatic moderation ({@link QuestionModeration}). A held text waits for the backoffice,
 * which publishes or removes it; the seller may hide an offensive question; anyone signed in may report one.
 */
@Entity
@Table(name = "listing_question", schema = "listing")
public class ListingQuestion {

    /** State of the question (the answer has its own flag). */
    public enum Status {
        /** Visible to everyone. */
        PUBLISHED,
        /** Held by the automatic moderation, waiting for the backoffice. */
        HELD,
        /** Hidden by the seller (offensive or out of place); the backoffice can still see it. */
        HIDDEN,
        /** Removed by the backoffice. */
        REMOVED
    }

    public static final int MAX_QUESTION = 500;
    public static final int MAX_ANSWER = 1000;

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Column(name = "asker_id", nullable = false)
    private UUID askerId;

    @Column(name = "question", nullable = false, length = MAX_QUESTION)
    private String question;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private Status status;

    @Column(name = "hold_reasons", length = 100)
    private String holdReasons;

    @Column(name = "answer", length = MAX_ANSWER)
    private String answer;

    @Column(name = "answered_at")
    private Instant answeredAt;

    /** The answer is held by the moderation and not public yet. */
    @Column(name = "answer_held", nullable = false)
    private boolean answerHeld;

    @Column(name = "answer_hold_reasons", length = 100)
    private String answerHoldReasons;

    @Column(name = "report_count", nullable = false)
    private int reportCount;

    @Column(name = "last_report_reason", length = 200)
    private String lastReportReason;

    @Column(name = "reported_at")
    private Instant reportedAt;

    @Column(name = "reviewed_by", length = 255)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected ListingQuestion() {
    }

    public static ListingQuestion ask(UUID listingId, UUID sellerId, UUID askerId, String text, Instant now) {
        ListingQuestion question = new ListingQuestion();
        question.id = UUID.randomUUID();
        question.listingId = Objects.requireNonNull(listingId);
        question.sellerId = Objects.requireNonNull(sellerId);
        question.askerId = Objects.requireNonNull(askerId);
        question.question = clean(text);
        List<QuestionModeration.Reason> reasons = QuestionModeration.check(question.question);
        question.status = reasons.isEmpty() ? Status.PUBLISHED : Status.HELD;
        question.holdReasons = join(reasons);
        question.createdAt = now;
        question.updatedAt = now;
        return question;
    }

    /** The seller answers once; a held answer waits for the backoffice. */
    public void answer(String text, Instant now) {
        if (answer != null) {
            throw new IllegalStateException("The question was already answered");
        }
        if (status == Status.REMOVED) {
            throw new IllegalStateException("The question was removed");
        }
        this.answer = clean(text);
        List<QuestionModeration.Reason> reasons = QuestionModeration.check(answer);
        this.answerHeld = !reasons.isEmpty();
        this.answerHoldReasons = join(reasons);
        this.answeredAt = now;
        this.updatedAt = now;
    }

    public void hideBySeller(Instant now) {
        if (status == Status.PUBLISHED || status == Status.HELD) {
            this.status = Status.HIDDEN;
            this.updatedAt = now;
        }
    }

    public void showBySeller(Instant now) {
        if (status == Status.HIDDEN) {
            this.status = holdReasons == null ? Status.PUBLISHED : Status.HELD;
            this.updatedAt = now;
        }
    }

    public void report(String reason, Instant now) {
        this.reportCount++;
        this.lastReportReason = reason == null || reason.isBlank() ? null : clean(reason, 200);
        this.reportedAt = now;
        this.updatedAt = now;
    }

    /** Backoffice: publishes what was held (question and answer) and clears the reports. */
    public void approve(String reviewer, Instant now) {
        if (status == Status.HELD || status == Status.REMOVED) {
            this.status = Status.PUBLISHED;
        }
        this.holdReasons = null;
        this.answerHeld = false;
        this.answerHoldReasons = null;
        this.reportCount = 0;
        this.reportedAt = null;
        this.lastReportReason = null;
        reviewed(reviewer, now);
    }

    /** Backoffice: removes the question (and its answer) from the listing. */
    public void remove(String reviewer, Instant now) {
        this.status = Status.REMOVED;
        reviewed(reviewer, now);
    }

    /** Backoffice: removes only the held or reported answer, so the seller can answer again. */
    public void removeAnswer(String reviewer, Instant now) {
        this.answer = null;
        this.answeredAt = null;
        this.answerHeld = false;
        this.answerHoldReasons = null;
        reviewed(reviewer, now);
    }

    private void reviewed(String reviewer, Instant now) {
        this.reviewedBy = reviewer;
        this.reviewedAt = now;
        this.updatedAt = now;
    }

    public boolean isPublic() {
        return status == Status.PUBLISHED;
    }

    public boolean hasPublicAnswer() {
        return answer != null && !answerHeld;
    }

    public boolean needsReview() {
        return status == Status.HELD || answerHeld || (reportCount > 0 && status != Status.REMOVED);
    }

    static String clean(String text) {
        return clean(text, Integer.MAX_VALUE);
    }

    static String clean(String text, int max) {
        String value = text == null ? "" : text.replaceAll("[\\p{Cntrl}&&[^\\n]]", " ").replaceAll("[ \\t]+", " ")
                .replaceAll("\\n{3,}", "\n\n").strip();
        return value.length() > max ? value.substring(0, max) : value;
    }

    static String join(List<QuestionModeration.Reason> reasons) {
        return reasons.isEmpty() ? null : reasons.stream().map(Enum::name).collect(Collectors.joining(","));
    }

    public List<String> holdReasons() {
        return split(holdReasons);
    }

    public List<String> answerHoldReasons() {
        return split(answerHoldReasons);
    }

    private static List<String> split(String value) {
        return value == null || value.isBlank() ? List.of() : List.of(value.split(","));
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public UUID getAskerId() {
        return askerId;
    }

    public String getQuestion() {
        return question;
    }

    public Status getStatus() {
        return status;
    }

    public String getAnswer() {
        return answer;
    }

    public Instant getAnsweredAt() {
        return answeredAt;
    }

    public boolean isAnswerHeld() {
        return answerHeld;
    }

    public int getReportCount() {
        return reportCount;
    }

    public String getLastReportReason() {
        return lastReportReason;
    }

    public Instant getReportedAt() {
        return reportedAt;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
