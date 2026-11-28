package ai.motoria.notary.domain;

/**
 * Documents attached to the application (design D5). All are required to submit. Replacing a document clears the
 * verification of the certification it supports, so the ADMIN checks it again.
 */
public enum NotaryDocumentType {
    DNN_CERTIFICATE(NotaryCredential.DNN_HABILITATION),
    BAR_STANDING_CERTIFICATE(NotaryCredential.BAR_STANDING),
    BAR_CARD_FRONT(NotaryCredential.BAR_STANDING),
    IDENTITY_DOCUMENT(null),
    LIABILITY_POLICY(NotaryCredential.LIABILITY_POLICY);

    private final NotaryCredential credential;

    NotaryDocumentType(NotaryCredential credential) {
        this.credential = credential;
    }

    /**
     * @return the certification this document supports, or null (identity document)
     */
    public NotaryCredential credential() {
        return credential;
    }
}
