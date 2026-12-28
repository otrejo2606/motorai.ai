package ai.motoria.listing.domain;

/**
 * Kind of vehicle of a listing. CAR, TRUCK and VAN share the car photo protocol, equipment and technical sheet;
 * MOTORCYCLE and ATV (cuadraciclo, including side-by-side UTVs) have their own (add-motos-cuadraciclos), and so does RV
 * (casa rodante: motorhome, camper van or towed caravan, add-casas-rodantes). The seller chooses it when starting the
 * listing; null in a request means CAR.
 */
public enum ListingCategory {
    CAR,
    MOTORCYCLE,
    TRUCK,
    VAN,
    ATV,
    RV;

    /** Family that decides the photo protocol, equipment and technical sheet: CAR, MOTORCYCLE, ATV or RV. */
    public ListingCategory family() {
        return this == MOTORCYCLE || this == ATV || this == RV ? this : CAR;
    }

    public boolean isCarFamily() {
        return family() == CAR;
    }

    public static ListingCategory orCar(ListingCategory category) {
        return category == null ? CAR : category;
    }
}
