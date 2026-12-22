package ai.motoria.listing.dto;

import ai.motoria.listing.domain.ListingPlace;

/**
 * Canton, optional district and APPROXIMATE reference point of a listing (add-ubicacion-cercania). Public: it is the
 * same point for every listing of that canton or district, never the seller's position. The portal computes the
 * «a ~12 km» label from it and the buyer's own place.
 */
public record ListingPlaceResponse(
        String cantonCode,
        String cantonName,
        String districtCode,
        String districtName,
        double latitude,
        double longitude) {

    public static ListingPlaceResponse of(ListingPlace place) {
        if (place == null || place.getCantonCode() == null || place.getApproxLatitude() == null) {
            return null;
        }
        return new ListingPlaceResponse(place.getCantonCode(), place.getCantonName(), place.getDistrictCode(),
                place.getDistrictName(), place.getApproxLatitude().doubleValue(),
                place.getApproxLongitude().doubleValue());
    }
}
