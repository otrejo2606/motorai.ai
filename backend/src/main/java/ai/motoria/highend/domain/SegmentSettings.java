package ai.motoria.highend.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * The single row of rules of «Gama alta y colección» (add-gama-alta-coleccion), edited by ADMIN in the backoffice.
 * Defaults come from the migration; every change keeps who and when.
 */
@Entity
@Table(name = "segment_settings", schema = "highend")
public class SegmentSettings {

    public static final short SINGLETON = 1;

    @Id
    @Column(name = "id", nullable = false)
    private short id = SINGLETON;

    /** Make codes of the catalog (LAND-ROVER) or names (Land Rover): compared as slugs. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "premium_makes", nullable = false, columnDefinition = "jsonb")
    private List<String> premiumMakes = new ArrayList<>();

    /** Make and model as {@code MAKE:MODEL} (TOYOTA:LAND-CRUISER). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "model_rules", nullable = false, columnDefinition = "jsonb")
    private List<String> modelRules = new ArrayList<>();

    /** Words of a sport or luxury version (AMG, RS, S line, Raptor, Limited...). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "version_keywords", nullable = false, columnDefinition = "jsonb")
    private List<String> versionKeywords = new ArrayList<>();

    @Column(name = "price_rule_enabled", nullable = false)
    private boolean priceRuleEnabled = true;

    @Column(name = "price_threshold_crc", nullable = false, precision = 18, scale = 2)
    private BigDecimal priceThresholdCrc = new BigDecimal("35000000");

    /** Minimum age in years for the seller to mark a collection vehicle. */
    @Column(name = "collection_min_age_years", nullable = false)
    private int collectionMinAgeYears = 25;

    @Column(name = "deposit_amount_crc", nullable = false, precision = 18, scale = 2)
    private BigDecimal depositAmountCrc = new BigDecimal("500000");

    /** Deposit of a listing published in dollars. */
    @Column(name = "deposit_amount_usd", nullable = false, precision = 18, scale = 2)
    private BigDecimal depositAmountUsd = new BigDecimal("1000");

    @Column(name = "reservation_days", nullable = false)
    private int reservationDays = 7;

    /** An extended or specialist inspection shows its label during these days. */
    @Column(name = "inspection_valid_days", nullable = false)
    private int inspectionValidDays = 180;

    /**
     * Pending verification by the owner (add-gama-alta-coleccion, open question): note shown to sellers of collection
     * vehicles about special plates and the technical inspection (RTV). Empty until it is checked against an official
     * source; Motoria never states a legal regime that was not verified.
     */
    @Column(name = "legal_note", length = 1000)
    private String legalNote;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", nullable = false, length = 255)
    private String updatedBy;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected SegmentSettings() {
    }

    /** Defaults, used when the row is missing (never in a migrated database). */
    public static SegmentSettings defaults() {
        SegmentSettings settings = new SegmentSettings();
        settings.updatedAt = Instant.EPOCH;
        settings.updatedBy = "default";
        return settings;
    }

    public SegmentRuleSet ruleSet(BigDecimal usdCrcRate) {
        return new SegmentRuleSet(premiumMakes, modelRules, versionKeywords, priceRuleEnabled, priceThresholdCrc,
                usdCrcRate);
    }

    public record Change(List<String> premiumMakes, List<String> modelRules, List<String> versionKeywords,
                         boolean priceRuleEnabled, BigDecimal priceThresholdCrc, int collectionMinAgeYears,
                         BigDecimal depositAmountCrc, BigDecimal depositAmountUsd, int reservationDays,
                         int inspectionValidDays, String legalNote) {
    }

    public void change(Change change, String subject, Instant now) {
        premiumMakes = new ArrayList<>(SegmentRuleSet.clean(change.premiumMakes()));
        modelRules = new ArrayList<>(SegmentRuleSet.clean(change.modelRules()));
        versionKeywords = new ArrayList<>(SegmentRuleSet.clean(change.versionKeywords()));
        priceRuleEnabled = change.priceRuleEnabled();
        priceThresholdCrc = change.priceThresholdCrc();
        collectionMinAgeYears = change.collectionMinAgeYears();
        depositAmountCrc = change.depositAmountCrc();
        depositAmountUsd = change.depositAmountUsd();
        reservationDays = change.reservationDays();
        inspectionValidDays = change.inspectionValidDays();
        legalNote = change.legalNote() == null || change.legalNote().isBlank() ? null : change.legalNote().strip();
        updatedAt = now;
        updatedBy = subject;
    }

    public List<String> getPremiumMakes() {
        return List.copyOf(premiumMakes);
    }

    public List<String> getModelRules() {
        return List.copyOf(modelRules);
    }

    public List<String> getVersionKeywords() {
        return List.copyOf(versionKeywords);
    }

    public boolean isPriceRuleEnabled() {
        return priceRuleEnabled;
    }

    public BigDecimal getPriceThresholdCrc() {
        return priceThresholdCrc;
    }

    public int getCollectionMinAgeYears() {
        return collectionMinAgeYears;
    }

    public BigDecimal getDepositAmountCrc() {
        return depositAmountCrc;
    }

    public BigDecimal getDepositAmountUsd() {
        return depositAmountUsd;
    }

    /** The deposit is charged in the currency of the listing: colones, or dollars for a listing in dollars. */
    public Deposit depositFor(String listingCurrency) {
        return "USD".equals(listingCurrency) ? new Deposit(depositAmountUsd, "USD") : new Deposit(depositAmountCrc, "CRC");
    }

    public record Deposit(BigDecimal amount, String currency) {
    }

    public int getReservationDays() {
        return reservationDays;
    }

    public int getInspectionValidDays() {
        return inspectionValidDays;
    }

    public String getLegalNote() {
        return legalNote;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }
}
