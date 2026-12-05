package ai.motoria.partner.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;
import java.time.Period;
import java.time.ZoneId;

/**
 * Configuration of the partner network (F2 design D7). Every value has a default so the tests start without it.
 */
@ApplicationScoped
public class PartnerSettings {

    @ConfigProperty(name = "motoria.partner.zone", defaultValue = "America/Costa_Rica")
    String zone;

    @ConfigProperty(name = "motoria.partner.booking.min-lead", defaultValue = "PT2H")
    Duration minLead;

    @ConfigProperty(name = "motoria.partner.booking.max-days-ahead", defaultValue = "30")
    int maxDaysAhead;

    @ConfigProperty(name = "motoria.partner.quality.window", defaultValue = "P30D")
    Period qualityWindow;

    @ConfigProperty(name = "motoria.partner.quality.max-rejected-ratio", defaultValue = "0.15")
    double maxRejectedRatio;

    @ConfigProperty(name = "motoria.partner.quality.min-sessions", defaultValue = "5")
    int minSessions;

    public ZoneId zone() {
        return ZoneId.of(zone);
    }

    public Duration minLead() {
        return minLead;
    }

    public int maxDaysAhead() {
        return maxDaysAhead;
    }

    public Period qualityWindow() {
        return qualityWindow;
    }

    public int qualityWindowDays() {
        return qualityWindow.getDays();
    }

    public double maxRejectedRatio() {
        return maxRejectedRatio;
    }

    public int minSessions() {
        return minSessions;
    }
}
