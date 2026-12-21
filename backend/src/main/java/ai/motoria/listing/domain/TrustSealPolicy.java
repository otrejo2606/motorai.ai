package ai.motoria.listing.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Rules of the «Motoria Trust Verified» seal (add-sello-trust-verified, design D2 and D7): the registry check, the AI
 * inspection and the mechanical review of a partner, each one current, and no open critical alert (which suspends it). Expiry is computed from the dates,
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

    /** The seal at {@code now}, without lifted codes. */
    public static TrustSeal evaluate(TrustSealStamp stamp, Instant now) {
        return evaluate(stamp, List.of(), null, now);
    }

    /**
     * The seal at {@code now} (design D7): any critical code that the backoffice did not lift suspends it, before
     * looking at the reviews. Lifted codes stay visible as observations.
     *
     * @param waived         critical codes lifted by the backoffice with a note
     * @param suspendedSince start of the suspension as recorded by the last refresh
     */
    public static TrustSeal evaluate(TrustSealStamp stamp, Collection<String> waived, Instant suspendedSince,
                                     Instant now) {
        TrustSealStamp value = stamp == null ? TrustSealStamp.EMPTY : stamp;
        Set<String> lifted = waived == null ? Set.of() : Set.copyOf(waived);
        List<String> open = value.criticalReasons().stream().filter(code -> !lifted.contains(code)).toList();
        List<String> observations = new ArrayList<>(value.observations());
        value.criticalReasons().stream().filter(lifted::contains).forEach(observations::add);
        TrustSeal.Review registry = review(value.registryAt(), value.registryUntil(), now);
        TrustSeal.Review ai = review(value.aiInspectionAt(), value.aiInspectionUntil(), now);
        TrustSeal.Review mechanical = review(value.mechanicalReviewAt(), value.mechanicalReviewUntil(), now);
        List<TrustSeal.Review> reviews = List.of(registry, ai, mechanical);
        TrustSealStatus status;
        if (!open.isEmpty()) {
            status = TrustSealStatus.SUSPENDED;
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
        boolean suspended = status == TrustSealStatus.SUSPENDED;
        return new TrustSeal(status, validUntil, registry, ai, mechanical, open, distinct(observations),
                suspended ? TrustSealSuspensionReason.of(open) : List.of(), suspended ? suspendedSince : null);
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
