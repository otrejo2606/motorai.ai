package ai.motoria.catalog.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Chooses the reference consumption of a vehicle among the rows of its model, by levels, from the most to the least
 * specific (add-costo-de-uso):
 * <ol>
 *   <li>{@code EXACT}: same year, displacement, fuel and transmission;</li>
 *   <li>{@code NO_TRANSMISSION}: same year, displacement and fuel;</li>
 *   <li>{@code NO_DISPLACEMENT}: same year and fuel;</li>
 *   <li>{@code NEAREST_YEAR}: the closest year within {@link #YEAR_WINDOW}, with the same cascade inside that year.</li>
 * </ol>
 * The rows left at the chosen level (the variants: drive, trims) are averaged; the drive of the vehicle narrows them
 * when some row has it. Nothing is ever estimated: without a row of the model and fuel there is no answer. Pure,
 * tested by {@code FuelEconomyMatcherTest}.
 */
public final class FuelEconomyMatcher {

    public static final int YEAR_WINDOW = 2;
    /** Two displacements are the same engine when they differ at most this much (1.8 L declared as 1798 cc). */
    static final int DISPLACEMENT_TOLERANCE_CC = 60;

    private static final Set<String> AUTOMATIC_FAMILY = Set.of("AUTOMATICA", "CVT", "DCT");
    private static final Set<String> ALL_WHEELS = Set.of("AWD", "4X4");

    public enum Level {
        EXACT,
        NO_TRANSMISSION,
        NO_DISPLACEMENT,
        NEAREST_YEAR
    }

    /** A row of {@code catalog.fuel_economy}. */
    public record Row(String modelKey, int modelYear, Integer displacementCc, String fuelType, String transmission,
                      String driveType, BigDecimal cityKml, BigDecimal highwayKml, BigDecimal combinedKml,
                      BigDecimal kwhPer100Km, String source, String sourceRef) {
    }

    /**
     * @param modelKeys      keys of the model from the name itself to its approximations
     *                       ({@link FuelEconomyKeys#candidateKeys}); only the first one is the model itself
     * @param fuelType       value of the catalog (GASOLINA, DIESEL, HIBRIDO...); null when not declared
     * @param transmission   value of the catalog (MANUAL, AUTOMATICA, CVT, DCT); null when not declared
     * @param driveType      value of the catalog (FWD, RWD, AWD, 4X4, 4X2); null when not declared
     */
    public record Query(List<String> modelKeys, int modelYear, Integer displacementCc, String fuelType,
                        String transmission, String driveType) {
    }

    /**
     * @param approximateModel the model was found by a shorter name than the one declared
     * @param referenceYear    year of the rows used (differs from the vehicle in NEAREST_YEAR)
     * @param variants         rows averaged
     */
    public record Match(Level level, boolean approximateModel, int referenceYear, int variants, BigDecimal cityKml,
                        BigDecimal highwayKml, BigDecimal combinedKml, BigDecimal kwhPer100Km, String fuelType,
                        String source, String sourceRef) {

        /** Anything but the very version: the portal says «versión aproximada». */
        public boolean approximate() {
            return level != Level.EXACT || approximateModel;
        }
    }

    private FuelEconomyMatcher() {
    }

    public static Optional<Match> match(Query query, List<Row> rows) {
        if (query == null || rows == null || rows.isEmpty() || query.modelKeys() == null) {
            return Optional.empty();
        }
        for (int index = 0; index < query.modelKeys().size(); index++) {
            String key = query.modelKeys().get(index);
            List<Row> ofModel = rows.stream().filter(row -> row.modelKey().equalsIgnoreCase(key)).toList();
            if (ofModel.isEmpty()) {
                continue;
            }
            for (int year : yearsByDistance(query.modelYear())) {
                List<Row> ofYear = ofFuel(ofModel.stream().filter(row -> row.modelYear() == year).toList(),
                        query.fuelType());
                if (ofYear.isEmpty()) {
                    continue;
                }
                return Optional.of(choose(query, ofYear, year, index > 0));
            }
        }
        return Optional.empty();
    }

    /** The year itself, then one year away (older first), then two. */
    static List<Integer> yearsByDistance(int year) {
        List<Integer> years = new ArrayList<>();
        years.add(year);
        for (int distance = 1; distance <= YEAR_WINDOW; distance++) {
            years.add(year - distance);
            years.add(year + distance);
        }
        return years;
    }

    /**
     * Rows of the declared fuel. Without a declared fuel, the rows of the most frequent fuel of that year (never a mix
     * of gasoline and hybrid figures).
     */
    private static List<Row> ofFuel(List<Row> rows, String fuelType) {
        if (rows.isEmpty()) {
            return rows;
        }
        if (fuelType != null) {
            return rows.stream().filter(row -> fuelType.equals(row.fuelType())).toList();
        }
        Map<String, Long> counts = new LinkedHashMap<>();
        rows.forEach(row -> counts.merge(row.fuelType(), 1L, Long::sum));
        String frequent = counts.entrySet().stream()
                .max(Map.Entry.<String, Long>comparingByValue().thenComparing(Map.Entry::getKey,
                        Comparator.reverseOrder()))
                .map(Map.Entry::getKey).orElseThrow();
        return rows.stream().filter(row -> frequent.equals(row.fuelType())).toList();
    }

    private static Match choose(Query query, List<Row> ofYear, int year, boolean approximateModel) {
        boolean electric = ofYear.stream().allMatch(row -> row.displacementCc() == null);
        List<Row> chosen = ofYear;
        Level level = Level.NO_DISPLACEMENT;
        List<Row> sameEngine = electric ? ofYear : query.displacementCc() == null ? List.of()
                : ofYear.stream().filter(row -> sameDisplacement(row.displacementCc(), query.displacementCc()))
                .toList();
        if (!sameEngine.isEmpty()) {
            chosen = sameEngine;
            level = Level.NO_TRANSMISSION;
            List<Row> sameTransmission = sameTransmission(sameEngine, query.transmission());
            if (!sameTransmission.isEmpty()) {
                chosen = sameTransmission;
                level = Level.EXACT;
            }
        }
        if (query.fuelType() == null && level == Level.EXACT) {
            // The fuel was guessed (the most frequent): never «the very version».
            level = Level.NO_TRANSMISSION;
        }
        if (year != query.modelYear()) {
            level = Level.NEAREST_YEAR;
        }
        if (query.driveType() != null) {
            List<Row> sameDrive = chosen.stream().filter(row -> query.driveType().equals(row.driveType())).toList();
            if (sameDrive.isEmpty()) {
                // The source does not always tell AWD from 4x4: all driven wheels against two driven wheels.
                boolean allWheels = ALL_WHEELS.contains(query.driveType());
                sameDrive = chosen.stream().filter(row -> row.driveType() != null
                        && ALL_WHEELS.contains(row.driveType()) == allWheels).toList();
            }
            if (!sameDrive.isEmpty()) {
                chosen = sameDrive;
            }
        }
        Row first = chosen.get(0);
        return new Match(level, approximateModel, year, chosen.size(), average(chosen, Row::cityKml),
                average(chosen, Row::highwayKml), average(chosen, Row::combinedKml),
                average(chosen, Row::kwhPer100Km), first.fuelType(), first.source(), first.sourceRef());
    }

    private static boolean sameDisplacement(Integer row, Integer declared) {
        return row != null && declared != null && Math.abs(row - declared) <= DISPLACEMENT_TOLERANCE_CC;
    }

    /**
     * Rows of the declared transmission: the very kind first; an automatic of any kind (the seller says «automático»
     * for a CVT too) otherwise. Empty without a declared transmission or without a row of it.
     */
    private static List<Row> sameTransmission(List<Row> rows, String transmission) {
        if (transmission == null) {
            return List.of();
        }
        List<Row> same = rows.stream().filter(row -> transmission.equals(row.transmission())).toList();
        if (!same.isEmpty() || !AUTOMATIC_FAMILY.contains(transmission)) {
            return same;
        }
        return rows.stream().filter(row -> row.transmission() != null && AUTOMATIC_FAMILY.contains(row.transmission()))
                .toList();
    }

    private static BigDecimal average(List<Row> rows, Function<Row, BigDecimal> value) {
        List<BigDecimal> present = rows.stream().map(value).filter(Objects::nonNull).toList();
        if (present.isEmpty()) {
            return null;
        }
        BigDecimal sum = present.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(present.size()), 1, RoundingMode.HALF_UP);
    }
}
