package ai.motoria.listing.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.PhotoSlotSnapshot;
import ai.motoria.common.port.UserIdentityPort;
import ai.motoria.common.port.UserIdentitySnapshot;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingPublicationPolicy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Gathers the vehicle, identity and photo protocol through the shared ports and applies
 * {@link ListingPublicationPolicy}. On the way it applies the verified registry data, if there is any, through
 * {@link ListingRegistryReconciler}: the registry sets the trust level but never blocks (add-publicacion-pagada).
 */
@ApplicationScoped
public class ListingPublicationGuard {

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    UserIdentityPort userIdentityPort;

    @Inject
    MediaPort mediaPort;

    @Inject
    ListingPhotoReadingChecker readingChecker;

    @Inject
    ListingRegistryReconciler registryReconciler;

    @Inject
    AgencyEntitlementGuard agencyEntitlements;

    public void assertPublishable(Listing listing) {
        agencyEntitlements.assertCanPublish(listing);
        Optional<VehicleSnapshot> vehicle = vehicleRegistryPort.findVehicle(listing.getVehicleId());
        // The draft can be created and get its photos before the registry check, so the registry data is applied
        // again here whenever the vehicle is verified.
        registryReconciler.reconcile(listing, vehicle.orElse(null));

        int identityRank = userIdentityPort.findIdentity(listing.getSellerId())
                .map(UserIdentitySnapshot::identityRank)
                .orElse(0);
        List<String> requiredSlots = mediaPort.photoProtocol(listing.getCountryCode(), listing.getCategory().family().name()).stream()
                .filter(PhotoSlotSnapshot::required)
                .map(PhotoSlotSnapshot::code)
                .toList();

        // The photos are usually taken before the registry check: what they read (VIN, odometer) is compared again here
        // with the registry VIN and the declared mileage (add-captura-guiada-fotos). Anomalies never block; a photo that
        // must be repeated (angle MISMATCH or rejected by the analyst) does.
        readingChecker.check(listing, vehicle.orElse(null));
        ListingPublicationPolicy.Result result = ListingPublicationPolicy.evaluate(
                listing.isContentComplete(), listing.hasVehicleData(), identityRank, requiredSlots,
                listing.photoSlots(), listing.photoSlotsToRepeat());
        if (!result.publishable()) {
            List<String> details = new ArrayList<>(result.violations());
            details.addAll(result.missingSlots());
            throw new BusinessRuleException(result.violations().get(0), "The listing does not meet the publication rules", details);
        }
    }
}
