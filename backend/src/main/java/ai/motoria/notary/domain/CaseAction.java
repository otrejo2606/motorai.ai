package ai.motoria.notary.domain;

/** What an entry of the log of the file records. */
public enum CaseAction {
    VIEWED,
    DOWNLOADED_DRAFT,
    DOWNLOADED_DOCUMENT,
    TERMS_UPDATED,
    CHECK_UPDATED,
    DOCUMENT_UPLOADED,
    DOCUMENT_REVIEWED,
    DRAFT_VERSION_CREATED,
    DRAFT_SENT,
    ACCEPTANCES_INVALIDATED,
    CODE_SENT,
    CODE_FAILED,
    DRAFT_ACCEPTED,
    CHANGE_REQUESTED,
    CHANGE_RESOLVED,
    FEES_CHECKOUT_OPENED,
    FEES_PAID,
    INVOICE_RECORDED,
    SIGNING_SCHEDULED,
    DEED_SIGNED,
    REGISTRY_PRESENTED,
    REGISTRY_DEFECTIVE,
    REGISTRY_REGISTERED,
    NOTARY_REASSIGNED,
    CANCELLED,
    /** A cancelled file kept the notary fees paid online for a decision of the backoffice. */
    FEES_HELD,
    FEES_RETENTION_DECIDED,
    /** The fees agreed are outside the range of the tariff: they wait for the backoffice. */
    FEES_REVIEW_REQUESTED,
    FEES_REVIEWED,
    /** add-tramite-notarial-externo: the notary opened the file of a vehicle that was not sold through Motoria. */
    EXTERNAL_CASE_OPENED,
    PARTY_INVITED,
    /** A party entered the file with their account and consented to share their data with the notary. */
    PARTY_LINKED
}
