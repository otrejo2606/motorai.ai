package ai.motoria.subscription.service;

import ai.motoria.common.port.AgencyPlanPort;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Agency plans from configuration (add-plan-maestro-comercial D5): {@code motoria.agency.plans} lists
 * {@code CODE:listings:price} separated by commas, for example {@code AGENCIA-10:10:19,AGENCIA-25:25:39}. Above the
 * largest plan the agency asks for a quote. During the pilot agencies publish for free; {@code active=false} shows the
 * table as «after the pilot».
 */
@ApplicationScoped
public class AgencyPlanCatalog implements AgencyPlanPort {

    @ConfigProperty(name = "motoria.agency.plans")
    Optional<String> raw;

    @ConfigProperty(name = "motoria.agency.plans.currency", defaultValue = "USD")
    String currency;

    @ConfigProperty(name = "motoria.agency.plans.active", defaultValue = "false")
    boolean active;

    @ConfigProperty(name = "motoria.agency.plans.contact-email")
    Optional<String> contactEmail;

    private volatile List<Plan> parsed;

    @Override
    public List<Plan> plans() {
        List<Plan> current = parsed;
        if (current == null) {
            current = parse(raw.orElse(""), currency);
            parsed = current;
        }
        return current;
    }

    public boolean active() {
        return active;
    }

    public String currency() {
        return currency;
    }

    public Optional<String> contactEmail() {
        return contactEmail.map(String::strip).filter(value -> value.contains("@"));
    }

    /** Above this many listings the agency asks for a quote (the largest plan); null without plans. */
    public Integer quoteAbove() {
        return plans().stream().map(Plan::maxListings).max(Integer::compare).orElse(null);
    }

    /** Invalid entries are skipped (and logged) so a typo never stops the application. */
    static List<Plan> parse(String value, String currency) {
        List<Plan> plans = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return List.of();
        }
        for (String entry : value.split(",")) {
            String[] parts = entry.strip().split(":");
            try {
                if (parts.length != 3 || parts[0].isBlank()) {
                    throw new IllegalArgumentException("expected CODE:listings:price");
                }
                int listings = Integer.parseInt(parts[1].strip());
                BigDecimal price = new BigDecimal(parts[2].strip());
                if (listings <= 0 || price.signum() < 0) {
                    throw new IllegalArgumentException("listings and price must be positive");
                }
                plans.add(new Plan(parts[0].strip().toUpperCase(Locale.ROOT), listings, price, currency));
            } catch (IllegalArgumentException exception) {
                Log.warnf("Agency plan '%s' ignored: %s", entry.strip(), exception.getMessage());
            }
        }
        plans.sort(Comparator.comparingInt(Plan::maxListings));
        return List.copyOf(plans);
    }
}
