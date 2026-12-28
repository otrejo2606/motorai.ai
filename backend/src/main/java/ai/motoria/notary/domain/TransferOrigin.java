package ai.motoria.notary.domain;

/**
 * Where a transfer comes from (add-tramite-notarial-externo).
 */
public enum TransferOrigin {
    /** A completed visit of a listing of Motoria (add-citas-y-compraventa). */
    LISTING,
    /** The notary opened it for a vehicle that was not sold through Motoria: nothing of it is verified by Motoria. */
    EXTERNAL
}
