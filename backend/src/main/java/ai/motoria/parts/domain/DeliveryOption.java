package ai.motoria.parts.domain;

/**
 * How the buyer gets the products: installed at the store, picked up, shipped, or picked up for an installation at an
 * independent partner workshop (that appointment and its payment stay outside the order).
 */
public enum DeliveryOption {
    STORE_INSTALL,
    PICKUP,
    SHIPPING,
    PARTNER_WORKSHOP
}
