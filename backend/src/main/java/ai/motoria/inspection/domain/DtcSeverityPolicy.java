package ai.motoria.inspection.domain;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Motoria's own severity rules for a code (add-lectura-obd, design D3). The catalog severity wins when the catalog
 * has one; otherwise the first rule of the table that matches the code decides, and a code no rule covers takes the
 * configured default (MEDIUM). Then the state caps it: a PENDING code is at most LOW and a HISTORY code is INFO.
 *
 * <table>
 * <tr><th>Rule</th><th>Codes</th><th>Severity</th></tr>
 * <tr><td>AIRBAG</td><td>B00xx (restraint system, air bags)</td><td>CRITICAL</td></tr>
 * <tr><td>MISFIRE</td><td>P0300-P030F, P0310-P0312 (misfire)</td><td>HIGH</td></tr>
 * <tr><td>CHASSIS</td><td>C0xxx (brakes, ABS, stability, steering)</td><td>HIGH</td></tr>
 * <tr><td>NETWORK</td><td>U0xxx (communication between modules)</td><td>MEDIUM</td></tr>
 * <tr><td>EMISSIONS</td><td>P013x-P017x (oxygen sensors, fuel trim) and P04xx (EGR, catalyst, EVAP)</td><td>MEDIUM</td></tr>
 * <tr><td>MANUFACTURER</td><td>P1xxx, P3xxx, B1-B3, C1-C3, U1-U3 without catalog description</td><td>MEDIUM</td></tr>
 * </table>
 *
 * OBD-I codes belong to each make: only the catalog severity or the default applies to them.
 */
public final class DtcSeverityPolicy {

    public static final String RULE_CATALOG = "CATALOG";
    public static final String RULE_DEFAULT = "DEFAULT";
    public static final String RULE_MANUFACTURER = "MANUFACTURER";

    record Rule(String key, Pattern pattern, DtcSeverity severity) {
    }

    static final List<Rule> RULES = List.of(
            new Rule("AIRBAG", Pattern.compile("B00[0-9A-F]{2}"), DtcSeverity.CRITICAL),
            new Rule("MISFIRE", Pattern.compile("P030[0-9A-F]|P031[0-2]"), DtcSeverity.HIGH),
            new Rule("CHASSIS", Pattern.compile("C0[0-9A-F]{3}"), DtcSeverity.HIGH),
            new Rule("NETWORK", Pattern.compile("U0[0-9A-F]{3}"), DtcSeverity.MEDIUM),
            new Rule("EMISSIONS", Pattern.compile("P01[3-7][0-9A-F]|P04[0-9A-F]{2}"), DtcSeverity.MEDIUM));

    private DtcSeverityPolicy() {
    }

    /** Severity and the rule that decided it. */
    public record Result(DtcSeverity severity, String rule) {
    }

    /**
     * @param catalogSeverity severity of the catalog entry, null when the code is not in the catalog or has none
     * @param catalogued      the catalog has a description for the code
     * @param fallback        severity of a code no rule covers
     */
    public static Result evaluate(String code, ObdCodeStatus status, DtcSeverity catalogSeverity, boolean catalogued,
                                  DtcSeverity fallback) {
        Result base = base(code, catalogSeverity, catalogued, fallback);
        DtcSeverity severity = base.severity();
        if (status == ObdCodeStatus.PENDING) {
            severity = severity.atMost(DtcSeverity.LOW);
        } else if (status == ObdCodeStatus.HISTORY) {
            severity = DtcSeverity.INFO;
        }
        return new Result(severity, base.rule());
    }

    private static Result base(String code, DtcSeverity catalogSeverity, boolean catalogued, DtcSeverity fallback) {
        if (catalogSeverity != null) {
            return new Result(catalogSeverity, RULE_CATALOG);
        }
        boolean obd2 = DtcCode.OBD2.matcher(code).matches();
        if (obd2) {
            for (Rule rule : RULES) {
                if (rule.pattern().matcher(code).matches()) {
                    return new Result(rule.severity(), rule.key());
                }
            }
        }
        if (!catalogued && DtcCode.isManufacturerSpecific(code)) {
            return new Result(DtcSeverity.MEDIUM, RULE_MANUFACTURER);
        }
        return new Result(fallback == null ? DtcSeverity.MEDIUM : fallback, RULE_DEFAULT);
    }
}
