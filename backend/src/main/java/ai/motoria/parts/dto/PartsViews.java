package ai.motoria.parts.dto;

import ai.motoria.parts.domain.AttributeDef;
import ai.motoria.parts.domain.DeliveryOption;
import ai.motoria.parts.domain.DriveRequirement;
import ai.motoria.parts.domain.LedgerKind;
import ai.motoria.parts.domain.OfferPricing;
import ai.motoria.parts.domain.OfferStatus;
import ai.motoria.parts.domain.OrderStatus;
import ai.motoria.parts.domain.PaymentMode;
import ai.motoria.parts.domain.ProductCondition;
import ai.motoria.parts.domain.StoreKind;
import ai.motoria.parts.domain.StoreStatus;
import ai.motoria.parts.domain.TireUsage;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Views of the marketplace «Accesorios y repuestos» (add-marketplace-accesorios). Amounts in CRC. */
public final class PartsViews {

    private PartsViews() {
    }

    public record Category(UUID id, String code, String parentCode, String nameEs, String nameEn, String icon,
                           int sortOrder, boolean active, boolean installable, boolean tireSizing,
                           List<ProductCondition> conditions, BigDecimal commissionPct,
                           BigDecimal effectiveCommissionPct, List<AttributeDef> attributes, String tiveMatch,
                           long activeOffers) {

        /** Public views (marketplace home and categories): the commission is a business term with the stores. */
        public Category withoutCommission() {
            return new Category(id, code, parentCode, nameEs, nameEn, icon, sortOrder, active, installable, tireSizing,
                    conditions, null, null, attributes, tiveMatch, activeOffers);
        }
    }

    public record Brand(UUID id, String name, String slug, String logoUrl, boolean hasLogo, boolean logoEnabled,
                        boolean active, int sortOrder) {
    }

    public record Fit(String make, String makeName, String model, String modelName, Integer from, Integer to) {
    }

    /**
     * @param compatible null without a chosen car; true when it fits the chosen car (or is universal)
     * @param setPrice   tires only: «Precio por 4 instaladas»
     */
    public record Offer(UUID id, String category, String categoryName, OfferStatus status, ProductCondition condition,
                        UUID brandId, String brandName, String brandSlug, String brandLogoUrl, String line,
                        String title, String sku, String tireSize, String tireSizeLabel, Integer loadIndex,
                        String speedIndex, TireUsage usage, Integer dotYear, Map<String, String> attributes,
                        boolean universal, List<Fit> compat, Boolean compatible, List<String> photos,
                        Integer warrantyMonths, BigDecimal price, String currency, int stock, boolean installAtStore,
                        boolean installable, boolean pickup, boolean shipping, BigDecimal installPrice,
                        BigDecimal alignmentPrice, BigDecimal shippingPrice, BigDecimal setPrice,
                        OfferPricing.Mode setPriceMode, UUID storeId, String storeName, boolean storePayInStore,
                        String province, String canton, String description, boolean sponsored, boolean bestSeller,
                        String moderationNote, LocalDate sponsoredFrom, LocalDate sponsoredUntil, Instant updatedAt,
                        DriveRequirement requiredDrive, List<String> bodyTypes, String fitNote) {
    }

    public record Facet(String value, int count) {
    }

    /** Filters with counts; {@code attributes} by attribute key for the filterable attributes of the category. */
    public record Facets(List<Facet> category, List<Facet> brand, List<Facet> condition, List<Facet> usage,
                         List<Facet> delivery, List<Facet> province, List<Facet> warranty, List<Facet> compat,
                         Map<String, List<Facet>> attributes) {
    }

    public record Search(String category, String tireSize, String tireSizeLabel, String carTitle, long total,
                         int page, int size, Offer sponsored, List<Offer> items, Facets facets, BigDecimal priceMin,
                         BigDecimal priceMax, BigDecimal partnerInstallEstimate) {
    }

    public record SizeOptions(List<Integer> widths, List<Integer> profiles, List<Integer> rims, List<String> sizes) {
    }

    public record Defect(String code, String group, String description, String rating) {
    }

    /** A TIVE warning: the defects of the card that belong to a category of the marketplace. */
    public record Alert(String category, String categoryName, UUID listingId, LocalDate inspectionDate,
                        List<Defect> defects) {
    }

    public record GarageCar(UUID id, String title, String makeCode, String modelCode, Integer modelYear,
                            String tireSize, String suggestedSize, List<Alert> alerts) {
    }

    public record ListingFit(UUID listingId, String title, String makeCode, String modelCode, Integer modelYear,
                             String suggestedSize, List<Alert> alerts) {
    }

    public record Context(List<GarageCar> cars, ListingFit listing) {
    }

    /** Front page of the marketplace. */
    public record Home(List<Category> categories, List<Offer> featured, List<Brand> brands, long totalOffers) {
    }

    public record Store(UUID id, String name, String legalName, String legalId, StoreKind kind, String province,
                        String canton, String address, String phone, String email, String bankAccount,
                        StoreStatus status, BigDecimal commissionPct, Map<String, BigDecimal> categoryCommissions,
                        boolean payInStore, Instant approvedAt, String suspensionReason, Instant createdAt,
                        List<String> operators, long activeOffers, long cancelledAfterConfirm90d) {
    }

    public record OrderItem(UUID id, UUID offerId, String category, String title, ProductCondition condition,
                            int quantity, BigDecimal unitPrice, boolean install, BigDecimal installPrice,
                            boolean alignment, BigDecimal alignmentPrice, BigDecimal lineProducts,
                            BigDecimal lineServices, UUID kitId, BigDecimal discount) {
    }

    /**
     * @param chargeStatus status of the payment module's charge (PAID, REFUND_PENDING, REFUNDED…) when online
     * @param checkoutUrl  where the buyer pays while PENDING_PAYMENT
     * @param returnable   the buyer can still ask to return it
     * @param total        what the buyer pays for the order; it grows when the order forfeits a kit discount because
     *                     another part of its purchase was cancelled or returned ({@code discountTotal} shrinks)
     * @param refundAmount what was asked back for a paid order that was closed; null when nothing was refunded
     * @param packDiscountLost part of the refund withheld because the rest of the purchase lost its kit discount when
     *                     the buyer cancelled or returned this order (refundAmount = total − packDiscountLost)
     */
    /**
     * add-accesorios-compatibles: a checkout of one or several stores. {@code id} is null for a single order; the
     * checkout URL pays every order at once.
     */
    public record Purchase(UUID id, List<Order> orders, BigDecimal total, BigDecimal discountTotal,
                           String checkoutUrl) {
    }

    public record Order(UUID id, String code, OrderStatus status, UUID storeId, String storeName, String storePhone,
                        String storeAddress, PaymentMode paymentMode, UUID chargeId, String chargeStatus,
                        String checkoutUrl, DeliveryOption delivery, UUID workshopId, String workshopName,
                        LocalDate preferredDate, List<OrderItem> items, BigDecimal productsTotal,
                        BigDecimal servicesTotal, BigDecimal shippingTotal, BigDecimal total, String currency,
                        String buyerName, String buyerPhone, String buyerEmail, String buyerNote, String storeNote,
                        String reason, String returnReason, boolean refundRequested, boolean returnable,
                        Instant createdAt, Instant paidAt, Instant confirmBy, Instant confirmedAt,
                        Instant deliveredAt, Instant returnUntil, Instant returnRequestedAt, Instant completedAt,
                        Instant closedAt, BigDecimal commissionAmount, Instant storeCancelledAt,
                        BigDecimal discountTotal, BigDecimal refundAmount, BigDecimal packDiscountLost) {
    }

    public record LedgerLine(UUID id, UUID orderId, String orderCode, LedgerKind kind, Instant accruedAt,
                             BigDecimal baseAmount, BigDecimal ratePct, BigDecimal amount) {
    }

    public record Settlement(UUID id, UUID storeId, String storeName, String bankAccount, String period,
                             LocalDate from, LocalDate to, String status, String currency, BigDecimal salesTotal,
                             BigDecimal commissionTotal, BigDecimal refundsTotal, BigDecimal netAmount, int lineCount,
                             Instant generatedAt, Instant paidAt, String paidBy, String transferReference,
                             LocalDate transferDate, String note, List<LedgerLine> lines) {
    }

    /** Movements not yet settled: those already payable (past the return window) and the total. */
    public record Pending(BigDecimal netAmount, BigDecimal commission, List<LedgerLine> lines) {
    }

    public record ImportRow(int line, String sku, String action, List<String> errors) {
    }

    public record ImportResult(boolean applied, int created, int updated, int rejected, List<ImportRow> rows) {
    }

    public record Summary(long pendingStores, long activeStores, long activeOffers, long openOrders,
                          long completedOrders, BigDecimal pendingCommission, String lastClosedPeriod) {
    }
}
