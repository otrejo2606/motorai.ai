package ai.motoria.partner.domain;

/**
 * Kind of business of a partner. CAR_WASH, WORKSHOP and PHOTO_CENTER take inspection sessions (F2); DETAILING,
 * BODY_PAINT (latonería y pintura), WRAP (wrap y vinil) and TINT_PPF (polarizado y PPF) only sell «Servicios para su
 * carro» (add-servicios-carro), so they may register without inspection offerings.
 */
public enum PartnerKind {
    CAR_WASH,
    WORKSHOP,
    PHOTO_CENTER,
    DETAILING,
    BODY_PAINT,
    WRAP,
    TINT_PPF;

    /** Kinds that only sell car services: no inspection offering is required. */
    public boolean isCarServiceOnly() {
        return this == DETAILING || this == BODY_PAINT || this == WRAP || this == TINT_PPF;
    }
}
