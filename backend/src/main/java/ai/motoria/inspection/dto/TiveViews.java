package ai.motoria.inspection.dto;

import ai.motoria.inspection.domain.TiveCardStatus;
import ai.motoria.inspection.domain.TiveCheckLevel;
import ai.motoria.inspection.domain.TiveData;
import ai.motoria.inspection.domain.TiveEffect;
import ai.motoria.inspection.domain.TiveOutcome;
import ai.motoria.inspection.domain.TivePolicy;
import ai.motoria.inspection.domain.TiveRating;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/** Requests and views of the TIVE card of DEKRA (add-lectura-tive-dekra). */
public final class TiveViews {

    private TiveViews() {
    }

    // ---------- Requests ----------

    /** @param contentBase64 the photo, PDF or text file in base64 (without the data: prefix) */
    public record CardInput(@Size(max = 200) String fileName, @NotBlank String contentBase64) {
    }

    /**
     * @param proposed     what the preview read from a photo (the AI is not asked twice); ignored for a PDF with text,
     *                     which the rules read again
     * @param inferenceId  the AI inference of the preview
     * @param previewToken the server's seal over that preview: only with it, the same file and the same values the
     *                     card counts as read by the AI; otherwise the values are the seller's (source MANUAL)
     */
    public record SubmitRequest(@NotNull @Valid CardInput card, TiveData proposed, UUID inferenceId,
                                @Size(max = 100) String previewToken) {
        public SubmitRequest(CardInput card, TiveData proposed) {
            this(card, proposed, null, null);
        }
    }

    public record DataRequest(@NotNull TiveData data) {
    }

    public record ConfirmRequest(@NotNull TiveData data, @Size(max = 500) String note) {
    }

    public record RejectRequest(@NotBlank @Size(max = 500) String note) {
    }

    // ---------- Views ----------

    public record CheckView(String code, TiveCheckLevel level, String message, List<String> params) {

        public static List<CheckView> of(List<TivePolicy.Check> checks) {
            return checks.stream().map(check -> new CheckView(check.code(), check.level(), check.message(),
                    check.params())).toList();
        }
    }

    public record DefectView(String code, String group, String description, TiveRating rating, TiveEffect effect) {
    }

    public record AssessmentView(TiveOutcome outcome, TiveRating worstRating, boolean requiresReinspection,
                                 LocalDate reinspectionDeadline, boolean suspendsSeal, boolean valid,
                                 boolean rtvCurrent, List<DefectView> defects) {

        public static AssessmentView of(TivePolicy.Assessment assessment) {
            return new AssessmentView(assessment.outcome(), assessment.worstRating(), assessment.requiresReinspection(),
                    assessment.reinspectionDeadline(), assessment.suspendsSeal(), assessment.valid(),
                    assessment.rtvCurrent(), assessment.defects().stream()
                    .map(defect -> new DefectView(defect.code(), defect.group(), defect.description(), defect.rating(),
                            defect.effect())).toList());
        }
    }

    /** What Motoria knows of the vehicle (registry, listing and its latest inspection), compared with the card. */
    public record Expected(String plate, String vin, String brand, String model, Integer modelYear, Integer declaredKm,
                           Integer inspectionKm) {
    }

    /**
     * Reading of a file before it is sent (nothing saved).
     *
     * @param source RULES (text of a PDF) or AI (photo or scanned PDF)
     */
    /** {@code inferenceId} and {@code previewToken}: to send back with the card when it was read by the AI. */
    public record Preview(String fileName, String contentType, int sizeBytes, String source, boolean aiUsed,
                          String aiError, TiveData data, List<CheckView> checks, TiveCheckLevel worstCheck,
                          AssessmentView assessment, UUID inferenceId, String previewToken) {
        public Preview(String fileName, String contentType, int sizeBytes, String source, boolean aiUsed,
                       String aiError, TiveData data, List<CheckView> checks, TiveCheckLevel worstCheck,
                       AssessmentView assessment) {
            this(fileName, contentType, sizeBytes, source, aiUsed, aiError, data, checks, worstCheck, assessment, null,
                    null);
        }
    }

    /**
     * A card as the seller, the workshop, the backoffice or the public sees it. {@code data} is the confirmed data when
     * confirmed, otherwise what Motoria read. The public view has no plate, VIN, card number nor checks.
     */
    public record Card(UUID id, UUID listingId, TiveCardStatus status, String source, String fileName,
                       String contentType, Instant uploadedAt, Instant reviewedAt, String reviewNote, boolean confirmed,
                       TiveData data, List<CheckView> checks, TiveCheckLevel worstCheck, AssessmentView assessment) {
    }

    /**
     * @param verified the confirmed card (counts for the listing); null when there is none
     * @param pending  the card waiting for the analyst (owner, workshop and backoffice only)
     * @param latest   latest card whatever its state, to show a rejection (owner and backoffice only)
     */
    public record ListingTive(Card verified, Card pending, Card latest) {

        public static final ListingTive NONE = new ListingTive(null, null, null);
    }

    public record QueueItem(UUID id, UUID listingId, TiveCardStatus status, String source, Instant uploadedAt,
                            String plate, String brand, String style, Integer modelYear, TiveOutcome outcome,
                            TiveCheckLevel worstCheck) {
    }

    /** Backoffice review: the read data next to the image, the vehicle data and the checks of the current data. */
    public record Review(Card card, TiveData extracted, Expected expected, boolean otherConfirmed) {
    }

    public record FileView(String url, Instant expiresAt, String fileName, String contentType) {
    }

    /** Confirmed card for the printed report: never the plate, the VIN or the card number. */
    public record Printout(TiveOutcome outcome, String resultText, String serviceType, LocalDate inspectionDate,
                           YearMonth validUntil, boolean valid, LocalDate reinspectionDeadline, Integer odometerKm,
                           List<DefectView> defects, List<TiveData.Measurement> measurements, Instant verifiedAt) {
    }
}
