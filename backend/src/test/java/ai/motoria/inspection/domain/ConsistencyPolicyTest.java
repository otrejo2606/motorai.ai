package ai.motoria.inspection.domain;

import ai.motoria.common.port.SimilarPhoto;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Consistency with the registry, capture location and photo reuse (F2 design D5 and D6).
 */
class ConsistencyPolicyTest {

    @Test
    void sameVinWrittenDifferentlyShouldMatch() {
        assertEquals(MatchResult.MATCH,
                ConsistencyPolicy.compareIdentifier("jtd-bl40e 09 9012345", 0.95, "JTDBL40E099012345", 0.85));
    }

    @Test
    void differentVinShouldMismatch() {
        assertEquals(MatchResult.MISMATCH,
                ConsistencyPolicy.compareIdentifier("JTDBL40E099099999", 0.95, "JTDBL40E099012345", 0.85));
    }

    @Test
    void lowConfidenceVinShouldBeUnreadableAndMissingRegistryUnknown() {
        assertEquals(MatchResult.UNREADABLE,
                ConsistencyPolicy.compareIdentifier("JTDBL40E099099999", 0.50, "JTDBL40E099012345", 0.85));
        assertEquals(MatchResult.UNKNOWN, ConsistencyPolicy.compareIdentifier("JTDBL40E099099999", 0.95, null, 0.85));
    }

    @Test
    void registryColorTextShouldMapToItsFamily() {
        assertEquals(Optional.of("WHITE"), ConsistencyPolicy.familyOf("BLANCO PERLA"));
        assertEquals(Optional.of("BROWN"), ConsistencyPolicy.familyOf("MARRÓN"));
        assertEquals(MatchResult.MATCH, ConsistencyPolicy.compareColor("WHITE", 0.9, "Blanco", 0.7));
        assertEquals(MatchResult.MATCH, ConsistencyPolicy.compareColor("SILVER", 0.9, "GRIS", 0.7));
        assertEquals(MatchResult.MISMATCH, ConsistencyPolicy.compareColor("BLUE", 0.9, "BLANCO", 0.7));
        assertEquals(MatchResult.UNKNOWN, ConsistencyPolicy.compareColor("BLUE", 0.9, "", 0.7));
    }

    @Test
    void vinMismatchShouldBlockAndColorMismatchShouldNot() {
        assertTrue(AlertCode.VIN_MISMATCH.blocking());
        assertTrue(AlertCode.VIN_MISMATCH.fraudSignal());
        assertFalse(AlertCode.COLOR_MISMATCH.blocking());
    }

    @Test
    void captureOutsideTheRadiusShouldBeFlagged() {
        double partnerLatitude = 9.9333;
        double partnerLongitude = -84.0833;
        CaptureLocationPolicy.Result inside = CaptureLocationPolicy.evaluate(9.9334, -84.0834, 20, partnerLatitude,
                partnerLongitude, 150);
        CaptureLocationPolicy.Result outside = CaptureLocationPolicy.evaluate(9.9500, -84.0833, 20, partnerLatitude,
                partnerLongitude, 150);
        CaptureLocationPolicy.Result missing = CaptureLocationPolicy.evaluate(null, null, null, partnerLatitude,
                partnerLongitude, 150);

        assertFalse(inside.outside());
        assertTrue(outside.outside());
        assertTrue(outside.distanceMeters() > 1500);
        assertTrue(missing.missing());
    }

    @Test
    void photoOfAnotherSellerShouldBeReusedButNotTheSellersOwnPhoto() {
        UUID seller = UUID.randomUUID();
        UUID vehicle = UUID.randomUUID();
        SimilarPhoto foreign = new SimilarPhoto(UUID.randomUUID(), UUID.randomUUID(), "LISTING_PHOTO", 2);
        SimilarPhoto own = new SimilarPhoto(UUID.randomUUID(), seller, "LISTING_PHOTO", 1);

        assertTrue(PhotoReusePolicy.offending(List.of(foreign), seller, vehicle, media -> Optional.empty()).isPresent());
        assertTrue(PhotoReusePolicy.offending(List.of(own), seller, vehicle, media -> Optional.empty()).isEmpty());
    }

    @Test
    void partnerPhotoOfTheSameVehicleShouldNotBeReused() {
        UUID seller = UUID.randomUUID();
        UUID vehicle = UUID.randomUUID();
        UUID otherVehicle = UUID.randomUUID();
        SimilarPhoto sameVehicle = new SimilarPhoto(UUID.randomUUID(), UUID.randomUUID(), "INSPECTION_PHOTO", 1);
        SimilarPhoto otherCar = new SimilarPhoto(UUID.randomUUID(), seller, "INSPECTION_PHOTO", 1);
        Map<UUID, UUID> vehicles = Map.of(sameVehicle.mediaId(), vehicle, otherCar.mediaId(), otherVehicle);

        assertTrue(PhotoReusePolicy.offending(List.of(sameVehicle), seller, vehicle,
                media -> Optional.ofNullable(vehicles.get(media))).isEmpty());
        assertTrue(PhotoReusePolicy.offending(List.of(otherCar), seller, vehicle,
                media -> Optional.ofNullable(vehicles.get(media))).isPresent());
    }
}
