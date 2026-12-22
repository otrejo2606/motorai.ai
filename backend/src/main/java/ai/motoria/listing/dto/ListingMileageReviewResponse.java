package ai.motoria.listing.dto;

import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.MileageExplanationStatus;

import java.time.Instant;

/**
 * Mileage «por verificar» of a listing: the seller's explanation of the difference and what the analyst decided.
 * The public only learns that an explanation was ACCEPTED («El vendedor explicó la diferencia»): never its text, the
 * note of the analyst nor a pending or rejected explanation.
 *
 * @param explanation       text of the seller (owner and backoffice only)
 * @param explanationStatus PENDING, ACCEPTED or REJECTED; for the public only ACCEPTED
 * @param closedAt          when the analyst closed the inconsistency (owner and backoffice only)
 * @param note              note of the analyst (owner and backoffice only)
 */
public record ListingMileageReviewResponse(
        String explanation,
        MileageExplanationStatus explanationStatus,
        Instant explanationAt,
        Instant closedAt,
        String note) {

    /** null when there is nothing this viewer may see. */
    public static ListingMileageReviewResponse of(Listing listing, boolean privileged) {
        MileageExplanationStatus status = listing.getMileageExplanationStatus();
        if (privileged) {
            if (status == null && listing.getMileageReviewClosedAt() == null) {
                return null;
            }
            return new ListingMileageReviewResponse(listing.getMileageExplanation(), status,
                    listing.getMileageExplanationAt(), listing.getMileageReviewClosedAt(),
                    listing.getMileageReviewNote());
        }
        return listing.mileageExplanationAccepted()
                ? new ListingMileageReviewResponse(null, MileageExplanationStatus.ACCEPTED, null, null, null)
                : null;
    }
}
