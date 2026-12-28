package ai.motoria.notary.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Evidence that a party ACCEPTED a version of the draft with a one-time code (add-modulo-notarios D2). It is NOT a
 * signature (Ley 8454 gives legal equivalence only to the certified digital signature). A new version sent to the
 * parties invalidates it; it is never deleted.
 */
@Entity
@Table(name = "draft_acceptance", schema = "notary")
public class DraftAcceptance extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "transfer_id", nullable = false, updatable = false)
    private UUID transferId;

    @Column(name = "draft_version", nullable = false, updatable = false)
    private int draftVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "party", nullable = false, updatable = false, length = 10)
    private TransferParty party;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "pdf_sha256", nullable = false, updatable = false, length = 64)
    private String pdfSha256;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, updatable = false, length = 10)
    private OtpChannel channel;

    @Column(name = "masked_destination", nullable = false, updatable = false, length = 80)
    private String maskedDestination;

    @Column(name = "ip_address", updatable = false, length = 45)
    private String ipAddress;

    @Column(name = "user_agent", updatable = false, length = 300)
    private String userAgent;

    @Column(name = "accepted_at", nullable = false, updatable = false)
    private Instant acceptedAt;

    @Column(name = "invalidated_at")
    private Instant invalidatedAt;

    protected DraftAcceptance() {
    }

    public static DraftAcceptance record(DraftOtp otp, String pdfSha256, String ipAddress, String userAgent,
                                         Instant now) {
        DraftAcceptance acceptance = new DraftAcceptance();
        acceptance.id = UUID.randomUUID();
        acceptance.transferId = otp.getTransferId();
        acceptance.draftVersion = otp.getDraftVersion();
        acceptance.party = otp.getParty();
        acceptance.userId = otp.getUserId();
        acceptance.pdfSha256 = Objects.requireNonNull(pdfSha256);
        acceptance.channel = otp.getChannel();
        acceptance.maskedDestination = otp.getMaskedDestination();
        acceptance.ipAddress = ipAddress == null ? null : ipAddress.length() > 45 ? ipAddress.substring(0, 45) : ipAddress;
        acceptance.userAgent = userAgent == null ? null : userAgent.length() > 300 ? userAgent.substring(0, 300) : userAgent;
        acceptance.acceptedAt = now;
        return acceptance;
    }

    public void invalidate(Instant now) {
        if (invalidatedAt == null) {
            this.invalidatedAt = now;
        }
    }

    public boolean isValid() {
        return invalidatedAt == null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransferId() {
        return transferId;
    }

    public int getDraftVersion() {
        return draftVersion;
    }

    public TransferParty getParty() {
        return party;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getPdfSha256() {
        return pdfSha256;
    }

    public OtpChannel getChannel() {
        return channel;
    }

    public String getMaskedDestination() {
        return maskedDestination;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }

    public Instant getInvalidatedAt() {
        return invalidatedAt;
    }
}
