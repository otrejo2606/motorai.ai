package ai.motoria.listing.domain;

/**
 * Who sells (add-atajos-agencia-premium): a private person or a dealer (agency or concessionaire). Set when the
 * listing is created, from the DEALER role of the seller; never declared in the request.
 */
public enum SellerKind {
    PRIVATE,
    DEALER
}
