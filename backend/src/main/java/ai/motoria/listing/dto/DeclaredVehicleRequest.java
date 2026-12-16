package ai.motoria.listing.dto;

import ai.motoria.listing.domain.Fuel;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Vehicle data declared by the seller (add-publicacion-pagada): used until the registry, queried after the payment,
 * confirms or replaces it. Null keeps what the listing had. Ignored once the vehicle has verified registry data.
 */
public record DeclaredVehicleRequest(
        @Size(max = 80) String brand,
        @Size(max = 80) String model,
        @Min(1950) @Max(2100) Integer modelYear,
        Fuel fuel) {
}
