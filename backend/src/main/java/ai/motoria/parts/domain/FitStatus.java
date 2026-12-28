package ai.motoria.parts.domain;

/**
 * Whether an offer fits a vehicle (add-accesorios-compatibles): it fits (green), it fits with a note (amber: a note of
 * the store, a center ring, a tire one size larger…), it does not fit (red, with the reason) or the data is not enough
 * to say (grey: «Confirme con la tienda»).
 */
public enum FitStatus {
    FITS,
    FITS_WITH_NOTE,
    NO_FIT,
    UNKNOWN
}
