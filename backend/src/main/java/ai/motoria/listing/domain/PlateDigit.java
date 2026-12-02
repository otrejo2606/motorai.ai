package ai.motoria.listing.domain;

/**
 * Last digit of the plate (add-busqueda-dinamica, design D6), used by the "placa termina en" filter because of the
 * driving restriction by plate in San José. Only the digit is kept in the listing: the full plate is never exposed in
 * the public search.
 */
public final class PlateDigit {

    private PlateDigit() {
    }

    /**
     * @return the last character of the plate when it is a digit from 0 to 9 (spaces and dashes at the end are
     * ignored), otherwise null
     */
    public static Integer lastDigit(String plate) {
        if (plate == null) {
            return null;
        }
        for (int index = plate.length() - 1; index >= 0; index--) {
            char current = plate.charAt(index);
            if (current == ' ' || current == '-') {
                continue;
            }
            if (current >= '0' && current <= '9') {
                return current - '0';
            }
            return null;
        }
        return null;
    }
}
