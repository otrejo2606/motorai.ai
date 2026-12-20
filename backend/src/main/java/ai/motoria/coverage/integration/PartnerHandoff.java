package ai.motoria.coverage.integration;

/**
 * How the request continues with the partner. MANUAL (pilot): a WhatsApp link or the partner's portal with the code;
 * the operator loads the partner's answers in the backoffice. API (second stage): the adapter sent it.
 */
public record PartnerHandoff(String mode, String whatsappUrl, String portalUrl, String message) {

    public static final String MANUAL = "MANUAL";
}
