package ai.motoria.listing.domain;

/**
 * Kind of vehicle of a listing. CAR, TRUCK and VAN share the car photo protocol, equipment and technical sheet;
 * MOTORCYCLE and ATV (cuadraciclo, including side-by-side UTVs) have their own (add-motos-cuadraciclos). The seller
 * chooses it when starting the listing; null in a request means CAR.
 */
public enum ListingCategory {
    CAR,
    MOTORCYCLE,
    TRUCK,
    VAN,
    ATV;

    /** Family that decides the photo protocol, equipment and technical sheet: CAR, MOTORCYCLE or ATV. */
    public ListingCategory family() {
        return this == MOTORCYCLE || this == ATV ? this : CAR;
    }

    public boolean isCarFamily() {
        return family() == CAR;
    }

    public static ListingCategory orCar(ListingCategory category) {
        return category == null ? CAR : category;
    }
}
