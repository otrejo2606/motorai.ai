package ai.motoria.garage.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.ZoneId;

/** Configuration of «Mi Garaje» (add-mi-garaje). */
@ApplicationScoped
public class GarageSettings {

    @ConfigProperty(name = "motoria.garage.country", defaultValue = "CR")
    String country;

    @ConfigProperty(name = "motoria.garage.max-cars", defaultValue = "10")
    int maxCars;

    /** Version of the text of the permission for reminders the person accepts (Ley 8968). */
    @ConfigProperty(name = "motoria.garage.reminders.consent-version", defaultValue = "2026-12")
    String consentVersion;

    /** Days before the insurance expiry when the reminder goes out (Plan maestro: 30). */
    @ConfigProperty(name = "motoria.garage.reminders.days-before", defaultValue = "30")
    int daysBefore;

    @ConfigProperty(name = "motoria.garage.reminders.batch", defaultValue = "200")
    int batch;

    @ConfigProperty(name = "motoria.garage.time-zone", defaultValue = "America/Costa_Rica")
    String timeZone;

    public String country() {
        return country;
    }

    public int maxCars() {
        return Math.max(1, maxCars);
    }

    public String consentVersion() {
        return consentVersion;
    }

    public int daysBefore() {
        return Math.max(1, daysBefore);
    }

    public int batch() {
        return Math.max(1, batch);
    }

    public ZoneId zone() {
        return ZoneId.of(timeZone);
    }
}
