package ai.motoria.listing.domain;

import ai.motoria.common.domain.GeoPoint;
import ai.motoria.common.port.GeoPlace;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Where a listing is, for «Más cercanos» (add-ubicacion-cercania): the canton and optional district the seller chose,
 * their names, and the APPROXIMATE reference point of that canton or district. Never the exact position of the seller
 * nor an address: two listings of the same district share the same point.
 */
@Embeddable
public class ListingPlace {

    @Column(name = "canton_code", length = 3)
    private String cantonCode;

    @Column(name = "district_code", length = 5)
    private String districtCode;

    @Column(name = "canton_name", length = 80)
    private String cantonName;

    @Column(name = "district_name", length = 80)
    private String districtName;

    @Column(name = "approx_latitude", precision = 8, scale = 5)
    private BigDecimal approxLatitude;

    @Column(name = "approx_longitude", precision = 8, scale = 5)
    private BigDecimal approxLongitude;

    protected ListingPlace() {
    }

    public static ListingPlace of(GeoPlace place) {
        Objects.requireNonNull(place);
        ListingPlace listingPlace = new ListingPlace();
        listingPlace.cantonCode = place.cantonCode();
        listingPlace.districtCode = place.districtCode();
        listingPlace.cantonName = place.cantonName();
        listingPlace.districtName = place.districtName();
        listingPlace.approxLatitude = BigDecimal.valueOf(place.latitude()).setScale(5, RoundingMode.HALF_UP);
        listingPlace.approxLongitude = BigDecimal.valueOf(place.longitude()).setScale(5, RoundingMode.HALF_UP);
        return listingPlace;
    }

    public String getCantonCode() {
        return cantonCode;
    }

    public String getDistrictCode() {
        return districtCode;
    }

    public String getCantonName() {
        return cantonName;
    }

    public String getDistrictName() {
        return districtName;
    }

    public BigDecimal getApproxLatitude() {
        return approxLatitude;
    }

    public BigDecimal getApproxLongitude() {
        return approxLongitude;
    }

    public GeoPoint point() {
        return approxLatitude == null || approxLongitude == null ? null
                : new GeoPoint(approxLatitude.doubleValue(), approxLongitude.doubleValue());
    }
}
