package ai.motoria.ai.service;

import ai.motoria.ai.domain.BuyerPriority;
import ai.motoria.ai.domain.BuyerUsage;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/**
 * Validated criteria of the buyer assistant (add-comparador-precio, design D7). Enumeration codes of the listing
 * (body type, fuel, transmission, features) arrive already checked against the allowed pattern; an unknown code simply
 * matches nothing.
 *
 * @param budgetMax  highest price, in {@code currency}
 * @param budgetMin  lowest price; null for none
 * @param minYear    oldest model year; null for any
 * @param maxMileage most km; null for any
 * @param language   es or en, for the explanation
 */
public record BuyerProfile(
        BigDecimal budgetMax,
        BigDecimal budgetMin,
        String currency,
        BuyerUsage usage,
        Set<BuyerPriority> priorities,
        List<String> bodyTypes,
        List<String> fuels,
        List<String> transmissions,
        List<String> features,
        Integer minYear,
        Integer maxMileage,
        String language) {

    public BuyerProfile {
        priorities = priorities == null ? Set.of() : Set.copyOf(priorities);
        bodyTypes = bodyTypes == null ? List.of() : List.copyOf(bodyTypes);
        fuels = fuels == null ? List.of() : List.copyOf(fuels);
        transmissions = transmissions == null ? List.of() : List.copyOf(transmissions);
        features = features == null ? List.of() : List.copyOf(features);
        language = "en".equalsIgnoreCase(language) ? "en" : "es";
    }
}
