package ai.motoria.listing.service;

import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.listing.domain.Listing;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Optional;

/**
 * The vehicle of a listing as its owner may see it (security re-check, R1). A draft does not open the registry data:
 * while the listing is a draft (or rejected) its seller gets the vehicle without registry attributes, encumbrances nor
 * registry date unless that data is theirs (their own registry document or lookup, or verified identity matching the
 * registry owner). A listing past the draft went through the registry check, and the backoffice always sees it all.
 */
@ApplicationScoped
public class ListingVehicleViews {

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    CurrentUser currentUser;

    /** Views over a port, without a request (tests and jobs): never the backoffice. */
    public static ListingVehicleViews over(VehicleRegistryPort port) {
        ListingVehicleViews views = new ListingVehicleViews();
        views.vehicleRegistryPort = port;
        return views;
    }

    public Optional<VehicleSnapshot> forOwnerView(Listing listing) {
        Optional<VehicleSnapshot> vehicle = vehicleRegistryPort.findVehicle(listing.getVehicleId());
        if (vehicle.isEmpty() || listing.isBeyondDraft() || isBackoffice() || sellerOwnsRegistryData(listing)) {
            return vehicle;
        }
        return vehicle.map(VehicleSnapshot::withoutRegistryData);
    }

    /** The current registry data of the listing's vehicle is the seller's (may prefill the draft). */
    public boolean sellerOwnsRegistryData(Listing listing) {
        return vehicleRegistryPort.ownsRegistryData(listing.getVehicleId(), listing.getSellerId());
    }

    private boolean isBackoffice() {
        try {
            return currentUser != null && currentUser.isBackoffice();
        } catch (RuntimeException exception) {
            // No request (job): not the backoffice.
            return false;
        }
    }
}
