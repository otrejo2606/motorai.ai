package ai.motoria.bluebook.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.LocalDate;
import java.time.ZoneId;

/** Settings of the price guide (add-bluebook). */
@ApplicationScoped
public class BluebookSettings {

    @ConfigProperty(name = "motoria.bluebook.country", defaultValue = "CR")
    String country = "CR";

    @ConfigProperty(name = "motoria.bluebook.zone", defaultValue = "America/Costa_Rica")
    String zone = "America/Costa_Rica";

    /** Below this many priced listings the guide gives NO figure. */
    @ConfigProperty(name = "motoria.bluebook.min-sample", defaultValue = "5")
    int minSample = 5;

    @ConfigProperty(name = "motoria.bluebook.sample.medium", defaultValue = "15")
    int mediumSample = 15;

    @ConfigProperty(name = "motoria.bluebook.sample.high", defaultValue = "40")
    int highSample = 40;

    /** Below this many sold listings in the period the sold figures are not published. */
    @ConfigProperty(name = "motoria.bluebook.min-sold-sample", defaultValue = "3")
    int minSoldSample = 3;

    /** Days before the snapshot the sold figures cover. */
    @ConfigProperty(name = "motoria.bluebook.sold-period-days", defaultValue = "90")
    int soldPeriodDays = 90;

    /** A price outside median / factor to median * factor is dropped as a typing mistake; 1 or less: nothing is. */
    @ConfigProperty(name = "motoria.bluebook.outlier-factor", defaultValue = "4")
    double outlierFactor = 4;

    /** Public prices are rounded to a multiple of this many colones. */
    @ConfigProperty(name = "motoria.bluebook.round-to", defaultValue = "1000")
    int roundTo = 1000;

    /** Days of history the trend shows. */
    @ConfigProperty(name = "motoria.bluebook.trend.days", defaultValue = "180")
    int trendDays = 180;

    /** A snapshot up to this many days older than the day asked for still counts as "30 (or 90) days ago". */
    @ConfigProperty(name = "motoria.bluebook.trend.tolerance-days", defaultValue = "10")
    int trendToleranceDays = 10;

    @ConfigProperty(name = "motoria.bluebook.points.max", defaultValue = "150")
    int maxPoints = 150;

    /** Years around the year asked for whose listings are drawn in the scatter chart. */
    @ConfigProperty(name = "motoria.bluebook.points.year-window", defaultValue = "3")
    int yearWindow = 3;

    public String country() {
        return country;
    }

    public ZoneId zone() {
        return ZoneId.of(zone);
    }

    public LocalDate today() {
        return LocalDate.now(zone());
    }

    public int minSample() {
        return Math.max(2, minSample);
    }

    public int mediumSample() {
        return Math.max(minSample(), mediumSample);
    }

    public int highSample() {
        return Math.max(mediumSample(), highSample);
    }

    public int minSoldSample() {
        return Math.max(2, minSoldSample);
    }

    public int soldPeriodDays() {
        return Math.max(1, Math.min(soldPeriodDays, 365));
    }

    public double outlierFactor() {
        return outlierFactor;
    }

    public int roundTo() {
        return Math.max(1, roundTo);
    }

    public int trendDays() {
        return Math.max(30, Math.min(trendDays, 730));
    }

    public int trendToleranceDays() {
        return Math.max(0, Math.min(trendToleranceDays, 30));
    }

    public int maxPoints() {
        return Math.max(2, Math.min(maxPoints, 500));
    }

    public int yearWindow() {
        return Math.max(0, yearWindow);
    }
}
