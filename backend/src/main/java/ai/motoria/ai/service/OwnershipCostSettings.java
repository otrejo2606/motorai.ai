package ai.motoria.ai.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Configuration of «Costo de uso estimado» (add-costo-de-uso, block "running-costs" of application.properties). The
 * prices of fuel are NOT data of Motoria: the operator sets them (with the date they are in force and their source)
 * and they are empty by default, so no monthly cost is shown until someone sets them. The yearly distance is an
 * assumption, shown as such to the buyer.
 */
@ApplicationScoped
public class OwnershipCostSettings {

    @ConfigProperty(name = "motoria.running-costs.annual-km", defaultValue = "15000")
    int annualKm;

    @ConfigProperty(name = "motoria.running-costs.fuel-price.currency", defaultValue = "CRC")
    String currency;

    @ConfigProperty(name = "motoria.running-costs.fuel-price.gasoline")
    Optional<BigDecimal> gasoline;

    @ConfigProperty(name = "motoria.running-costs.fuel-price.diesel")
    Optional<BigDecimal> diesel;

    @ConfigProperty(name = "motoria.running-costs.fuel-price.electricity-kwh")
    Optional<BigDecimal> electricityKwh;

    @ConfigProperty(name = "motoria.running-costs.fuel-price.effective-date")
    Optional<LocalDate> effectiveDate;

    @ConfigProperty(name = "motoria.running-costs.fuel-price.source")
    Optional<String> source;

    public OwnershipCostCalculator.FuelPrices prices() {
        return new OwnershipCostCalculator.FuelPrices(Math.max(1, annualKm), currency, positive(gasoline),
                positive(diesel), positive(electricityKwh), effectiveDate.orElse(null),
                source.map(String::strip).filter(text -> !text.isEmpty()).orElse(null));
    }

    private static BigDecimal positive(Optional<BigDecimal> value) {
        return value.filter(price -> price.signum() > 0).orElse(null);
    }
}
