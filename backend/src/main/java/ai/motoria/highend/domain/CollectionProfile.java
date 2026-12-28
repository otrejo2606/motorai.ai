package ai.motoria.highend.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Data of a collection vehicle declared by the seller (add-gama-alta-coleccion): originality of engine, gearbox and
 * paint, level of restoration, condition and the owner's story. Chassis and VIN against the National Registry are
 * declared until the backoffice checks them ({@link RegistryMatch}).
 */
@Entity
@Table(name = "collection_profile", schema = "highend")
public class CollectionProfile extends AuditableEntity {

    @Id
    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Column(name = "engine_description", length = 160)
    private String engineDescription;

    @Column(name = "engine_original")
    private Boolean engineOriginal;

    /** Engine and chassis numbers match (matching numbers). */
    @Column(name = "numbers_matching")
    private Boolean numbersMatching;

    @Column(name = "gearbox_description", length = 160)
    private String gearboxDescription;

    @Column(name = "gearbox_original")
    private Boolean gearboxOriginal;

    @Column(name = "factory_paint")
    private Boolean factoryPaint;

    @Column(name = "paint_color", length = 80)
    private String paintColor;

    @Enumerated(EnumType.STRING)
    @Column(name = "restoration_level", nullable = false, length = 20)
    private RestorationLevel restorationLevel = RestorationLevel.ORIGINAL;

    @Column(name = "restoration_year")
    private Integer restorationYear;

    @Column(name = "condition_summary", length = 500)
    private String conditionSummary;

    @Column(name = "owners_count")
    private Integer ownersCount;

    @Column(name = "owner_story", length = 4000)
    private String ownerStory;

    @Enumerated(EnumType.STRING)
    @Column(name = "chassis_vin_status", nullable = false, length = 20)
    private RegistryMatch chassisVinStatus = RegistryMatch.DECLARED;

    @Column(name = "chassis_vin_checked_by", length = 255)
    private String chassisVinCheckedBy;

    @Column(name = "chassis_vin_checked_at")
    private Instant chassisVinCheckedAt;

    protected CollectionProfile() {
    }

    public static CollectionProfile create(UUID listingId) {
        CollectionProfile profile = new CollectionProfile();
        profile.listingId = listingId;
        return profile;
    }

    public record Declaration(String engineDescription, Boolean engineOriginal, Boolean numbersMatching,
                              String gearboxDescription, Boolean gearboxOriginal, Boolean factoryPaint,
                              String paintColor, RestorationLevel restorationLevel, Integer restorationYear,
                              String conditionSummary, Integer ownersCount, String ownerStory) {
    }

    /**
     * The seller's declaration; a change of what the registry checks sends chassis and VIN back to declared.
     *
     * @return whether anything of the declaration changed (an approved collection mark then goes back to review)
     */
    public boolean declare(Declaration declaration) {
        java.util.List<Object> before = declared();
        engineDescription = trim(declaration.engineDescription());
        engineOriginal = declaration.engineOriginal();
        numbersMatching = declaration.numbersMatching();
        gearboxDescription = trim(declaration.gearboxDescription());
        gearboxOriginal = declaration.gearboxOriginal();
        factoryPaint = declaration.factoryPaint();
        paintColor = trim(declaration.paintColor());
        restorationLevel = declaration.restorationLevel() == null ? RestorationLevel.ORIGINAL
                : declaration.restorationLevel();
        restorationYear = restorationLevel == RestorationLevel.ORIGINAL ? null : declaration.restorationYear();
        conditionSummary = trim(declaration.conditionSummary());
        ownersCount = declaration.ownersCount();
        ownerStory = trim(declaration.ownerStory());
        return !before.equals(declared());
    }

    private java.util.List<Object> declared() {
        return java.util.Arrays.asList(engineDescription, engineOriginal, numbersMatching, gearboxDescription,
                gearboxOriginal, factoryPaint, paintColor, restorationLevel, restorationYear, conditionSummary,
                ownersCount, ownerStory);
    }

    /** The backoffice compared chassis and VIN with the National Registry. */
    public void checkChassisVin(RegistryMatch result, String subject, Instant now) {
        if (result == null || result == RegistryMatch.DECLARED) {
            throw new IllegalArgumentException("Choose MATCHES or MISMATCH");
        }
        chassisVinStatus = result;
        chassisVinCheckedBy = subject;
        chassisVinCheckedAt = now;
    }

    private static String trim(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public UUID getListingId() {
        return listingId;
    }

    public String getEngineDescription() {
        return engineDescription;
    }

    public Boolean getEngineOriginal() {
        return engineOriginal;
    }

    public Boolean getNumbersMatching() {
        return numbersMatching;
    }

    public String getGearboxDescription() {
        return gearboxDescription;
    }

    public Boolean getGearboxOriginal() {
        return gearboxOriginal;
    }

    public Boolean getFactoryPaint() {
        return factoryPaint;
    }

    public String getPaintColor() {
        return paintColor;
    }

    public RestorationLevel getRestorationLevel() {
        return restorationLevel;
    }

    public Integer getRestorationYear() {
        return restorationYear;
    }

    public String getConditionSummary() {
        return conditionSummary;
    }

    public Integer getOwnersCount() {
        return ownersCount;
    }

    public String getOwnerStory() {
        return ownerStory;
    }

    public RegistryMatch getChassisVinStatus() {
        return chassisVinStatus;
    }

    public String getChassisVinCheckedBy() {
        return chassisVinCheckedBy;
    }

    public Instant getChassisVinCheckedAt() {
        return chassisVinCheckedAt;
    }
}
