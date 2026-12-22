package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.exception.CarServiceErrorCodes;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.GarageVehiclesPort;
import ai.motoria.common.port.ListingMarketPort;
import ai.motoria.common.port.MarketListing;
import ai.motoria.common.port.PartsForServicesPort;
import ai.motoria.common.security.CurrentUser;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/**
 * The vehicle the prices are for (add-servicios-carro, design D2): a car of the signed-in customer's Mi Garaje (another
 * person's car is «not found»), a published listing, or a size chosen by hand. The size sets the price, so the server
 * derives it from the body type (of the listing, or of Motoria's model data for a garage car) and that size always wins:
 * the size the client sends is only taken when nothing can be derived (a vehicle declared by hand, or a body type
 * Motoria does not know). Such a size cannot be verified; it is flagged ({@code sizeDeclared}) and the booking shows
 * it to the partner, who confirms it when the car arrives (audit S5).
 */
@ApplicationScoped
public class VehicleResolver {

    @Inject
    GarageVehiclesPort garage;

    @Inject
    ListingMarketPort listings;

    @Inject
    PartsForServicesPort parts;

    @Inject
    CurrentUser currentUser;

    /**
     * The resolved vehicle; {@code size} may be null (unknown, the customer chooses).
     *
     * @param sizeDeclared the size is the one the customer chose, not one the server derived
     */
    public record Resolved(ServiceViews.Vehicle view, VehicleSize size, UUID garageCarId, UUID listingId,
                           String title, boolean sizeDeclared) {
    }

    public Resolved resolve(ServiceRequests.VehicleRef ref) {
        if (ref == null || ref.garageCarId() == null && ref.listingId() == null) {
            VehicleSize size = ref == null ? null : ref.size();
            return new Resolved(new ServiceViews.Vehicle(size == null ? "NONE" : "MANUAL", null, null, null,
                    size == null ? null : size.name(), null, null, null, null, false), size, null, null, null,
                    size != null);
        }
        if (ref.garageCarId() != null) {
            UUID owner = currentUser.optionalId().orElseThrow(VehicleResolver::notFound);
            GarageVehiclesPort.GarageVehicle car = garage.carsOf(owner).stream()
                    .filter(one -> one.id().equals(ref.garageCarId())).findFirst()
                    .orElseThrow(VehicleResolver::notFound);
            String body = parts.bodyType(car.makeCode(), car.modelCode(), car.modelYear()).orElse(null);
            VehicleSize derived = VehicleSize.fromBody(body, null);
            VehicleSize size = derived != null ? derived : ref.size();
            String title = car.title();
            return new Resolved(new ServiceViews.Vehicle("GARAGE", car.id(), null, title,
                    size == null ? null : size.name(), body, null, null, null, derived != null), size, car.id(), null,
                    title, derived == null && size != null);
        }
        MarketListing listing = listings.findListing(ref.listingId()).filter(MarketListing::isPublished)
                .orElseThrow(VehicleResolver::notFound);
        VehicleSize derived = VehicleSize.fromBody(listing.bodyType(), listing.seats());
        VehicleSize size = derived != null ? derived : ref.size();
        return new Resolved(new ServiceViews.Vehicle("LISTING", null, listing.id(), listing.title(),
                size == null ? null : size.name(), listing.bodyType(), listing.coverPhotoUrl(), null,
                listing.drivetrain(), derived != null), size, null, listing.id(), listing.title(),
                derived == null && size != null);
    }

    static NotFoundException notFound() {
        return new NotFoundException(CarServiceErrorCodes.SERVICES_VEHICLE_NOT_FOUND, "Vehicle not found");
    }
}
