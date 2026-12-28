package ai.motoria.common.port;

import ai.motoria.common.exception.ForbiddenOperationException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import java.util.UUID;

/**
 * «Solo compradores verificados» (add-gama-alta-coleccion) for every way a buyer reaches the seller of a listing: public
 * question, visit request, credit request and transfer request. Without an implementation (module absent) nothing is
 * closed.
 */
@ApplicationScoped
public class ListingContactGates {

    @Inject
    Instance<ListingContactGatePort> gates;

    /**
     * @throws ForbiddenOperationException {@link ListingContactGatePort#VERIFIED_BUYERS_ONLY} (403) when the listing
     *                                     only takes verified buyers and this user is not one
     */
    public void requireBuyerAllowed(UUID listingId, UUID userId) {
        if (listingId == null || gates == null) {
            return;
        }
        for (ListingContactGatePort gate : gates) {
            if (!gate.allowsBuyer(listingId, userId)) {
                throw new ForbiddenOperationException(ListingContactGatePort.VERIFIED_BUYERS_ONLY,
                        "Only buyers with a verified identity can contact this seller");
            }
        }
    }
}
