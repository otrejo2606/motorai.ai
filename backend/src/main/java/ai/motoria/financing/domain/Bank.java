package ai.motoria.financing.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

/** A partner bank or financial company (add-estudio-crediticio D1). Registered by ADMIN. */
@Entity
@Table(name = "bank", schema = "financing")
public class Bank extends AuditableEntity {

    @Id
    private UUID id;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "contact_email", length = 254)
    private String contactEmail;

    @Column(name = "website", length = 300)
    private String website;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Bank() {
    }

    public static Bank register(String name, String contactEmail, String website) {
        Bank bank = new Bank();
        bank.id = UUID.randomUUID();
        bank.active = true;
        bank.update(name, contactEmail, website, true);
        return bank;
    }

    public void update(String name, String contactEmail, String website, boolean active) {
        this.name = name;
        this.contactEmail = contactEmail;
        this.website = website;
        this.active = active;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public String getWebsite() {
        return website;
    }

    public boolean isActive() {
        return active;
    }
}
