package ai.motoria.listing.dto;

import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.listing.domain.RegistryCheckStatus;

import java.math.BigDecimal;
import java.util.List;

/**
 * Paid publication and registry check of a listing (add-publicacion-pagada). Only for the seller and the backoffice;
 * public viewers get null and see only the trust level.
 *
 * @param fee             publication fee; null when publishing is free
 * @param paid            the publication was paid (it is never charged again)
 * @param awaitingPayment a charge is open and not paid yet
 * @param checkoutUrl     where to pay; only in the answer of the submit that opened or reused the charge
 * @param sellerOwnership whether the seller is the registry owner; null until the registry was checked
 * @param corrections     declared values the registry replaced (BRAND, MODEL, YEAR, FUEL)
 */
public record ListingPublicationResponse(
        BigDecimal fee,
        String currency,
        boolean paid,
        boolean awaitingPayment,
        String checkoutUrl,
        RegistryCheckStatus registryCheck,
        OwnershipMatch sellerOwnership,
        List<String> corrections) {

    public ListingPublicationResponse withFee(BigDecimal fee, String currency) {
        return new ListingPublicationResponse(fee, currency, paid, awaitingPayment, checkoutUrl, registryCheck,
                sellerOwnership, corrections);
    }

    public ListingPublicationResponse withCheckout(String checkoutUrl) {
        return new ListingPublicationResponse(fee, currency, paid, awaitingPayment, checkoutUrl, registryCheck,
                sellerOwnership, corrections);
    }
}
