package ai.motoria.carservice.domain;

import java.util.Set;

/**
 * Category of a car service. The four first ones are the tabs of «Servicios para su carro»; INSTALLATION (of a product
 * of the marketplace) and PHOTO_SESSION (photos for a listing) are sold as an extra line of a product or inside a pack.
 * BODY_PAINT and WRAP are quoted: the customer asks for a quote and books once a partner answers (design D4, D5).
 */
public enum ServiceCategory {
    DETAILING(BookingMode.BOOK, true),
    BODY_PAINT(BookingMode.QUOTE, true),
    WRAP(BookingMode.QUOTE, true),
    TINT_PPF(BookingMode.BOOK, true),
    INSTALLATION(BookingMode.BOOK, false),
    PHOTO_SESSION(BookingMode.BOOK, false),
    /** Mechanical maintenance of a workshop (add-costo-de-uso): oil change, brakes, tune-up... See MaintenanceKind. */
    MAINTENANCE(BookingMode.BOOK, true);

    private final BookingMode mode;
    private final boolean tab;

    ServiceCategory(BookingMode mode, boolean tab) {
        this.mode = mode;
        this.tab = tab;
    }

    public BookingMode mode() {
        return mode;
    }

    /** Shown as a tab of the public page. */
    public boolean isTab() {
        return tab;
    }

    /**
     * Which categories a partner may publish, by its kind (design D1): the kind is the business the backoffice approved.
     *
     * @param partnerKind name of {@code PartnerKind}
     */
    public static Set<ServiceCategory> allowedFor(String partnerKind) {
        if (partnerKind == null) {
            return Set.of();
        }
        return switch (partnerKind) {
            case "DETAILING" -> Set.of(DETAILING, PHOTO_SESSION);
            case "CAR_WASH" -> Set.of(DETAILING);
            case "BODY_PAINT" -> Set.of(BODY_PAINT);
            case "WRAP" -> Set.of(WRAP);
            case "TINT_PPF" -> Set.of(TINT_PPF);
            case "WORKSHOP" -> Set.of(INSTALLATION, BODY_PAINT, MAINTENANCE);
            case "PHOTO_CENTER" -> Set.of(PHOTO_SESSION);
            default -> Set.of();
        };
    }
}
