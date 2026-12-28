package ai.motoria.parts.service;

import ai.motoria.common.domain.TireSize;
import ai.motoria.parts.domain.BoltPattern;
import ai.motoria.parts.domain.FitStatus;
import ai.motoria.parts.domain.PartOffer;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Whether an offer fits a vehicle (add-accesorios-compatibles). Pure: no database, no clock. The rules, in order:
 * <ol>
 *     <li>Traction the offer needs (4x4, 4x4 with low range, AWD or 4x4) against the vehicle's drivetrain.</li>
 *     <li>Body types the offer is made for against the vehicle's body type.</li>
 *     <li>Tires: same size fits; same rim and an overall diameter within {@value #MAX_TIRE_DIFF_PCT} % fits with a
 *     note (difference in mm and how much the speedometer reads lower or higher); another rim or more difference
 *     does not fit.</li>
 *     <li>Wheels with a bolt pattern: the pattern must match; a larger center bore fits with a hub-centric ring, a
 *     smaller one does not fit; another diameter than the car's rim fits with a note (other tires) and an offset out of
 *     the factory range fits with a note.</li>
 *     <li>Anything else: universal products fit; otherwise the make/model/years the store declared.</li>
 *     <li>A note of the store turns a fit into a fit with a note.</li>
 * </ol>
 * Missing data never becomes a fit: the verdict is {@link FitStatus#UNKNOWN} («Confirme con la tienda»).
 */
public final class CompatibilityEngine {

    /** Overall diameter difference (%) still accepted for a tire of another size on the same rim. */
    public static final double MAX_TIRE_DIFF_PCT = 4.0;
    private static final BigDecimal BORE_TOLERANCE = new BigDecimal("0.1");
    private static final double MM_PER_INCH = 25.4;

    private CompatibilityEngine() {
    }

    /**
     * What is known of the vehicle; any field may be null.
     *
     * @param drivetrain   FWD, RWD, AWD, FOUR_WD or FOUR_WD_NO_LOW
     * @param bodyType     body type code of the listing (SUV, PICKUP…)
     * @param centerBoreMm center bore of the hub
     */
    public record Vehicle(String makeCode, String modelCode, Integer year, String drivetrain, String bodyType,
                          TireSize tireSize, BoltPattern boltPattern, BigDecimal centerBoreMm, Integer offsetMin,
                          Integer offsetMax) {
    }

    /** A reason of the verdict, as a code and its values (the portal writes the sentence). */
    public record Reason(String code, List<String> values) {

        static Reason of(String code, Object... values) {
            List<String> texts = new ArrayList<>();
            for (Object value : values) {
                texts.add(value instanceof BigDecimal number ? number.stripTrailingZeros().toPlainString()
                        : String.valueOf(value));
            }
            return new Reason(code, List.copyOf(texts));
        }
    }

    public record Verdict(FitStatus status, List<Reason> reasons) {

        public boolean shown() {
            return status == FitStatus.FITS || status == FitStatus.FITS_WITH_NOTE;
        }

        /** Unknown only because the store did not declare any vehicle (not worth showing on «Para su carro»). */
        public boolean undeclared() {
            return status == FitStatus.UNKNOWN && reasons.stream().allMatch(r -> r.code().equals("NOT_DECLARED"));
        }
    }

    /**
     * @param wheel whether the offer is a wheel (rim) of the wheels category or one of its children
     */
    public static Verdict check(Vehicle car, PartOffer offer, boolean wheel) {
        List<Reason> fits = new ArrayList<>();
        List<Reason> notes = new ArrayList<>();
        List<Reason> blocks = new ArrayList<>();
        List<Reason> unknown = new ArrayList<>();

        if (offer.getRequiredDrive() != null) {
            if (car.drivetrain() == null) {
                unknown.add(Reason.of("DRIVE_UNKNOWN", offer.getRequiredDrive().name()));
            } else if (offer.getRequiredDrive().satisfiedBy(car.drivetrain())) {
                fits.add(Reason.of("DRIVE_OK", offer.getRequiredDrive().name()));
            } else {
                blocks.add(Reason.of("REQUIRES_" + offer.getRequiredDrive().name(), car.drivetrain()));
            }
        }
        if (!offer.getBodyTypes().isEmpty()) {
            if (car.bodyType() == null) {
                unknown.add(Reason.of("BODY_UNKNOWN", String.join(",", offer.getBodyTypes())));
            } else if (!offer.getBodyTypes().contains(car.bodyType().toUpperCase(Locale.ROOT))) {
                blocks.add(Reason.of("BODY_TYPE", car.bodyType(), String.join(",", offer.getBodyTypes())));
            }
        }

        BoltPattern wheelPattern = wheel ? BoltPattern.parse(offer.getAttributes().get("boltPattern")).orElse(null)
                : null;
        if (offer.getTire() != null) {
            tire(car, offer.getTire().size(), fits, notes, blocks, unknown);
        } else if (wheelPattern != null) {
            wheel(car, offer, wheelPattern, fits, notes, blocks, unknown);
        } else {
            declared(car, offer, fits, blocks, unknown);
        }

        if (offer.getFitNote() != null) {
            notes.add(Reason.of("STORE_NOTE", offer.getFitNote()));
        }
        if (!blocks.isEmpty()) {
            return new Verdict(FitStatus.NO_FIT, List.copyOf(blocks));
        }
        if (!unknown.isEmpty()) {
            List<Reason> all = new ArrayList<>(unknown);
            all.addAll(notes);
            return new Verdict(FitStatus.UNKNOWN, List.copyOf(all));
        }
        if (!notes.isEmpty()) {
            List<Reason> all = new ArrayList<>(notes);
            all.addAll(fits);
            return new Verdict(FitStatus.FITS_WITH_NOTE, List.copyOf(all));
        }
        return new Verdict(FitStatus.FITS, List.copyOf(fits));
    }

    private static void tire(Vehicle car, TireSize size, List<Reason> fits, List<Reason> notes, List<Reason> blocks,
                             List<Reason> unknown) {
        TireSize own = car.tireSize();
        if (own == null) {
            unknown.add(Reason.of("TIRE_SIZE_UNKNOWN"));
            return;
        }
        if (own.equals(size)) {
            fits.add(Reason.of("SAME_TIRE_SIZE", own.label()));
            return;
        }
        if (own.rim() != size.rim()) {
            blocks.add(Reason.of("TIRE_RIM", size.rim(), own.rim()));
            return;
        }
        double ownDiameter = diameterMm(own);
        double diameter = diameterMm(size);
        double diffPct = (diameter - ownDiameter) / ownDiameter * 100;
        if (Math.abs(diffPct) > MAX_TIRE_DIFF_PCT) {
            blocks.add(Reason.of("TIRE_TOO_DIFFERENT", oneDecimal(Math.abs(diffPct)), own.label()));
            return;
        }
        // The speedometer reads the car's real speed × own / new diameter: lower with a larger tire.
        double speedometer = (1 - ownDiameter / diameter) * 100;
        notes.add(Reason.of("TIRE_SIZE_DIFF", Math.round(diameter - ownDiameter), oneDecimal(speedometer),
                own.label()));
    }

    private static void wheel(Vehicle car, PartOffer offer, BoltPattern pattern, List<Reason> fits,
                              List<Reason> notes, List<Reason> blocks, List<Reason> unknown) {
        if (car.boltPattern() == null) {
            unknown.add(Reason.of("BOLT_PATTERN_UNKNOWN", pattern.code()));
            return;
        }
        if (!pattern.matches(car.boltPattern())) {
            blocks.add(Reason.of("BOLT_PATTERN", pattern.code(), car.boltPattern().code()));
            return;
        }
        fits.add(Reason.of("BOLT_PATTERN_OK", pattern.code()));
        BigDecimal bore = number(offer.getAttributes().get("centerBore"));
        if (bore == null || car.centerBoreMm() == null) {
            unknown.add(Reason.of("CENTER_BORE_UNKNOWN"));
        } else if (bore.compareTo(car.centerBoreMm().subtract(BORE_TOLERANCE)) < 0) {
            blocks.add(Reason.of("CENTER_BORE_SMALL", bore, car.centerBoreMm()));
        } else if (bore.compareTo(car.centerBoreMm().add(BORE_TOLERANCE)) > 0) {
            notes.add(Reason.of("CENTER_RING", bore, car.centerBoreMm()));
        } else {
            fits.add(Reason.of("CENTER_BORE_OK", bore));
        }
        BigDecimal diameter = number(offer.getAttributes().get("rimDiameter"));
        if (diameter != null && car.tireSize() != null && diameter.intValue() != car.tireSize().rim()) {
            notes.add(Reason.of("RIM_DIAMETER", diameter.intValue(), car.tireSize().rim()));
        }
        BigDecimal offset = number(offer.getAttributes().get("offset"));
        if (offset != null && car.offsetMin() != null && car.offsetMax() != null
                && (offset.intValue() < car.offsetMin() || offset.intValue() > car.offsetMax())) {
            notes.add(Reason.of("OFFSET_OUT", offset.intValue(), car.offsetMin(), car.offsetMax()));
        }
    }

    private static void declared(Vehicle car, PartOffer offer, List<Reason> fits, List<Reason> blocks,
                                 List<Reason> unknown) {
        if (offer.isUniversal()) {
            fits.add(Reason.of("UNIVERSAL"));
            return;
        }
        if (offer.getCompat().isEmpty()) {
            unknown.add(Reason.of("NOT_DECLARED"));
            return;
        }
        if (car.makeCode() == null) {
            unknown.add(Reason.of("VEHICLE_UNKNOWN"));
            return;
        }
        if (offer.fits(car.makeCode(), car.modelCode(), car.year())) {
            fits.add(Reason.of("DECLARED_FIT"));
            return;
        }
        boolean sameMake = offer.getCompat().stream().anyMatch(fit -> fit.make().equalsIgnoreCase(car.makeCode()));
        if (sameMake && car.modelCode() == null) {
            unknown.add(Reason.of("VEHICLE_UNKNOWN"));
            return;
        }
        blocks.add(Reason.of("NOT_FOR_MODEL"));
    }

    /** Overall diameter of a tire: rim + 2 × sidewall (width × profile). */
    static double diameterMm(TireSize size) {
        return size.rim() * MM_PER_INCH + 2 * size.width() * size.profile() / 100.0;
    }

    private static BigDecimal oneDecimal(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP);
    }

    static BigDecimal number(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(value.strip().replace(',', '.'));
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
