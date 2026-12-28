package ai.motoria.listing.domain;

/**
 * Exit buttons of a listing page that are measured (add-plan-maestro-comercial D3). A click only measures interest: the
 * agency confirms whether a real enquiry arrived, and a verification is counted when the message reaches Motoria.
 */
public enum ContactChannel {
    /** «Escribir al vendedor»: WhatsApp of the seller or agency. */
    SELLER_WHATSAPP,
    /** «Pedir verificación»: WhatsApp of Motoria (or the verification page when there is no number). */
    VERIFY
}
