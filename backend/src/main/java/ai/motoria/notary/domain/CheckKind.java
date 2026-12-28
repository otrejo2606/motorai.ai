package ai.motoria.notary.domain;

/** Checks of the parties and the vehicle in the notarial file (add-modulo-notarios D4). */
public enum CheckKind {
    SELLER_IDENTITY,
    BUYER_IDENTITY,
    /** Liens and annotations (gravámenes) of the Registro Nacional. */
    LIENS,
    /** Road tax (marchamo) of the year. */
    MARCHAMO,
    /** Traffic fines pending. */
    FINES,
    /** The VIN of the vehicle matches the Registro. */
    VIN,
    /** Technical inspection (RTV, DEKRA) in force. */
    TIVE,
    /** Payment of the price between the parties. */
    PRICE_PAYMENT
}
