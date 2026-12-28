package ai.motoria.ai.service;

import ai.motoria.ai.domain.PriceFactorCode;

import java.math.BigDecimal;

/**
 * One factor of a fair price (add-comparador-precio, design D4).
 *
 * @param impact       signed fraction of the price for this listing against the typical comparable (0.05 = 5 % more);
 *                     null for factors that only describe the data
 * @param subjectValue value of this listing (km, year, features, damages), when it applies
 * @param marketValue  median of the comparables for the same value, when it applies
 * @param count        how many listings or prices the factor refers to, when it applies
 */
public record PriceFactor(
        PriceFactorCode code,
        BigDecimal impact,
        BigDecimal subjectValue,
        BigDecimal marketValue,
        Integer count) {
}
