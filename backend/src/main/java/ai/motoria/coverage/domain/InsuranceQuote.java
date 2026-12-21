package ai.motoria.coverage.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * An online insurance quote (add-respaldo-aliados, design D14). The client fills in the vehicle, the policyholder and the
 * coverages, authorizes sending them to Broker Nexus and GSI, and receives options from several insurers. Choosing one
 * leaves the quote CHOSEN for GSI to formalize; the policy only appears in force through the existing contract rule
 * (number, verified dates and document). Invalid moves throw {@link IllegalStateException}.
 * <p>
 * Minimum data: the full identification number is kept only while it is needed to quote and formalize; when the quote
 * expires or fails it is reduced to its last four digits and the birth date is dropped.
 */
@Entity
@Table(name = "insurance_quote", schema = "coverage")
public class InsuranceQuote extends AuditableEntity {

    public static final int MAX_REASON = 500;

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "code", nullable = false, length = 11, updatable = false)
    private String code;

    @Column(name = "client_id", nullable = false, updatable = false)
    private UUID clientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private InsuranceQuoteStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "adapter", nullable = false, length = 15, updatable = false)
    private InsuranceQuoteAdapterKind adapter;

    @Enumerated(EnumType.STRING)
    @Column(name = "origin", length = 25, updatable = false)
    private RequestOrigin origin;

    @Column(name = "listing_id", updatable = false)
    private UUID listingId;

    @Column(name = "verification_order_id", updatable = false)
    private UUID verificationOrderId;

    @Column(name = "vehicle_key", nullable = false, length = 120, updatable = false)
    private String vehicleKey;

    @Column(name = "vehicle_plate", nullable = false, length = 12)
    private String vehiclePlate;

    @Column(name = "vehicle_brand", nullable = false, length = 80)
    private String vehicleBrand;

    @Column(name = "vehicle_model", nullable = false, length = 80)
    private String vehicleModel;

    @Column(name = "vehicle_year", nullable = false)
    private int vehicleYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", nullable = false, length = 15)
    private InsuredVehicleType vehicleType;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_use", nullable = false, length = 15)
    private VehicleUse vehicleUse;

    @Column(name = "insured_value", nullable = false, precision = 14, scale = 2)
    private BigDecimal insuredValue;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "holder_name", nullable = false, length = 160)
    private String holderName;

    @Enumerated(EnumType.STRING)
    @Column(name = "holder_id_type", nullable = false, length = 10)
    private HolderIdType holderIdType;

    @Column(name = "holder_id_number", nullable = false, length = 20)
    private String holderIdNumber;

    @Column(name = "holder_birth_date")
    private LocalDate holderBirthDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "holder_province", nullable = false, length = 15)
    private CostaRicaProvince holderProvince;

    @Column(name = "holder_phone", nullable = false, length = 20)
    private String holderPhone;

    @Column(name = "holder_email", nullable = false, length = 160)
    private String holderEmail;

    @Column(name = "coverages", nullable = false, length = 120)
    private String coverages;

    @Enumerated(EnumType.STRING)
    @Column(name = "deductible_preference", nullable = false, length = 10)
    private DeductiblePreference deductiblePreference;

    @Column(name = "consent_version", nullable = false, length = 20, updatable = false)
    private String consentVersion;

    @Column(name = "consented_at", nullable = false, updatable = false)
    private Instant consentedAt;

    @Column(name = "external_reference", length = 80)
    private String externalReference;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "quoted_at")
    private Instant quotedAt;

    @Column(name = "valid_until")
    private Instant validUntil;

    @Column(name = "chosen_option_id")
    private UUID chosenOptionId;

    @Column(name = "chosen_at")
    private Instant chosenAt;

    @Column(name = "partner_request_id")
    private UUID partnerRequestId;

    @Column(name = "failure_reason", length = MAX_REASON)
    private String failureReason;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "data_reduced_at")
    private Instant dataReducedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected InsuranceQuote() {
    }

    /** The vehicle to insure, as the client confirmed it. */
    public record Vehicle(String plate, String brand, String model, int year, InsuredVehicleType type, VehicleUse use,
                          BigDecimal insuredValue, String currency) {
    }

    /** The policyholder and usual driver. {@code idNumber} is already normalized (digits only). */
    public record Holder(String name, HolderIdType idType, String idNumber, LocalDate birthDate,
                         CostaRicaProvince province, String phone, String email) {
    }

    /** Where the quote came from: the origin, the listing or report it was prefilled from, and the vehicle key. */
    public record Source(RequestOrigin origin, UUID listingId, UUID verificationOrderId, String vehicleKey) {
    }

    public static InsuranceQuote create(String code, UUID clientId, InsuranceQuoteAdapterKind adapter, Source source,
                                        Vehicle vehicle, Holder holder, Set<InsuranceCoverage> coverages,
                                        DeductiblePreference deductible, String consentVersion, Instant now) {
        Objects.requireNonNull(vehicle, "vehicle");
        Objects.requireNonNull(holder, "holder");
        Objects.requireNonNull(source, "source");
        if (coverages == null || coverages.isEmpty()) {
            throw new IllegalArgumentException("Choose at least one coverage");
        }
        if (vehicle.insuredValue() == null || vehicle.insuredValue().signum() <= 0) {
            throw new IllegalArgumentException("The insured value must be positive");
        }
        if (!"CRC".equals(vehicle.currency()) && !"USD".equals(vehicle.currency())) {
            throw new IllegalArgumentException("Currency must be CRC or USD");
        }
        InsuranceQuote quote = new InsuranceQuote();
        quote.id = UUID.randomUUID();
        quote.code = Objects.requireNonNull(code);
        quote.clientId = Objects.requireNonNull(clientId);
        quote.adapter = Objects.requireNonNull(adapter);
        quote.status = InsuranceQuoteStatus.QUOTING;
        quote.origin = source.origin();
        quote.listingId = source.listingId();
        quote.verificationOrderId = source.verificationOrderId();
        quote.vehicleKey = Objects.requireNonNull(source.vehicleKey());
        quote.vehiclePlate = vehicle.plate();
        quote.vehicleBrand = vehicle.brand();
        quote.vehicleModel = vehicle.model();
        quote.vehicleYear = vehicle.year();
        quote.vehicleType = Objects.requireNonNull(vehicle.type());
        quote.vehicleUse = Objects.requireNonNull(vehicle.use());
        quote.insuredValue = vehicle.insuredValue();
        quote.currency = vehicle.currency();
        quote.holderName = holder.name();
        quote.holderIdType = Objects.requireNonNull(holder.idType());
        quote.holderIdNumber = Objects.requireNonNull(holder.idNumber());
        quote.holderBirthDate = holder.birthDate();
        quote.holderProvince = Objects.requireNonNull(holder.province());
        quote.holderPhone = holder.phone();
        quote.holderEmail = holder.email();
        quote.coverages = InsuranceCoverage.format(coverages);
        quote.deductiblePreference = Objects.requireNonNull(deductible);
        quote.consentVersion = Objects.requireNonNull(consentVersion);
        quote.consentedAt = now;
        quote.requestedAt = now;
        return quote;
    }

    private void move(InsuranceQuoteStatus to) {
        if (!status.canMoveTo(to)) {
            throw new IllegalStateException("A quote cannot move from " + status + " to " + to);
        }
        status = to;
    }

    /**
     * The options arrived: QUOTING → QUOTED. The quote is valid until the latest option is.
     *
     * @throws IllegalArgumentException with no options
     */
    public void quoted(Collection<InsuranceQuoteOption> options, String reference, Instant now) {
        if (options == null || options.isEmpty()) {
            throw new IllegalArgumentException("A quote needs at least one option");
        }
        move(InsuranceQuoteStatus.QUOTED);
        quotedAt = now;
        validUntil = options.stream().map(InsuranceQuoteOption::getValidUntil).max(Instant::compareTo).orElseThrow();
        if (reference != null && !reference.isBlank()) {
            externalReference(reference);
        }
    }

    /** The client picked one option for GSI to formalize: QUOTED → CHOSEN. */
    public void choose(InsuranceQuoteOption option, Instant now) {
        if (!option.getQuoteId().equals(id)) {
            throw new IllegalArgumentException("The option belongs to another quote");
        }
        if (status == InsuranceQuoteStatus.QUOTED && !option.isValidAt(now)) {
            throw new IllegalStateException("The option is no longer valid");
        }
        move(InsuranceQuoteStatus.CHOSEN);
        chosenOptionId = option.getId();
        chosenAt = now;
    }

    public void linkRequest(UUID requestId) {
        partnerRequestId = requestId;
    }

    /** The options lapsed or nobody answered in time. Reduces the personal data. */
    public void expire(Instant now) {
        move(InsuranceQuoteStatus.EXPIRED);
        closedAt = now;
        reducePersonalData(now);
    }

    /** The adapter could not quote: the portal offers the contact instead. Reduces the personal data. */
    public void fail(String reason, Instant now) {
        move(InsuranceQuoteStatus.FAILED);
        String text = reason == null || reason.isBlank() ? "No se pudo cotizar" : reason.strip();
        failureReason = text.length() <= MAX_REASON ? text : text.substring(0, MAX_REASON);
        closedAt = now;
        reducePersonalData(now);
    }

    /** Keeps only the last four digits of the identification and drops the birth date (Ley 8968: minimum data). */
    public void reducePersonalData(Instant now) {
        if (dataReducedAt != null) {
            return;
        }
        holderIdNumber = HolderIdType.mask(holderIdNumber);
        holderBirthDate = null;
        dataReducedAt = now;
    }

    public void externalReference(String reference) {
        String value = reference.strip();
        externalReference = value.length() <= 80 ? value : value.substring(0, 80);
    }

    /** QUOTED whose validity passed, or QUOTING older than the timeout. */
    public boolean isDue(Instant now, java.time.Duration quotingTimeout) {
        return switch (status) {
            case QUOTED -> validUntil != null && !validUntil.isAfter(now);
            case QUOTING -> !requestedAt.plus(quotingTimeout).isAfter(now);
            default -> false;
        };
    }

    public boolean belongsTo(UUID userId) {
        return clientId.equals(userId);
    }

    /** Vehicle age in whole years at the moment of the quote (0 for a new model). */
    public int vehicleAge(int currentYear) {
        return Math.max(0, currentYear - vehicleYear);
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public UUID getClientId() {
        return clientId;
    }

    public InsuranceQuoteStatus getStatus() {
        return status;
    }

    public InsuranceQuoteAdapterKind getAdapter() {
        return adapter;
    }

    public RequestOrigin getOrigin() {
        return origin;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getVerificationOrderId() {
        return verificationOrderId;
    }

    public String getVehicleKey() {
        return vehicleKey;
    }

    public String getVehiclePlate() {
        return vehiclePlate;
    }

    public String getVehicleBrand() {
        return vehicleBrand;
    }

    public String getVehicleModel() {
        return vehicleModel;
    }

    public int getVehicleYear() {
        return vehicleYear;
    }

    public InsuredVehicleType getVehicleType() {
        return vehicleType;
    }

    public VehicleUse getVehicleUse() {
        return vehicleUse;
    }

    public BigDecimal getInsuredValue() {
        return insuredValue;
    }

    public String getCurrency() {
        return currency;
    }

    public String getHolderName() {
        return holderName;
    }

    public HolderIdType getHolderIdType() {
        return holderIdType;
    }

    /** The full number only for the adapters; views use {@link #maskedHolderId()}. */
    public String getHolderIdNumber() {
        return holderIdNumber;
    }

    public String maskedHolderId() {
        return HolderIdType.mask(holderIdNumber);
    }

    public LocalDate getHolderBirthDate() {
        return holderBirthDate;
    }

    public CostaRicaProvince getHolderProvince() {
        return holderProvince;
    }

    public String getHolderPhone() {
        return holderPhone;
    }

    public String getHolderEmail() {
        return holderEmail;
    }

    public Set<InsuranceCoverage> getCoverages() {
        return InsuranceCoverage.parse(coverages);
    }

    public DeductiblePreference getDeductiblePreference() {
        return deductiblePreference;
    }

    public String getConsentVersion() {
        return consentVersion;
    }

    public Instant getConsentedAt() {
        return consentedAt;
    }

    public String getExternalReference() {
        return externalReference;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getQuotedAt() {
        return quotedAt;
    }

    public Instant getValidUntil() {
        return validUntil;
    }

    public UUID getChosenOptionId() {
        return chosenOptionId;
    }

    public Instant getChosenAt() {
        return chosenAt;
    }

    public UUID getPartnerRequestId() {
        return partnerRequestId;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public Instant getDataReducedAt() {
        return dataReducedAt;
    }
}
