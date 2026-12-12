package ai.motoria.vehicle.dto;

import ai.motoria.vehicle.domain.RegistryRequestStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * @param chargeId charge of the fee (add-cobros-motoria); null for requests created without online payment
 * @param checkoutUrl where to pay; only in the answer that creates the request
 */
public record RegistryRequestResponse(
        UUID id,
        UUID vehicleId,
        String countryCode,
        String plate,
        RegistryRequestStatus status,
        FeeResponse acceptedFee,
        UUID requestedBy,
        UUID documentMediaId,
        Instant fulfilledAt,
        Instant createdAt,
        UUID chargeId,
        String checkoutUrl) {

    public RegistryRequestResponse withCheckout(String url) {
        return new RegistryRequestResponse(id, vehicleId, countryCode, plate, status, acceptedFee, requestedBy,
                documentMediaId, fulfilledAt, createdAt, chargeId, url);
    }
}
