package ai.motoria.carservice.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Responses of «Servicios para su carro» (add-servicios-carro). Amounts are colones; enumerations travel as codes.
 */
public final class ServiceViews {

    private ServiceViews() {
    }

    /**
     * The vehicle the prices are for.
     *
     * @param source GARAGE (Mi Garaje), LISTING (the listing being viewed), MANUAL (size chosen) or NONE
     * @param size   VehicleSize code, or null when unknown (the customer chooses)
     * @param sizeVerified the size was derived by the server from the car of Mi Garaje or the listing: it sets the
     *                     price and a size sent by the client is ignored
     */
    public record Vehicle(String source, UUID garageCarId, UUID listingId, String title, String size, String bodyType,
                          String photoUrl, String color, String drivetrain, boolean sizeVerified) {
    }

    public record Partner(UUID id, String name, String kind, String province, String address, BigDecimal distanceKm,
                          BigDecimal rating, long ratingCount) {
    }

    public record Price(String size, BigDecimal amount) {
    }

    public record Color(String hex, String name) {
    }

    /**
     * @param priceForSize   price of the vehicle size, null when not offered for it (or no size)
     * @param sellerPrice    price with the seller discount when it applies to this customer and service; else null
     */
    public record ServiceCard(UUID id, String category, String mode, String status, String title, String summary,
                              List<String> includes, String warranty, int durationMinutes, Partner partner,
                              List<Price> prices, BigDecimal priceForSize, BigDecimal fromPrice,
                              boolean mobileAvailable, BigDecimal mobileSurcharge, List<Color> colors,
                              List<String> finishes, List<String> installCategories, Instant nextSlot,
                              BigDecimal sellerPrice, String maintenanceKind) {
    }

    public record CategoryCount(String category, long count) {
    }

    /** Public parameters: the informative text about tint (empty unless the ADMIN set it with its source). */
    public record Info(String tintInfoText, String tintInfoSource, int quoteResponseHours,
                       BigDecimal sellerDiscountPct) {
    }

    /** «Va a vender su carro: Detailing antes de las fotos» for a signed-in seller with a published listing. */
    public record SellerOffer(BigDecimal pct, ServiceCard service, BigDecimal price, BigDecimal discountedPrice) {
    }

    public record Listing(String category, Vehicle vehicle, List<CategoryCount> categories, List<ServiceCard> services,
                          Info info, SellerOffer sellerOffer) {
    }

    public record Slot(Instant startsAt, Instant endsAt, int remaining) {
    }

    public record Availability(UUID serviceId, LocalDate date, List<Slot> slots) {
    }

    public record PackProduct(UUID offerId, String title, String storeName, String photoUrl, int quantity,
                              BigDecimal unitPrice, BigDecimal lineTotal, BigDecimal discount, boolean available) {
    }

    public record PackService(ServiceCard service, BigDecimal price, BigDecimal discount, boolean available) {
    }

    /**
     * A mixed pack priced for the vehicle size: products at their current prices and services at the price of the
     * size; the discount (Motoria's) applies only when the whole pack is bought in one purchase.
     */
    public record Pack(UUID id, String name, String description, BigDecimal discountPct, String size,
                       List<String> targetBodyTypes, List<PackProduct> products, List<PackService> services,
                       BigDecimal listTotal, BigDecimal discount, BigDecimal total, boolean available) {
    }

    public record Installation(ServiceCard service, BigDecimal price, UUID offerId, String productTitle) {
    }

    public record Contact(String name, String phone, String email) {
    }

    /**
     * @param commission    Motoria's commission net of the discount (partner and backoffice only)
     * @param partnerPayout what the partner receives (partner and backoffice only)
     * @param customer      contact of the customer for a confirmed booking (partner and backoffice only)
     * @param sizeDeclaredByCustomer the size (and so the price) is the one the customer chose by hand: the partner
     *                      confirms it when the car arrives
     * @param refundAmount  what was given back for a cancelled paid booking; null when nothing was refunded
     * @param packDiscountLost part of {@code refundAmount} withheld because the rest of the pack lost its discount
     *                      when this booking was cancelled (refundAmount = total − packDiscountLost)
     */
    public record Booking(UUID id, String code, String status, String category, UUID serviceId, String serviceTitle,
                          Partner partner, String vehicleTitle, String size, Instant startsAt, Instant endsAt,
                          boolean mobile, String address, String wrapColor, String wrapFinish, BigDecimal price,
                          BigDecimal surcharge, BigDecimal discount, String discountReason, BigDecimal total,
                          String currency, UUID purchaseId, UUID kitId, UUID quoteId, String chargeStatus,
                          String checkoutUrl, boolean cancellable, Integer rating, String ratingComment,
                          Instant createdAt, BigDecimal commission, BigDecimal partnerPayout, Contact customer,
                          boolean sizeDeclaredByCustomer, BigDecimal refundAmount, BigDecimal packDiscountLost) {
    }

    public record Purchase(UUID purchaseId, List<Booking> bookings, BigDecimal servicesTotal,
                           BigDecimal productsTotal, BigDecimal discount, BigDecimal total, String checkoutUrl) {
    }

    public record Photo(UUID mediaId, String url) {
    }

    /** {@code serviceId}: the partner's service whose agenda is offered when the customer accepts the quote. */
    public record Quote(UUID id, String status, Partner partner, BigDecimal price, Integer workDays, String warranty,
                        String note, Instant answeredAt, UUID serviceId) {
    }

    public record QuoteRequest(UUID id, String code, String status, String category, UUID serviceId,
                               String serviceTitle, String description, List<Photo> photos, String vehicleTitle,
                               String size, String placeName, String wrapColor, String wrapColorHex,
                               String wrapFinish, String damageLabel, UUID inspectionId, Instant respondBy,
                               Instant createdAt, UUID bookingId, int sent, int answered, List<Quote> quotes) {
    }

    /** What a partner sees of a request sent to it: no identity of the customer, only the approximate place. */
    public record InboxRequest(UUID id, String code, String category, String description, List<Photo> photos,
                               String vehicleTitle, String size, String placeName, String wrapColor,
                               String wrapColorHex, String wrapFinish, String damageLabel, Instant respondBy,
                               Instant createdAt, boolean open) {
    }

    public record InboxItem(UUID quoteId, String status, UUID partnerId, String partnerName, BigDecimal distanceKm,
                            BigDecimal price, Integer workDays, String warranty, String note, InboxRequest request) {
    }

    public record Damage(UUID findingId, String panel, String damageType, String severity, BigDecimal costMin,
                         BigDecimal costMax, List<Photo> photos) {
    }

    public record PartnerSummary(UUID id, String name, String kind, boolean active, List<String> categories) {
    }

    public record PartnerCatalog(List<PartnerSummary> partners, List<ServiceCard> services) {
    }

    public record Settings(Map<String, BigDecimal> commissionPct, BigDecimal defaultCommissionPct,
                           int quoteResponseHours, int quoteRadiusKm, int quoteMaxPartners,
                           BigDecimal sellerDiscountPct, String tintInfoText, String tintInfoSource) {
    }

    public record Suggestions(Vehicle vehicle, List<ServiceCard> services) {
    }
}
