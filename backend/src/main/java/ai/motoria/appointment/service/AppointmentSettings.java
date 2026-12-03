package ai.motoria.appointment.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Configuration of the appointment module (motoria.appointment.*). Defaults match application.properties so the test
 * profile needs no values.
 */
@ApplicationScoped
public class AppointmentSettings {

    @ConfigProperty(name = "motoria.appointment.country", defaultValue = "CR")
    String country;

    @ConfigProperty(name = "motoria.appointment.zone", defaultValue = "America/Costa_Rica")
    String zone;

    @ConfigProperty(name = "motoria.appointment.slot-minutes", defaultValue = "60")
    int slotMinutes;

    @ConfigProperty(name = "motoria.appointment.horizon-days", defaultValue = "14")
    int horizonDays;

    @ConfigProperty(name = "motoria.appointment.min-notice-hours", defaultValue = "24")
    int minNoticeHours;

    public String country() {
        return country;
    }

    public ZoneId zone() {
        return ZoneId.of(zone);
    }

    /** Between 15 minutes and 4 hours. */
    public int slotMinutes() {
        return Math.min(Math.max(slotMinutes, 15), 240);
    }

    public Duration slotLength() {
        return Duration.ofMinutes(slotMinutes());
    }

    /** How many days ahead the buyer can book, between 1 and 60. */
    public int horizonDays() {
        return Math.min(Math.max(horizonDays, 1), 60);
    }

    /** The earliest start a buyer may book now: Motoria needs notice to confirm. */
    public Instant earliestStart(Instant now) {
        return now.plus(Duration.ofHours(Math.max(minNoticeHours, 0)));
    }

    public LocalDate today(Instant now) {
        return now.atZone(zone()).toLocalDate();
    }
}
