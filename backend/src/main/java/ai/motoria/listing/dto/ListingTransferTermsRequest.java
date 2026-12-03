package ai.motoria.listing.dto;

import ai.motoria.common.domain.TransferCostPayer;
import jakarta.validation.constraints.NotNull;

/**
 * PUT /listings/{id}/notarial-transfer (add-citas-y-compraventa, design D9): the seller offers, or stops offering, the
 * sale and transfer with the allied notary. {@code transferCostPayer} is required when the transfer is included
 * ({@code LISTING_TRANSFER_PAYER_REQUIRED}) and ignored otherwise.
 */
public record ListingTransferTermsRequest(
        @NotNull Boolean includesNotarialTransfer,
        TransferCostPayer transferCostPayer) {
}
