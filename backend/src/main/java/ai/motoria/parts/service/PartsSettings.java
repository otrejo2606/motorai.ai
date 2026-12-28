package ai.motoria.parts.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;

/** Configuration of the marketplace «Accesorios y repuestos» (add-marketplace-accesorios). */
@ApplicationScoped
public class PartsSettings {

    /** What the commission is computed on: the products only (default) or products and services. */
    public enum CommissionBase {
        PRODUCTS,
        TOTAL
    }

    /** How often stores are paid: every half month (1-15 and 16-end, default) or every month. */
    public enum SettlementFrequency {
        SEMIMONTHLY,
        MONTHLY
    }

    @ConfigProperty(name = "motoria.parts.commission.default-pct", defaultValue = "10")
    BigDecimal defaultCommissionPct;

    @ConfigProperty(name = "motoria.parts.commission.base", defaultValue = "PRODUCTS")
    CommissionBase commissionBase;

    @ConfigProperty(name = "motoria.parts.partner-install-estimate", defaultValue = "30000")
    BigDecimal partnerInstallEstimate;

    @ConfigProperty(name = "motoria.parts.logo.max-bytes", defaultValue = "262144")
    int logoMaxBytes;

    @ConfigProperty(name = "motoria.parts.photo.max-bytes", defaultValue = "5242880")
    int photoMaxBytes;

    @ConfigProperty(name = "motoria.parts.import.max-rows", defaultValue = "500")
    int importMaxRows;

    @ConfigProperty(name = "motoria.parts.best-seller-days", defaultValue = "90")
    int bestSellerDays;

    @ConfigProperty(name = "motoria.parts.settlement.frequency", defaultValue = "SEMIMONTHLY")
    SettlementFrequency settlementFrequency;

    @ConfigProperty(name = "motoria.parts.order.confirm-hours", defaultValue = "24")
    int confirmHours;

    /** Hours an order to pay at the store holds the stock until the store confirms it. */
    @ConfigProperty(name = "motoria.parts.order.in-store-hold-hours", defaultValue = "12")
    int inStoreHoldHours;

    /** Orders to pay at the store a buyer may have open (reserved or confirmed), in all stores and in one store. */
    @ConfigProperty(name = "motoria.parts.order.max-open-in-store", defaultValue = "3")
    int maxOpenInStore;

    @ConfigProperty(name = "motoria.parts.order.max-open-in-store-per-store", defaultValue = "1")
    int maxOpenInStorePerStore;

    @ConfigProperty(name = "motoria.parts.order.return-days", defaultValue = "7")
    int returnDays;

    @ConfigProperty(name = "motoria.parts.order.max-items", defaultValue = "10")
    int maxItems;

    @ConfigProperty(name = "motoria.parts.time-zone", defaultValue = "America/Costa_Rica")
    String timeZone;

    public BigDecimal defaultCommissionPct() {
        return defaultCommissionPct;
    }

    public CommissionBase commissionBase() {
        return commissionBase;
    }

    public BigDecimal partnerInstallEstimate() {
        return partnerInstallEstimate;
    }

    public int logoMaxBytes() {
        return logoMaxBytes;
    }

    public int photoMaxBytes() {
        return photoMaxBytes;
    }

    public int importMaxRows() {
        return importMaxRows;
    }

    public int bestSellerDays() {
        return bestSellerDays;
    }

    public SettlementFrequency settlementFrequency() {
        return settlementFrequency;
    }

    public Duration confirmWindow() {
        return Duration.ofHours(confirmHours);
    }

    public Duration inStoreHold() {
        return Duration.ofHours(Math.max(inStoreHoldHours, 1));
    }

    public int maxOpenInStore() {
        return Math.max(maxOpenInStore, 1);
    }

    public int maxOpenInStorePerStore() {
        return Math.max(maxOpenInStorePerStore, 1);
    }

    public Duration returnWindow() {
        return Duration.ofDays(returnDays);
    }

    public int returnDays() {
        return returnDays;
    }

    public int maxItems() {
        return maxItems;
    }

    public ZoneId zone() {
        return ZoneId.of(timeZone);
    }

    public LocalDate today() {
        return LocalDate.now(zone());
    }

    /** For tests. */
    public static PartsSettings of(BigDecimal pct, CommissionBase base, BigDecimal estimate) {
        PartsSettings settings = new PartsSettings();
        settings.defaultCommissionPct = pct;
        settings.commissionBase = base;
        settings.partnerInstallEstimate = estimate;
        settings.logoMaxBytes = 262_144;
        settings.photoMaxBytes = 5_242_880;
        settings.importMaxRows = 500;
        settings.bestSellerDays = 90;
        settings.timeZone = "America/Costa_Rica";
        settings.settlementFrequency = SettlementFrequency.SEMIMONTHLY;
        settings.confirmHours = 24;
        settings.inStoreHoldHours = 12;
        settings.maxOpenInStore = 3;
        settings.maxOpenInStorePerStore = 1;
        settings.returnDays = 7;
        settings.maxItems = 10;
        return settings;
    }
}
