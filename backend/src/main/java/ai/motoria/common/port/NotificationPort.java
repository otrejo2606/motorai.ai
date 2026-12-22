package ai.motoria.common.port;

import java.util.LinkedHashMap;
import java.util.UUID;

/**
 * Notifications to a person (add-captacion-mercado D2), implemented by the notification module: an entry in their
 * inbox in the caller's transaction and, after the commit, an e-mail if they keep e-mails on.
 */
public interface NotificationPort {

    /**
     * @param title already in Spanish, plain text (at most 160 characters)
     * @param body  plain text (at most 600 characters)
     * @param link  portal path starting with "/" (never an external address), or null
     */
    default void notify(UUID userId, NotificationType type, String title, String body, String link) {
        notify(userId, type, title, body, link, new LinkedHashMap<>());
    }

    /**
     * @param emailLinks extra buttons only for the e-mail, label to portal path (for example the one-click "Ya lo vendí")
     */
    void notify(UUID userId, NotificationType type, String title, String body, String link,
                LinkedHashMap<String, String> emailLinks);

    enum NotificationType {
        AVAILABILITY_CHECK,
        LISTING_PAUSED,
        SAVED_SEARCH_MATCH,
        PRICE_DROP,
        REFERRAL_REWARD,
        FEATURED_GRANTED,
        CREDIT_APPLICATION_RECEIVED,
        CREDIT_DECISION,
        /** A new public question on a listing (to the seller) or its answer (to the asker). */
        LISTING_QUESTION,
        /** Result of the registry check after the publication was paid (add-publicacion-pagada). */
        LISTING_REGISTRY_CHECKED,
        /** The analyst sent the listing back to the seller with a reason (backoffice review). */
        LISTING_RETURNED,
        /** The «Motoria Trust Verified» seal of a listing stopped being active (add-sello-trust-verified). */
        TRUST_SEAL_EXPIRED,
        /** A verification order changed status or its report was delivered (add-orden-verificacion). */
        VERIFICATION_ORDER,
        /** A request to a partner, a policy, a warranty or a claim changed status (add-respaldo-aliados). */
        COVERAGE,
        /** A WhatsApp conversation waits for an operator (add-whatsapp-asistente); only to the configured operators. */
        WHATSAPP_HANDOFF,
        /** «Mi Garaje»: a reminder the owner authorized (for example, the insurance expires soon) (add-mi-garaje). */
        GARAGE_REMINDER,
        /** The notarial file of a transfer changed (draft to review, expenses, signing, Registro) (add-modulo-notarios). */
        NOTARY_CASE,
        /** An order of the marketplace was placed or changed status (add-marketplace-accesorios). */
        PARTS_ORDER,
        /** «Gama alta y colección»: the reservation deposit was paid (to the seller and the buyer). */
        HIGH_END_RESERVATION,
        /** «Gama alta y colección»: the backoffice refunded the deposit or applied it to the purchase. */
        HIGH_END_DEPOSIT_DECISION,
        /** «Gama alta y colección»: a buyer asked an advisor (to the advisors) and its acknowledgement (to the buyer). */
        HIGH_END_ADVISOR_REQUEST,
        /** «Servicios para su carro» (add-servicios-carro): bookings, quote requests and answers. */
        CAR_SERVICE,
        /** Payments: a refund ran out of automatic attempts and needs a person (only to the configured staff). */
        PAYMENT_REFUND_ALERT
    }
}
