package ai.motoria.carservice.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A request for quotes (add-servicios-carro, design D5): latonería y pintura with photos and a description sent to the
 * nearby body shops, or a wrap of a chosen color and finish sent to one partner. Only the approximate place of the
 * customer (centroid of the canton or district) is kept.
 */
@Entity
@Table(name = "quote_request", schema = "servicios")
public class QuoteRequest extends AuditableEntity {

    public static final int MAX_PHOTOS = 6;
    /** Photos a body and paint request needs from the customer; one is enough when it comes from an AI inspection. */
    public static final int MIN_PHOTOS = 3;

    @Id
    private UUID id;

    @Column(name = "code", nullable = false, length = 12, updatable = false)
    private String code;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20)
    private ServiceCategory category;

    @Column(name = "service_id")
    private UUID serviceId;

    @Column(name = "description", nullable = false, length = 1000)
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "photos", nullable = false, columnDefinition = "jsonb")
    private List<UUID> photos = new ArrayList<>();

    @Column(name = "vehicle_title", length = 160)
    private String vehicleTitle;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_size", nullable = false, length = 10)
    private VehicleSize vehicleSize;

    @Column(name = "garage_car_id")
    private UUID garageCarId;

    @Column(name = "place_code", length = 8)
    private String placeCode;

    @Column(name = "place_name", length = 120)
    private String placeName;

    @Column(name = "latitude", precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "wrap_color", length = 60)
    private String wrapColor;

    @Column(name = "wrap_color_hex", length = 7)
    private String wrapColorHex;

    @Column(name = "wrap_finish", length = 10)
    private String wrapFinish;

    @Column(name = "inspection_id")
    private UUID inspectionId;

    @Column(name = "finding_id")
    private UUID findingId;

    @Column(name = "damage_label", length = 160)
    private String damageLabel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private QuoteRequestStatus status;

    @Column(name = "respond_by", nullable = false)
    private Instant respondBy;

    @Column(name = "booking_id")
    private UUID bookingId;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** What the customer sends, already checked by the service. */
    public record Draft(UUID customerId, ServiceCategory category, UUID serviceId, String description, List<UUID> photos,
                        String vehicleTitle, VehicleSize size, UUID garageCarId, String placeCode, String placeName,
                        BigDecimal latitude, BigDecimal longitude, String wrapColor, String wrapColorHex,
                        WrapFinish wrapFinish, UUID inspectionId, UUID findingId, String damageLabel) {
    }

    protected QuoteRequest() {
    }

    public static QuoteRequest open(Draft draft, Instant respondBy) {
        if (draft.category() != ServiceCategory.BODY_PAINT && draft.category() != ServiceCategory.WRAP) {
            throw new IllegalArgumentException("category");
        }
        String text = CarService.text(draft.description(), 1000);
        if (text == null || text.length() < 10) {
            throw new IllegalArgumentException("description");
        }
        List<UUID> photoIds = draft.photos() == null ? List.of() : draft.photos().stream().filter(Objects::nonNull)
                .distinct().toList();
        int minimum = draft.category() != ServiceCategory.BODY_PAINT ? 0 : draft.findingId() != null ? 1 : MIN_PHOTOS;
        if (photoIds.size() > MAX_PHOTOS || photoIds.size() < minimum) {
            throw new IllegalArgumentException("photos");
        }
        if (draft.size() == null) {
            throw new IllegalArgumentException("size");
        }
        QuoteRequest request = new QuoteRequest();
        request.id = UUID.randomUUID();
        request.code = ServiceBooking.newCode("CT");
        request.customerId = Objects.requireNonNull(draft.customerId());
        request.category = draft.category();
        request.serviceId = draft.serviceId();
        request.description = text;
        request.photos = new ArrayList<>(photoIds);
        request.vehicleTitle = CarService.text(draft.vehicleTitle(), 160);
        request.vehicleSize = draft.size();
        request.garageCarId = draft.garageCarId();
        request.placeCode = draft.placeCode();
        request.placeName = CarService.text(draft.placeName(), 120);
        request.latitude = draft.latitude();
        request.longitude = draft.longitude();
        request.wrapColor = CarService.text(draft.wrapColor(), 60);
        request.wrapColorHex = draft.wrapColorHex();
        request.wrapFinish = draft.wrapFinish() == null ? null : draft.wrapFinish().name();
        request.inspectionId = draft.inspectionId();
        request.findingId = draft.findingId();
        request.damageLabel = CarService.text(draft.damageLabel(), 160);
        request.status = QuoteRequestStatus.OPEN;
        request.respondBy = Objects.requireNonNull(respondBy);
        return request;
    }

    public void book(UUID bookingId) {
        ensure(status == QuoteRequestStatus.OPEN, "book");
        this.status = QuoteRequestStatus.BOOKED;
        this.bookingId = bookingId;
    }

    /** The booking of the accepted quote was not paid: the customer may choose again. */
    public void reopen() {
        if (status == QuoteRequestStatus.BOOKED) {
            this.status = QuoteRequestStatus.OPEN;
            this.bookingId = null;
        }
    }

    public void cancel() {
        ensure(status == QuoteRequestStatus.OPEN, "cancel");
        this.status = QuoteRequestStatus.CANCELLED;
    }

    public void close() {
        if (status == QuoteRequestStatus.OPEN) {
            this.status = QuoteRequestStatus.CLOSED;
        }
    }

    public boolean isOpen() {
        return status == QuoteRequestStatus.OPEN;
    }

    public boolean acceptsAnswers(Instant now) {
        return status == QuoteRequestStatus.OPEN && now.isBefore(respondBy);
    }

    public boolean isOwnedBy(UUID userId) {
        return customerId.equals(userId);
    }

    private void ensure(boolean condition, String action) {
        if (!condition) {
            throw new IllegalStateException("Cannot " + action + " a quote request in status " + status);
        }
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public ServiceCategory getCategory() {
        return category;
    }

    public UUID getServiceId() {
        return serviceId;
    }

    public String getDescription() {
        return description;
    }

    public List<UUID> getPhotos() {
        return List.copyOf(photos);
    }

    public String getVehicleTitle() {
        return vehicleTitle;
    }

    public VehicleSize getVehicleSize() {
        return vehicleSize;
    }

    public UUID getGarageCarId() {
        return garageCarId;
    }

    public String getPlaceCode() {
        return placeCode;
    }

    public String getPlaceName() {
        return placeName;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public String getWrapColor() {
        return wrapColor;
    }

    public String getWrapColorHex() {
        return wrapColorHex;
    }

    public String getWrapFinish() {
        return wrapFinish;
    }

    public UUID getInspectionId() {
        return inspectionId;
    }

    public UUID getFindingId() {
        return findingId;
    }

    public String getDamageLabel() {
        return damageLabel;
    }

    public QuoteRequestStatus getStatus() {
        return status;
    }

    public Instant getRespondBy() {
        return respondBy;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
