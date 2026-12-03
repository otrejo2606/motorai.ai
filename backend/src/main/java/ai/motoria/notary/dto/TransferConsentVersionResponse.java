package ai.motoria.notary.dto;

/**
 * Current version of the text of the consent to share a party's data with the notary of a transfer; the portal shows
 * that text and sends the version back when the person consents.
 */
public record TransferConsentVersionResponse(String version) {
}
