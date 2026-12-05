package ai.motoria.inspection.domain;

import ai.motoria.common.port.SimilarPhoto;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Reuse of a photo from another listing (F2 design D5). A similar photo is reused when it belongs to an inspection of
 * another vehicle, or when it belongs to no inspection of this vehicle and its owner is not the seller. So the
 * seller's photos and the partner's photos of the same vehicle never flag each other.
 */
public final class PhotoReusePolicy {

    private PhotoReusePolicy() {
    }

    /**
     * @param vehicleOfMedia vehicle of the inspection photo that uses a media, empty when no inspection uses it
     * @return the closest offending photo, if any
     */
    public static Optional<SimilarPhoto> offending(List<SimilarPhoto> similar, UUID sellerId, UUID vehicleId,
                                                   Function<UUID, Optional<UUID>> vehicleOfMedia) {
        return similar.stream()
                .filter(photo -> isReused(photo, sellerId, vehicleId, vehicleOfMedia))
                .findFirst();
    }

    static boolean isReused(SimilarPhoto photo, UUID sellerId, UUID vehicleId,
                            Function<UUID, Optional<UUID>> vehicleOfMedia) {
        Optional<UUID> otherVehicle = vehicleOfMedia.apply(photo.mediaId());
        if (otherVehicle.isPresent()) {
            return !otherVehicle.get().equals(vehicleId);
        }
        return !sellerId.equals(photo.ownerId());
    }
}
