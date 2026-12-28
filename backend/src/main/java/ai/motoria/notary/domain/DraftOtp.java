package ai.motoria.notary.domain;

import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.QuotaExceededException;
import ai.motoria.common.persistence.AuditableEntity;
import ai.motoria.notary.exception.TransferErrorCodes;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One-time code of a party to accept one version of the draft (add-modulo-notarios D2). Only its keyed hash is stored.
 * <ul>
 *     <li>expires {@code ttl} after the last send (10 minutes by default);</li>
 *     <li>at most {@code maxAttempts} wrong codes (5): then it is closed and a new one must be asked for;</li>
 *     <li>at most {@code maxSends} sends (initial + resends) and a minimum interval between them;</li>
 *     <li>a new version sent to the parties closes it.</li>
 * </ul>
 */
@Entity
@Table(name = "draft_otp", schema = "notary")
public class DraftOtp extends AuditableEntity {

    public enum Result {
        ACCEPTED,
        INVALID,
        EXPIRED,
        LOCKED
    }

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

    @Column(name = "code_hash", nullable = false, length = 64)
    private String codeHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 10)
    private OtpChannel channel;

    @Column(name = "masked_destination", nullable = false, length = 80)
    private String maskedDestination;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "sends", nullable = false)
    private int sends;

    @Column(name = "last_sent_at", nullable = false)
    private Instant lastSentAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected DraftOtp() {
    }

    /** The id is chosen before hashing, so the same code never gives the same hash in two challenges. */
    public static DraftOtp issue(UUID id, UUID transferId, int version, TransferParty party, UUID userId,
                                 String codeHash, OtpChannel channel, String maskedDestination, Instant now,
                                 Duration ttl) {
        DraftOtp otp = new DraftOtp();
        otp.id = Objects.requireNonNull(id);
        otp.transferId = Objects.requireNonNull(transferId);
        otp.draftVersion = version;
        otp.party = Objects.requireNonNull(party);
        otp.userId = Objects.requireNonNull(userId);
        otp.codeHash = Objects.requireNonNull(codeHash);
        otp.channel = Objects.requireNonNull(channel);
        otp.maskedDestination = Objects.requireNonNull(maskedDestination);
        otp.sends = 1;
        otp.lastSentAt = now;
        otp.expiresAt = now.plus(ttl);
        return otp;
    }

    /**
     * A new code for the same challenge: it replaces the former one and renews the expiry, within the limit of sends
     * and the minimum interval. The wrong attempts are NOT reset: they count for the whole challenge, so resending
     * cannot multiply the guesses.
     */
    public void resend(String newCodeHash, OtpChannel newChannel, String newMasked, Instant now, Duration ttl,
                       int maxSends, Duration minInterval) {
        if (!isOpen()) {
            throw new InvalidStateException(TransferErrorCodes.CASE_OTP_LOCKED, "Ask for a new code");
        }
        if (sends >= maxSends) {
            throw new QuotaExceededException(TransferErrorCodes.CASE_OTP_RESEND_LIMIT,
                    "Too many codes for this version; try again later or contact the notary");
        }
        if (lastSentAt.plus(minInterval).isAfter(now)) {
            throw new QuotaExceededException(TransferErrorCodes.CASE_OTP_RESEND_TOO_SOON,
                    "Wait a moment before asking for another code");
        }
        this.codeHash = Objects.requireNonNull(newCodeHash);
        this.channel = newChannel;
        this.maskedDestination = newMasked;
        this.sends++;
        this.lastSentAt = now;
        this.expiresAt = now.plus(ttl);
    }

    /** Compares in constant time; a wrong code counts an attempt and the last allowed one closes the challenge. */
    public Result verify(String candidateHash, Instant now, int maxAttempts) {
        if (!isOpen()) {
            return Result.LOCKED;
        }
        if (!now.isBefore(expiresAt)) {
            return Result.EXPIRED;
        }
        boolean matches = candidateHash != null && MessageDigest.isEqual(
                codeHash.getBytes(StandardCharsets.US_ASCII), candidateHash.getBytes(StandardCharsets.US_ASCII));
        if (matches) {
            this.consumedAt = now;
            return Result.ACCEPTED;
        }
        this.attempts++;
        if (attempts >= maxAttempts) {
            this.closedAt = now;
            return Result.LOCKED;
        }
        return Result.INVALID;
    }

    /** A new version was sent or the party asked for a code on another version. */
    public void close(Instant now) {
        if (isOpen()) {
            this.closedAt = now;
        }
    }

    public boolean isOpen() {
        return consumedAt == null && closedAt == null;
    }

    public int remainingAttempts(int maxAttempts) {
        return Math.max(maxAttempts - attempts, 0);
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

    public OtpChannel getChannel() {
        return channel;
    }

    public String getMaskedDestination() {
        return maskedDestination;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public int getAttempts() {
        return attempts;
    }

    public int getSends() {
        return sends;
    }

    public Instant getLastSentAt() {
        return lastSentAt;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }
}
