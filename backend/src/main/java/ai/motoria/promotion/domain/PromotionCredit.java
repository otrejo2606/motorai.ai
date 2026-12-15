package ai.motoria.promotion.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Free featured days a person can use on any of their published listings (add-captacion-mercado D7), for example the
 * referral reward. {@code referenceId} makes each reward unique (the invited person for a referral).
 */
@Entity
@Table(name = "promotion_credit", schema = "promotion")
public class PromotionCredit extends AuditableEntity {

    public enum Status {
        AVAILABLE,
        USED,
        EXPIRED
    }

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "days", nullable = false)
    private int days;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private PromotionSource source;

    @Column(name = "reference_id")
    private UUID referenceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private Status status;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "promotion_id")
    private UUID promotionId;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PromotionCredit() {
    }

    public static PromotionCredit issue(UUID userId, int days, PromotionSource source, UUID referenceId,
                                        Instant expiresAt) {
        if (source == PromotionSource.PAID) {
            throw new IllegalArgumentException("A credit cannot be PAID");
        }
        PromotionCredit credit = new PromotionCredit();
        credit.id = UUID.randomUUID();
        credit.userId = Objects.requireNonNull(userId);
        credit.days = days;
        credit.source = source;
        credit.referenceId = referenceId;
        credit.status = Status.AVAILABLE;
        credit.expiresAt = Objects.requireNonNull(expiresAt);
        return credit;
    }

    /** The status as of {@code now}: an available credit past its date reads (and is stored) as expired. */
    public Status statusAt(Instant now) {
        if (status == Status.AVAILABLE && !expiresAt.isAfter(now)) {
            status = Status.EXPIRED;
        }
        return status;
    }

    public void use(UUID promotion, Instant now) {
        if (statusAt(now) != Status.AVAILABLE) {
            throw new IllegalStateException("The credit is " + status);
        }
        status = Status.USED;
        usedAt = now;
        promotionId = Objects.requireNonNull(promotion);
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public int getDays() {
        return days;
    }

    public PromotionSource getSource() {
        return source;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
