package ai.motoria.carservice.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Amounts of a booking, always computed by the server (design D3). The discount of a pack or of a seller is a
 * percentage of the service price (not of the surcharge) and Motoria absorbs it from its commission: the partner
 * receives the price plus the surcharge minus the commission at the full price ({@code partnerPayout}), the same as
 * without the discount; {@code commission} is what Motoria keeps (it may be negative when the discount is larger).
 *
 * @param discountReason PACK, SELLER or null
 */
public record PriceBreakdown(BigDecimal price, BigDecimal surcharge, BigDecimal discount, String discountReason,
                             BigDecimal total, BigDecimal commissionPct, BigDecimal commissionGross,
                             BigDecimal commission, BigDecimal partnerPayout) {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    public static final BigDecimal MAX_DISCOUNT_PCT = new BigDecimal("25");

    public static PriceBreakdown of(BigDecimal price, BigDecimal surcharge, BigDecimal discountPct,
                                    String discountReason, BigDecimal commissionPct) {
        Objects.requireNonNull(price);
        BigDecimal extra = surcharge == null ? BigDecimal.ZERO : surcharge;
        BigDecimal pct = discountPct == null ? BigDecimal.ZERO : discountPct;
        if (price.signum() < 0 || extra.signum() < 0 || pct.signum() < 0 || pct.compareTo(MAX_DISCOUNT_PCT) > 0
                || commissionPct == null || commissionPct.signum() < 0 || commissionPct.compareTo(HUNDRED) > 0) {
            throw new IllegalArgumentException("amounts");
        }
        BigDecimal base = price.add(extra);
        BigDecimal discount = percent(price, pct);
        BigDecimal gross = percent(base, commissionPct);
        return new PriceBreakdown(money(price), money(extra), discount, discount.signum() > 0 ? discountReason : null,
                money(base.subtract(discount)), commissionPct.setScale(2, RoundingMode.HALF_UP), gross,
                gross.subtract(discount), money(base.subtract(gross)));
    }

    static BigDecimal percent(BigDecimal amount, BigDecimal pct) {
        return amount.multiply(pct).divide(HUNDRED, 0, RoundingMode.HALF_UP).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
