package ai.motoria.inspection.domain;

/**
 * System of a diagnostic trouble code, given by its first letter: P powertrain, C chassis, B body, U network.
 */
public enum DtcSystem {
    POWERTRAIN,
    CHASSIS,
    BODY,
    NETWORK;

    public static DtcSystem ofLetter(char letter) {
        return switch (Character.toUpperCase(letter)) {
            case 'P' -> POWERTRAIN;
            case 'C' -> CHASSIS;
            case 'B' -> BODY;
            case 'U' -> NETWORK;
            default -> throw new IllegalArgumentException("Unknown DTC letter " + letter);
        };
    }
}
