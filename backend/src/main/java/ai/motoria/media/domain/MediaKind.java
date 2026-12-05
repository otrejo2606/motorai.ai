package ai.motoria.media.domain;

/**
 * REGISTRY_PAGE_IMAGE is created by the server only: PNG render of a registry PDF page for the analyst view
 * (design D5: PDFs are never rendered in a third-party browser). NOTARY_DOCUMENT is a private document of a notary
 * application (add-inscripcion-notarios): PDF, JPEG or PNG; its PDF pages are rendered by the server as well.
 * INSPECTION_PHOTO is a photo captured by a partner operator during an inspection session (F2 design D10).
 */
public enum MediaKind {
    REGISTRY_DOCUMENT,
    LISTING_PHOTO,
    IDENTITY_DOCUMENT,
    REGISTRY_PAGE_IMAGE,
    NOTARY_DOCUMENT,
    INSPECTION_PHOTO;

    /**
     * Photos of a vehicle: they need a protocol slot, get a public copy without metadata and a perceptual hash.
     */
    public boolean isVehiclePhoto() {
        return this == LISTING_PHOTO || this == INSPECTION_PHOTO;
    }
}
