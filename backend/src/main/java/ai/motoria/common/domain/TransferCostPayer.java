package ai.motoria.common.domain;

/**
 * Who pays the fees and costs of the notarial transfer (add-citas-y-compraventa, design D9): the seller, the buyer or
 * half each (SPLIT). The seller chooses it in the listing; the transfer request copies it when it is created. Shared by
 * the listing and notary modules, like {@link ListingStatus}.
 */
public enum TransferCostPayer {
    SELLER,
    BUYER,
    SPLIT
}
