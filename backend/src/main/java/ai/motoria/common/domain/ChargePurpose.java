package ai.motoria.common.domain;

/**
 * What a Motoria charge pays for (add-cobros-motoria). Each purpose is a service with a direct cost for Motoria, so it is
 * delivered only after the charge is paid.
 */
public enum ChargePurpose {
    /** "Que Motoria lo obtenga": Motoria buys the registry report. */
    REGISTRY_REQUEST,
    /** Certification inspection (remote AI analysis or a partner's session). */
    INSPECTION,
    /** Featured placement of a listing for a number of days (add-promocion-redes). */
    PROMOTION,
    /** Publication of a listing (add-publicacion-pagada): paid, the registry is queried and the listing goes to review. */
    LISTING_PUBLICATION,
    /** «Verificar otro carro» (add-orden-verificacion): the order starts only once paid. */
    VERIFICATION_ORDER,
    /** «Vender con garantía» (add-respaldo-aliados D11): surcharge of the certification for the included warranty. */
    INCLUDED_WARRANTY,
    /** Commission of a closed assisted sale (add-plan-maestro-comercial D6): charged only after the confirmed closing. */
    ASSISTED_SALE,
    /** Expenses of a notarial transfer: fees, VAT, transfer tax, registry and stamps (add-modulo-notarios). */
    NOTARY_FEES,
    /** Order of the marketplace «Accesorios y repuestos» (add-marketplace-accesorios): Motoria collects as the merchant. */
    PARTS_ORDER,
    /**
     * Reservation deposit of a collection vehicle (add-gama-alta-coleccion): refundable when the car does not match the
     * specialist's report, as the backoffice decides; otherwise applied to the purchase.
     */
    COLLECTION_DEPOSIT,
    /**
     * «Servicios para su carro» (add-servicios-carro): a service booked with a partner (detailing, polarizado, a quote
     * accepted...) or a mixed pack of products and services, charged at once; the booking is confirmed only once paid.
     */
    CAR_SERVICE
}
