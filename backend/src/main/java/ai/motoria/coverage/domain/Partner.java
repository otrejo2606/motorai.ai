package ai.motoria.coverage.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.Objects;
import java.util.UUID;

/**
 * An insurer, warranty provider, bank or insurance broker (design D1 and D13). In the pilot the buyer reaches it
 * through WhatsApp or its portal with the request code; a BANK partner may point to a bank of the financing module.
 */
@Entity(name = "CoveragePartner")
@Table(name = "partner", schema = "coverage")
public class Partner extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private PartnerType type;

    @Column(name = "contact_email", length = 254)
    private String contactEmail;

    @Column(name = "whatsapp", length = 30)
    private String whatsapp;

    @Column(name = "portal_url", length = 500)
    private String portalUrl;

    @Column(name = "claims_channel", length = 200)
    private String claimsChannel;

    @Column(name = "bank_id")
    private UUID bankId;

    /** License of an insurance broker (design D13), shown to the client next to its name. */
    @Column(name = "license", length = 60)
    private String license;

    @Column(name = "demo", nullable = false)
    private boolean demo;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Partner() {
    }

    public static Partner create(String name, PartnerType type) {
        Partner partner = new Partner();
        partner.id = UUID.randomUUID();
        partner.type = Objects.requireNonNull(type);
        partner.active = true;
        partner.rename(name);
        return partner;
    }

    /** A BANK partner mirroring a bank of the financing module (created when its first credit request is seen). */
    public static Partner forBank(UUID bankId, String name) {
        Partner partner = create(name, PartnerType.BANK);
        partner.bankId = Objects.requireNonNull(bankId);
        return partner;
    }

    public void rename(String value) {
        String clean = value == null ? "" : value.strip();
        if (clean.length() < 2 || clean.length() > 120) {
            throw new IllegalArgumentException("A partner needs a name");
        }
        this.name = clean;
    }

    public void contact(String contactEmail, String whatsapp, String portalUrl, String claimsChannel) {
        if (portalUrl != null && !portalUrl.isBlank() && !portalUrl.strip().matches("(?i)^https?://\\S+$")) {
            throw new IllegalArgumentException("The portal must be an http or https address");
        }
        this.contactEmail = blankToNull(contactEmail);
        this.whatsapp = whatsapp == null ? null : blankToNull(whatsapp.replaceAll("[^0-9+]", ""));
        this.portalUrl = blankToNull(portalUrl);
        this.claimsChannel = blankToNull(claimsChannel);
    }

    public void license(String value) {
        String clean = blankToNull(value);
        if (clean != null && clean.length() > 60) {
            throw new IllegalArgumentException("The license has at most 60 characters");
        }
        this.license = clean;
    }

    public void markDemo(boolean demo) {
        this.demo = demo;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    /** An insurance broker also serves insurance (design D13): it places the policy with the insurer it chooses. */
    public boolean serves(CoverageProduct product) {
        return active && (product.partnerType() == type
                || (product == CoverageProduct.INSURANCE && type == PartnerType.INSURANCE_BROKER));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public PartnerType getType() {
        return type;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public String getWhatsapp() {
        return whatsapp;
    }

    public String getPortalUrl() {
        return portalUrl;
    }

    public String getClaimsChannel() {
        return claimsChannel;
    }

    public UUID getBankId() {
        return bankId;
    }

    public String getLicense() {
        return license;
    }

    public boolean isDemo() {
        return demo;
    }

    public boolean isActive() {
        return active;
    }
}
