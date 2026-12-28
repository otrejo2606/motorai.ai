package ai.motoria.parts.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What a store writes about a product (add-marketplace-accesorios). Prices in colones without decimals: {@code price}
 * per unit, {@code installPrice} per unit installed at the store, {@code alignmentPrice} per car (tires only),
 * {@code shippingPrice} per shipment. {@code tire} only in a category that uses the tire size; {@code attributes} are
 * already checked against the category schema. {@code warrantyMonths} null or 0: no declared warranty.
 */
public record OfferData(String category, ProductCondition condition, UUID brandId, String line, String sku,
                        TireSpec tire, Map<String, String> attributes, boolean universal, List<VehicleFit> compat,
                        List<String> photos, Integer warrantyMonths, BigDecimal price, int stock,
                        boolean installAtStore, boolean pickup, boolean shipping, BigDecimal installPrice,
                        BigDecimal alignmentPrice, BigDecimal shippingPrice, String province, String canton,
                        String description) {
}
