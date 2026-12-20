package ai.motoria.listing.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Rules of the «Motoria Trust Verified» seal (add-sello-trust-verified, design D2): the registry check, the AI inspection
 * and the mechanical review of a partner, each one current, and no critical alert. Expiry is computed from the dates,
 * so a late job never keeps a badge on screen.
 */
public final class TrustSealPolicy {

    private TrustSealPolicy() {
    }

    /** Validity of each review (application properties, defaults 7, 30 and 30 days). */
    public record Durations(Duration registry, Duration aiInspection, Duration mechanicalReview) {

        public Durations {
            Objects.requireNonNull(registry);
            Objects.requireNonNull(aiInspection);
            Objects.requireNonNull(mechanicalReview);
            if (registry.isNegative() || registry.isZero() || aiInspection.isNegative() || aiInspection.isZero()
                    || mechanicalReview.isNegative() || mechanicalReview.isZero()) {
                throw new IllegalArgumentException("Each review needs a positive validity");
            }
        }
    }

    /** Turns the current evidence into what the listing stores. */
    public static TrustSealStamp stamp(TrustSealEvidence evidence, Durations durations) {
        return new TrustSealStamp(
                evidence.registryAt(), plus(evidence.registryAt(), durations.registry()),
                evidence.aiInspectionAt(), plus(evidence.aiInspectionAt(), durations.aiInspection()),
                evidence.mechanicalReviewAt(), plus(evidence.mechanicalReviewAt(), durations.mechanicalReview()),
                distinct(evidence.criticalReasons()), distinct(evidence.observations()));
    }

    /** The seal at {@code now}. */
    public static TrustSeal evaluate(TrustSealStamp stamp, Instant now) {
        TrustSealStamp value = stamp == null ? TrustSealStamp.EMPTY : stamp;
        TrustSeal.Review registry = review(value.registryAt(), value.registryUntil(), now);
        TrustSeal.Review ai = review(value.aiInspectionAt(), value.aiInspectionUntil(), now);
        TrustSeal.Review mechanical = review(value.mechanicalReviewAt(), value.mechanicalReviewUntil(), now);
        List<TrustSeal.Review> reviews = List.of(registry, ai, mechanical);
        TrustSealStatus status;
        if (!value.criticalReasons().isEmpty()) {
            status = TrustSealStatus.BLOCKED;
        } else if (reviews.stream().anyMatch(review -> review.completedAt() == null)) {
            status = TrustSealStatus.INCOMPLETE;
        } else if (reviews.stream().anyMatch(review -> !review.current())) {
            status = TrustSealStatus.EXPIRED;
        } else {
            status = TrustSealStatus.ACTIVE;
        }
        Instant validUntil = status == TrustSealStatus.ACTIVE
                ? reviews.stream().map(TrustSeal.Review::validUntil).min(Instant::compareTo).orElse(null)
                : null;
        return new TrustSeal(status, validUntil, registry, ai, mechanical, value.criticalReasons(), value.observations());
    }

    private static TrustSeal.Review review(Instant completedAt, Instant validUntil, Instant now) {
        boolean current = completedAt != null && validUntil != null && validUntil.isAfter(now);
        return new TrustSeal.Review(completedAt, completedAt == null ? null : validUntil, current);
    }

    private static Instant plus(Instant at, Duration duration) {
        return at == null ? null : at.plus(duration);
    }

    private static List<String> distinct(List<String> codes) {
        return codes == null ? List.of()
                : codes.stream().filter(Objects::nonNull).map(String::strip).filter(code -> !code.isEmpty())
                        .distinct().sorted().toList();
    }
}
