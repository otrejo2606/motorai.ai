package ai.motoria.geo.dto;

import ai.motoria.common.port.GeoPlace;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/** Views of the geo API (add-ubicacion-cercania). Coordinates are approximate reference points, never a person's. */
public final class GeoViews {

    private GeoViews() {
    }

    public record DistrictView(String code, String name, double latitude, double longitude) {
    }

    public record CantonView(String code, String province, String name, double latitude, double longitude,
                             List<DistrictView> districts) {
    }

    /** Every canton, ordered by code, with its known districts. */
    public record PlacesView(List<CantonView> cantons) {
    }

    /** One place: a canton (district fields null) or a district with its canton. */
    public record PlaceView(String province, String cantonCode, String cantonName, String districtCode,
                            String districtName, double latitude, double longitude) {

        public static PlaceView of(GeoPlace place) {
            return new PlaceView(place.province(), place.cantonCode(), place.cantonName(), place.districtCode(),
                    place.districtName(), place.latitude(), place.longitude());
        }
    }

    /** «Cerca de» of a signed-in buyer: the canton and, optionally, one of its districts. */
    public record BuyerLocationRequest(
            @NotBlank @Pattern(regexp = "[1-7][0-9]{2}") String cantonCode,
            @Pattern(regexp = "[1-7][0-9]{4}") String districtCode) {
    }
}
