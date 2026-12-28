package ai.motoria.common.port;

import java.util.UUID;

/**
 * Implemented by {@code listing} (add-servicios-carro): whether a person has a listing published right now, for the
 * «Detailing antes de las fotos» discount of sellers.
 */
public interface SellerListingsPort {

    boolean hasPublishedListing(UUID sellerId);
}
