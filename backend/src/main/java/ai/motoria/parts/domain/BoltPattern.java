package ai.motoria.parts.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bolt pattern of a wheel or a car (add-accesorios-compatibles): number of bolts and pitch circle diameter in mm, e.g.
 * 6×139.7. Written «6x139.7», «6×139,7» or «6X139.7».
 */
public record BoltPattern(int bolts, BigDecimal pcd) {

    private static final Pattern TEXT = Pattern.compile("^\\s*(\\d{1,2})\\s*[xX×*]\\s*(\\d{2,3}(?:[.,]\\d)?)\\s*$");

    public BoltPattern {
        if (bolts < 3 || bolts > 10 || pcd == null || pcd.compareTo(new BigDecimal("80")) < 0
                || pcd.compareTo(new BigDecimal("250")) > 0) {
            throw new IllegalArgumentException("boltPattern");
        }
        pcd = pcd.setScale(1, RoundingMode.HALF_UP);
    }

    public static Optional<BoltPattern> parse(String value) {
        if (value == null) {
            return Optional.empty();
        }
        Matcher matcher = TEXT.matcher(value);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new BoltPattern(Integer.parseInt(matcher.group(1)),
                    new BigDecimal(matcher.group(2).replace(',', '.'))));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    /** «6x139.7» (the value of the «boltPattern» attribute of the wheels category). */
    public String code() {
        return bolts + "x" + pcd.stripTrailingZeros().toPlainString();
    }

    public boolean matches(BoltPattern other) {
        return other != null && bolts == other.bolts && pcd.compareTo(other.pcd) == 0;
    }
}
