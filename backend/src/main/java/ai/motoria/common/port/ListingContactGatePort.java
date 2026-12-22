package ai.motoria.common.port;

import java.util.UUID;

/**
 * Implemented by the «Gama alta y colección» module (add-gama-alta-coleccion): whether the seller of a listing chose
 * «Solo compradores verificados». Then the public WhatsApp exit of the listing is closed and buyers contact the seller
 * through the high-end module, which first checks their verified identity; the other ways to reach the seller (public
 * questions, visits, credit and transfer requests) use {@link ListingContactGates}.
 */
public interface ListingContactGatePort {

    /** Error code of the closed public WhatsApp exit (HTTP 403). */
    String VERIFIED_BUYERS_ONLY = "HIGH_END_VERIFIED_BUYERS_ONLY";

    boolean verifiedBuyersOnly(UUID listingId);

    /**
     * Whether this user may start a contact with the seller of the listing (ask a public question, ask for a visit,
     * ask a bank for credit on it, ask for the transfer): always, unless the listing is «Solo compradores verificados»
     * and the user has no verified identity. The seller of the listing is not a buyer and is not checked here.
     */
    default boolean allowsBuyer(UUID listingId, UUID userId) {
        return !verifiedBuyersOnly(listingId);
    }
}
