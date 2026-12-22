package ai.motoria.listing.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Decision of the analyst about a mileage «por verificar».
 *
 * @param decision ACCEPT_EXPLANATION (closes the inconsistency and the public reads that the seller explained it),
 *                 REJECT_EXPLANATION (it stays open) or CLOSE (closes it without an explanation; needs a note)
 */
public record MileageReviewRequest(@NotNull Decision decision, @Size(max = 500) String note) {

    public enum Decision {
        ACCEPT_EXPLANATION,
        REJECT_EXPLANATION,
        CLOSE
    }
}
