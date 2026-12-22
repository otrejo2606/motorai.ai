package ai.motoria.common.port;

import java.util.UUID;

/**
 * Implemented by the «Gama alta y colección» module (add-gama-alta-coleccion): whether the seller of a listing chose
 * «Solo compradores verificados». Then the public WhatsApp exit of the listing is closed and buyers contact the seller
 * through the high-end module, which first checks their verified identity.
 */
public interface ListingContactGatePort {

    /** Error code of the closed public WhatsApp exit (HTTP 403). */
    String VERIFIED_BUYERS_ONLY = "HIGH_END_VERIFIED_BUYERS_ONLY";

    boolean verifiedBuyersOnly(UUID listingId);
}
