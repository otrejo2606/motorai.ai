package ai.motoria.parts.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Product brand of the marketplace (add-marketplace-accesorios). Its logo, uploaded from the backoffice and stored in the
 * public bucket, is only used to identify the products (nominative use); {@code logoEnabled} withdraws it without
 * deleting it. Without a logo the portal shows the name.
 */
@Entity
@Table(name = "brand", schema = "parts")
public class PartBrand extends AuditableEntity {

    @Id
    private UUID id;

    @Column(name = "name", nullable = false, length = 60)
    private String name;

    @Column(name = "slug", nullable = false, length = 60)
    private String slug;

    @Column(name = "logo_url", length = 500)
    private String logoUrl;

    @Column(name = "logo_content_type", length = 30)
    private String logoContentType;

    @Column(name = "logo_enabled", nullable = false)
    private boolean logoEnabled;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PartBrand() {
    }

    public static PartBrand create(String name, int sortOrder) {
        PartBrand brand = new PartBrand();
        brand.id = UUID.randomUUID();
        brand.rename(name);
        brand.active = true;
        brand.sortOrder = sortOrder;
        return brand;
    }

    public void rename(String value) {
        String clean = Objects.requireNonNull(value).strip();
        if (clean.isEmpty() || clean.length() > 60) {
            throw new IllegalArgumentException("Invalid brand name");
        }
        this.name = clean;
        this.slug = slugOf(clean);
    }

    public void update(boolean active, int sortOrder) {
        this.active = active;
        this.sortOrder = sortOrder;
    }

    public void attachLogo(String url, String contentType) {
        this.logoUrl = Objects.requireNonNull(url);
        this.logoContentType = Objects.requireNonNull(contentType);
        this.logoEnabled = true;
    }

    /** Shows or withdraws the logo; it can only be shown once uploaded. */
    public void enableLogo(boolean enabled) {
        if (enabled && logoUrl == null) {
            throw new IllegalStateException("The brand has no logo");
        }
        this.logoEnabled = enabled;
    }

    /** The public URL of the logo when it is shown, otherwise null. */
    public String shownLogo() {
        return logoEnabled ? logoUrl : null;
    }

    public static String slugOf(String name) {
        String ascii = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String slug = ascii.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return slug.isEmpty() ? "marca" : slug;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public String getLogoContentType() {
        return logoContentType;
    }

    public boolean isLogoEnabled() {
        return logoEnabled;
    }

    public boolean isActive() {
        return active;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
