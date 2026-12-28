package ai.motoria.financing.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * How the transfer (traspaso) of a used car is estimated, in colones (add-comparador-credito D4). Pure.
 *
 * <ul>
 *   <li>Base: the higher of the sale price and the fiscal value, when the fiscal value is known.</li>
 *   <li>Notary fees: the brackets of the «Tarifa General» (art. 74) that art. 82 of the reference tariff of the Colegio
 *   de Abogados applies to the transfer of vehicles (Decreto Ejecutivo 41457-JP, reformed by 43704-JP-MEIC: a reference
 *   tariff, of discretionary use), with its reference minimum; plus VAT on the fees.</li>
 *   <li>Transfer tax: a percentage of the base.</li>
 *   <li>Registry fees and stamps: a percentage of the base plus fixed amounts (estimates to confirm with the Registro
 *   Nacional).</li>
 * </ul>
 *
 * @param brackets each bracket charges {@code pct} on the part of the base up to {@code upTo}; the last one has no limit
 */
public record TransferTariff(
        LocalDate validFrom,
        String source,
        List<Bracket> brackets,
        BigDecimal minFee,
        BigDecimal vatPct,
        BigDecimal transferTaxPct,
        BigDecimal registryPct,
        BigDecimal registryFixed,
        BigDecimal stampsFixed) {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** @param upTo upper limit of the bracket in colones, or null for the last one */
    public record Bracket(BigDecimal upTo, BigDecimal pct) {
    }

    /** The estimate, in colones, with its parts. */
    public record Breakdown(BigDecimal base, BigDecimal notaryFees, BigDecimal notaryVat, BigDecimal transferTax,
                            BigDecimal registryAndStamps, BigDecimal total) {
    }

    public TransferTariff {
        brackets = List.copyOf(brackets);
    }

    /** Notary fees on a base, by brackets, never below the reference minimum. */
    public BigDecimal notaryFees(BigDecimal base) {
        BigDecimal fees = BigDecimal.ZERO;
        BigDecimal lower = BigDecimal.ZERO;
        for (Bracket bracket : brackets) {
            if (base.compareTo(lower) <= 0) {
                break;
            }
            BigDecimal upper = bracket.upTo() == null ? base : bracket.upTo().min(base);
            fees = fees.add(upper.subtract(lower).multiply(bracket.pct()).divide(HUNDRED, 2, RoundingMode.HALF_UP));
            if (bracket.upTo() == null) {
                break;
            }
            lower = bracket.upTo();
        }
        return fees.max(minFee).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * @param price      sale price in colones
     * @param fiscalValue the car's fiscal value in colones, or null when unknown
     */
    public Breakdown estimate(BigDecimal price, BigDecimal fiscalValue) {
        BigDecimal base = fiscalValue == null ? price : price.max(fiscalValue);
        BigDecimal fees = notaryFees(base);
        BigDecimal vat = percent(fees, vatPct);
        BigDecimal tax = percent(base, transferTaxPct);
        BigDecimal registry = percent(base, registryPct).add(nz(registryFixed)).add(nz(stampsFixed));
        BigDecimal total = fees.add(vat).add(tax).add(registry).setScale(0, RoundingMode.HALF_UP).setScale(2);
        return new Breakdown(base.setScale(2, RoundingMode.HALF_UP), fees, vat, tax, registry.setScale(2,
                RoundingMode.HALF_UP), total);
    }

    /** Brackets as text, e.g. {@code 11000000=2;16500000=1.5;33000000=1.25;*=1}, for storage. */
    public static String format(List<Bracket> brackets) {
        return brackets.stream()
                .map(b -> (b.upTo() == null ? "*" : b.upTo().stripTrailingZeros().toPlainString()) + "="
                        + b.pct().stripTrailingZeros().toPlainString())
                .collect(Collectors.joining(";"));
    }

    public static List<Bracket> parse(String text) {
        List<Bracket> brackets = new ArrayList<>();
        Arrays.stream(text.split(";")).map(String::trim).filter(part -> !part.isEmpty()).forEach(part -> {
            String[] pieces = part.split("=");
            brackets.add(new Bracket("*".equals(pieces[0].trim()) ? null : new BigDecimal(pieces[0].trim()),
                    new BigDecimal(pieces[1].trim())));
        });
        return brackets;
    }

    /** Brackets in order, with ascending limits and only the last one open; null when valid. */
    public static String problem(List<Bracket> brackets) {
        if (brackets == null || brackets.isEmpty()) {
            return "at least one bracket";
        }
        for (int i = 0; i < brackets.size(); i++) {
            Bracket bracket = brackets.get(i);
            boolean last = i == brackets.size() - 1;
            if (bracket.pct() == null || bracket.pct().signum() < 0 || bracket.pct().compareTo(HUNDRED) > 0) {
                return "each percentage between 0 and 100";
            }
            if (last != (bracket.upTo() == null)) {
                return "only the last bracket has no limit";
            }
            if (i > 0 && !last && bracket.upTo().compareTo(brackets.get(i - 1).upTo()) <= 0) {
                return "limits must ascend";
            }
            if (!last && bracket.upTo().signum() <= 0) {
                return "limits must be positive";
            }
        }
        return null;
    }

    private static BigDecimal percent(BigDecimal amount, BigDecimal pct) {
        return pct == null ? BigDecimal.ZERO.setScale(2)
                : amount.multiply(pct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
