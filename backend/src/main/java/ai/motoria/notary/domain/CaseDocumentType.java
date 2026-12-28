package ai.motoria.notary.domain;

/**
 * Documents of the notarial file (add-modulo-notarios D5). Which ones are required is configurable
 * ({@code motoria.notary.case.required-documents}); the legal-entity certificate (personería) and the special power
 * are added by the notary when a party is a company or acts through an attorney.
 */
public enum CaseDocumentType {
    SELLER_ID,
    BUYER_ID,
    REGISTRY_CERTIFICATE,
    PRICE_PAYMENT_PROOF,
    LEGAL_ENTITY_CERTIFICATE,
    SPECIAL_POWER,
    FINES_PAYMENT_PROOF,
    OTHER;

    /** The party that normally uploads it: the seller, the buyer or the notary. */
    public String defaultParty() {
        return switch (this) {
            case SELLER_ID, FINES_PAYMENT_PROOF -> "SELLER";
            case BUYER_ID, PRICE_PAYMENT_PROOF -> "BUYER";
            default -> "NOTARY";
        };
    }
}
