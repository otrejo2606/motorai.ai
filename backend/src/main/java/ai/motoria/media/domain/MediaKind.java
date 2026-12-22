package ai.motoria.media.domain;

/**
 * REGISTRY_PAGE_IMAGE is created by the server only: PNG render of a registry PDF page for the analyst view
 * (design D5: PDFs are never rendered in a third-party browser). NOTARY_DOCUMENT is a private document of a notary
 * application (add-inscripcion-notarios): PDF, JPEG or PNG; its PDF pages are rendered by the server as well.
 * INSPECTION_PHOTO is a photo captured by a partner operator during an inspection session (F2 design D10).
 * SERVICE_PHOTO is a private photo of a damage a customer attaches to a quote request for body shops
 * (add-servicios-carro): JPEG or PNG, never public; only the customer and the partners the request was sent to read it,
 * through short-lived URLs the services module asks for.
 */
public enum MediaKind {
    REGISTRY_DOCUMENT,
    LISTING_PHOTO,
    IDENTITY_DOCUMENT,
    REGISTRY_PAGE_IMAGE,
    NOTARY_DOCUMENT,
    INSPECTION_PHOTO,
    SERVICE_PHOTO;

    /**
     * Photos of a vehicle: they need a protocol slot, get a public copy without metadata and a perceptual hash.
     */
    public boolean isVehiclePhoto() {
        return this == LISTING_PHOTO || this == INSPECTION_PHOTO;
    }

    /**
     * Private photos that people other than the uploader see (the partners a quote request is sent to): only a
     * re-encoded copy without EXIF/GPS is kept, the uploaded original is discarded (security audit S2).
     */
    public boolean isSharedPrivatePhoto() {
        return this == SERVICE_PHOTO;
    }
}
