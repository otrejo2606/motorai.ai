package ai.motoria.catalog.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;

/**
 * Commercial make of the canonical catalog (V41 catalog.make). The code never changes: a rename only changes the name,
 * and a make that should no longer be offered is deactivated, never deleted.
 */
@Entity
@Table(name = "make", schema = "catalog")
public class CatalogMake extends AuditableEntity {

    @Id
    @Column(name = "code", nullable = false, length = 40)
    private String code;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "manufacturer_code", length = 40)
    private String manufacturerCode;

    @Column(name = "vehicle_types", nullable = false, length = 80)
    private String vehicleTypes;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 12)
    private CatalogEnums.Source source;

    @Column(name = "source_ref", length = 20)
    private String sourceRef;

    @Column(name = "active", nullable = false)
    private boolean active;

    /** add-logos-marcas: key of the logo in the public media bucket; null when the make has no logo. */
    @Column(name = "logo_key", length = 200)
    private String logoKey;

    /** image/svg+xml, image/png or image/webp; null when there is no logo. */
    @Column(name = "logo_content_type", length = 40)
    private String logoContentType;

    /** Whether the portal shows the logo; the ADMIN can withdraw it without deleting the file. */
    @Column(name = "logo_enabled", nullable = false)
    private boolean logoEnabled;

    @Column(name = "logo_updated_at")
    private Instant logoUpdatedAt;

    protected CatalogMake() {
    }

    /** New make created in Motoria by an ADMIN (or approved from a pending name). */
    public static CatalogMake create(String code, String name, String vehicleTypes) {
        CatalogMake make = new CatalogMake();
        make.code = Objects.requireNonNull(code);
        make.name = Objects.requireNonNull(name);
        make.vehicleTypes = Objects.requireNonNull(vehicleTypes);
        make.source = CatalogEnums.Source.MOTORIA;
        make.active = true;
        return make;
    }

    public void rename(String name) {
        this.name = Objects.requireNonNull(name);
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    /** Replaces the logo and shows it (an ADMIN uploads a logo to use it). */
    public void replaceLogo(String key, String contentType, Instant now) {
        this.logoKey = Objects.requireNonNull(key);
        this.logoContentType = Objects.requireNonNull(contentType);
        this.logoEnabled = true;
        this.logoUpdatedAt = now;
    }

    public void removeLogo(Instant now) {
        this.logoKey = null;
        this.logoContentType = null;
        this.logoEnabled = false;
        this.logoUpdatedAt = now;
    }

    /** Shows or withdraws the logo; a make without a logo cannot show one. */
    public void setLogoEnabled(boolean enabled, Instant now) {
        if (enabled && logoKey == null) {
            throw new IllegalStateException("The make has no logo");
        }
        this.logoEnabled = enabled;
        this.logoUpdatedAt = now;
    }

    public boolean hasLogo() {
        return logoKey != null;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getManufacturerCode() {
        return manufacturerCode;
    }

    public String getVehicleTypes() {
        return vehicleTypes;
    }

    public CatalogEnums.Source getSource() {
        return source;
    }

    public String getSourceRef() {
        return sourceRef;
    }

    public boolean isActive() {
        return active;
    }

    public String getLogoKey() {
        return logoKey;
    }

    public String getLogoContentType() {
        return logoContentType;
    }

    public boolean isLogoEnabled() {
        return logoEnabled;
    }

    public Instant getLogoUpdatedAt() {
        return logoUpdatedAt;
    }
}
