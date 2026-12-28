package ai.motoria.common.security;

/**
 * Keycloak realm role names.
 */
public final class Roles {

    public static final String BUYER = "BUYER";
    public static final String SELLER = "SELLER";
    public static final String DEALER = "DEALER";
    public static final String PARTNER = "PARTNER";
    public static final String NOTARY = "NOTARY";
    public static final String BANK = "BANK";
    /** Operator of a partner store of the marketplace (add-marketplace-accesorios). */
    public static final String STORE = "STORE";
    public static final String INSURANCE_BROKER = "INSURANCE_BROKER";
    public static final String BACKOFFICE = "BACKOFFICE";
    public static final String ADMIN = "ADMIN";

    private Roles() {
    }
}
