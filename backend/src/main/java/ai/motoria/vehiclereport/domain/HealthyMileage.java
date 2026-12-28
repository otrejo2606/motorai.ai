package ai.motoria.vehiclereport.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * «Kilometraje saludable» (add-informe-vehiculo, design D8): the range of mileage expected for the age of a vehicle and
 * where its mileage falls. The range comes from Motoria's own published and sold listings (10th, 50th and 90th
 * percentile of their kilometers per year of age), from the most specific group with enough vehicles to the most
 * general ({@link Basis}): same make, model and year; same body type and similar age; the whole segment. Without enough
 * listings it is a configured yearly average ({@link Basis#CONFIGURED_AVERAGE}: an ASSUMPTION to calibrate with real
 * data of Costa Rica, never an official statistic). Only Motoria's own data is used, never other sites'. The result
 * always says which group was used and how many vehicles were compared. SUSPICIOUSLY_LOW is a warning to verify the odometer, not a finding.
 */
public final class HealthyMileage {

    /** Half a year: a vehicle of the current model year has been on the road half a year on average. */
    public static final double MID_YEAR = 0.5;

    public enum Segment {
        CAR,
        MOTORCYCLE,
        COMMERCIAL;

        /** Segment of a listing category: motorcycles and ATVs, trucks and vans, and everything else with the cars. */
        public static Segment of(String category) {
            if ("MOTORCYCLE".equals(category) || "ATV".equals(category)) {
                return MOTORCYCLE;
            }
            if ("TRUCK".equals(category) || "VAN".equals(category)) {
                return COMMERCIAL;
            }
            return CAR;
        }
    }

    /** What the vehicle was compared with, from the most specific to the most general. */
    public enum Basis {
        /** Listings of the same make, model and model year. */
        MODEL_YEAR,
        /** Listings of the same body type (or segment, without a body type) and a similar age (one year around). */
        BODY_AGE,
        /** Every listing of the segment (cars, motorcycles, commercial), whatever its age. */
        SEGMENT,
        /** Not enough listings: the configured yearly average (an assumption, not a statistic). */
        CONFIGURED_AVERAGE
    }

    public enum Classification {
        /** Far below the range for a vehicle that is not new: worth verifying the odometer. */
        SUSPICIOUSLY_LOW,
        LOW,
        EXPECTED,
        HIGH
    }

    /** One vehicle of the sample: its age when the mileage was declared and that mileage. */
    public record Sample(double ageYears, int km) {
    }

    /** Kilometers per year of age: 10th percentile, median and 90th percentile. */
    public record Rates(double low, double median, double high, Basis basis, int sampleSize) {
    }

    public record BandPoint(int ageYears, long low, long median, long high) {
    }

    /**
     * @param classification null when the mileage or the model year is unknown
     * @param ageYears       age used for the range (model year to today, plus half a year); null without a model year
     */
    public record Assessment(Classification classification, Integer km, Double ageYears, Long low, Long median,
                             Long high, Rates rates, List<BandPoint> band) {
    }

    /**
     * @param averageKmPerYear configured yearly average of the segment (the assumption)
     * @param lowFactor        lower edge of the configured range, as a fraction of the average (0.5 = half)
     * @param highFactor       upper edge of the configured range, as a fraction of the average
     * @param minSample        vehicles needed to use the market sample
     * @param suspiciousFactor a mileage below this fraction of the lower edge is «sospechosamente bajo»
     * @param suspiciousMinAge years of age from which that warning applies (a nearly new vehicle is never suspicious)
     */
    public record Settings(double averageKmPerYear, double lowFactor, double highFactor, int minSample,
                           double suspiciousFactor, double suspiciousMinAge) {
    }

    private HealthyMileage() {
    }

    /** Age of a vehicle of {@code modelYear} in {@code year}: never less than half a year. */
    public static double age(int modelYear, int year) {
        return Math.max(0, year - modelYear) + MID_YEAR;
    }

    /**
     * Rates of a group of listings (10th percentile, median and 90th percentile of their kilometers per year of age);
     * empty when the group has fewer than {@code minSample} usable vehicles. Negative mileages are ignored.
     */
    public static java.util.Optional<Rates> fromSample(List<Sample> samples, int minSample, Basis basis) {
        List<Double> perYear = new ArrayList<>();
        if (samples != null) {
            for (Sample sample : samples) {
                if (sample != null && sample.km() >= 0 && sample.ageYears() >= MID_YEAR) {
                    perYear.add(sample.km() / sample.ageYears());
                }
            }
        }
        if (perYear.size() < Math.max(1, minSample)) {
            return java.util.Optional.empty();
        }
        perYear.sort(Double::compareTo);
        return java.util.Optional.of(new Rates(percentile(perYear, 0.10), percentile(perYear, 0.50),
                percentile(perYear, 0.90), basis, perYear.size()));
    }

    /**
     * The configured yearly average of the segment and its range (the assumption).
     *
     * @param available listings of the segment Motoria had (not enough to use them)
     */
    public static Rates configured(Settings settings, int available) {
        double average = Math.max(0, settings.averageKmPerYear());
        return new Rates(average * settings.lowFactor(), average, average * settings.highFactor(),
                Basis.CONFIGURED_AVERAGE, Math.max(0, available));
    }

    /**
     * @param km        mileage to place (declared or measured); null when unknown
     * @param modelYear null when unknown
     * @param year      current year
     * @param bandYears ages of the band to draw (0 to this many years, at least the age of the vehicle plus two)
     */
    public static Assessment assess(Integer km, Integer modelYear, int year, Rates rates, Settings settings,
                                    int bandYears) {
        if (modelYear == null) {
            return new Assessment(null, km, null, null, null, null, rates, band(rates, bandYears));
        }
        double age = age(modelYear, year);
        long low = Math.round(rates.low() * age);
        long median = Math.round(rates.median() * age);
        long high = Math.round(rates.high() * age);
        int lastAge = Math.max(bandYears, (int) Math.ceil(age) + 2);
        Classification classification = null;
        if (km != null && km >= 0) {
            boolean nearlyNew = age < 1;
            if (km > high) {
                classification = Classification.HIGH;
            } else if (nearlyNew || km >= low) {
                classification = Classification.EXPECTED;
            } else if (age >= settings.suspiciousMinAge() && km < low * settings.suspiciousFactor()) {
                classification = Classification.SUSPICIOUSLY_LOW;
            } else {
                classification = Classification.LOW;
            }
        }
        return new Assessment(classification, km, age, low, median, high, rates, band(rates, lastAge));
    }

    static List<BandPoint> band(Rates rates, int years) {
        List<BandPoint> band = new ArrayList<>();
        for (int age = 0; age <= Math.max(1, Math.min(years, 40)); age++) {
            band.add(new BandPoint(age, Math.round(rates.low() * age), Math.round(rates.median() * age),
                    Math.round(rates.high() * age)));
        }
        return band;
    }

    /** Linear interpolation between the closest ranks of a sorted list. */
    static double percentile(List<Double> sorted, double fraction) {
        if (sorted.isEmpty()) {
            return 0;
        }
        double position = fraction * (sorted.size() - 1);
        int lower = (int) Math.floor(position);
        int upper = (int) Math.ceil(position);
        double weight = position - lower;
        return sorted.get(lower) * (1 - weight) + sorted.get(upper) * weight;
    }
}
