package ai.motoria.notary.domain;

/**
 * The eight steps of the notarial file shown to the notary and the parties (add-modulo-notarios): Expediente →
 * Documentos → Borrador → Aceptación de las partes → Pago de gastos → Firma de la escritura → Presentación al Registro →
 * Inscrito. Derived from the status of the transfer (and whether the expenses are paid); never stored.
 */
public enum CaseStage {
    FILE,
    DOCUMENTS,
    DRAFT,
    ACCEPTANCE,
    FEES,
    SIGNATURE,
    REGISTRY,
    REGISTERED;

    /** @return null for a cancelled transfer */
    public static CaseStage of(TransferStatus status, boolean feesPaid) {
        return switch (status) {
            case REQUESTED, NOTARY_ASSIGNED -> FILE;
            case DOCUMENTS_PENDING -> DOCUMENTS;
            case DRAFTING -> DRAFT;
            case PARTIES_REVIEW -> ACCEPTANCE;
            case FEES_PENDING -> feesPaid ? SIGNATURE : FEES;
            case SCHEDULED -> SIGNATURE;
            case SIGNED, PRESENTED, DEFECTIVE -> REGISTRY;
            case REGISTERED -> REGISTERED;
            case CANCELLED -> null;
        };
    }
}
