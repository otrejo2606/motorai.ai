package ai.motoria.notary.domain;

import java.util.regex.Pattern;

/**
 * Identity document of the notary (Costa Rica): cedula de identidad (9 digits, the first one from 1 to 9) or DIMEX
 * (11 or 12 digits). Validated after removing everything but letters and digits.
 */
public enum NotaryIdType {
    NATIONAL_ID(Pattern.compile("[1-9][0-9]{8}")),
    RESIDENT_ID(Pattern.compile("[0-9]{11,12}"));

    private final Pattern pattern;

    NotaryIdType(Pattern pattern) {
        this.pattern = pattern;
    }

    public boolean accepts(String normalizedNumber) {
        return normalizedNumber != null && pattern.matcher(normalizedNumber).matches();
    }
}
