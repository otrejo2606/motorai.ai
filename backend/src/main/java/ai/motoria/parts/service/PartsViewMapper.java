package ai.motoria.parts.service;

import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.parts.domain.LedgerKind;
import ai.motoria.parts.domain.OfferPricing;
import ai.motoria.parts.domain.PartBrand;
import ai.motoria.parts.domain.PartCategory;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsOrder;
import ai.motoria.parts.domain.PartsOrderItem;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.ProductCondition;
import ai.motoria.parts.domain.SettlementPeriod;
import ai.motoria.parts.domain.StoreLedgerEntry;
import ai.motoria.parts.domain.StoreSettlement;
import ai.motoria.parts.domain.TireSpec;
import ai.motoria.parts.dto.PartsViews;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Views of the marketplace (add-marketplace-accesorios). */
final class PartsViewMapper {

    private PartsViewMapper() {
    }

    static PartsViews.Brand brand(PartBrand brand) {
        return new PartsViews.Brand(brand.getId(), brand.getName(), brand.getSlug(), brand.shownLogo(),
                brand.getLogoUrl() != null, brand.isLogoEnabled(), brand.isActive(), brand.getSortOrder());
    }

    static PartsViews.Category category(PartCategory category, CategoryDirectory.Rules rules, BigDecimal globalPct,
                                        long activeOffers) {
        return new PartsViews.Category(category.getId(), category.getCode(), category.getParentCode(),
                category.getNameEs(), category.getNameEn(), category.getIcon(), category.getSortOrder(),
                category.isActive(), category.isInstallable(), rules.tireSizing(),
                category.getConditions().stream().map(ProductCondition::valueOf).toList(),
                category.getCommissionPct(), rules.commissionPct() != null ? rules.commissionPct() : globalPct,
                rules.schema(), category.getTiveMatch(), activeOffers);
    }

    /** What the offer view needs besides the offer. */
    record OfferContext(CategoryDirectory categories, Map<String, String> catalogNames, BigDecimal partnerEstimate) {
    }

    /**
     * @param compatible null without a chosen car
     * @param internal   with sku, moderation note and sponsorship dates (store and backoffice)
     */
    static PartsViews.Offer offer(PartOffer offer, PartBrand brand, PartsStore store, OfferContext context,
                                  boolean sponsored, boolean bestSeller, Boolean compatible, boolean internal) {
        TireSpec tire = offer.getTire();
        OfferPricing.SetPrice set = tire == null ? null : OfferPricing.installedSet(offer, context.partnerEstimate());
        CategoryDirectory.Rules rules = context.categories().rules(offer.getCategory()).orElse(null);
        List<PartsViews.Fit> fits = offer.getCompat().stream()
                .map(fit -> new PartsViews.Fit(fit.make(), context.catalogNames().getOrDefault(fit.make(), fit.make()),
                        fit.model(), fit.model() == null ? null
                        : context.catalogNames().getOrDefault(fit.model(), fit.model()), fit.from(), fit.to()))
                .toList();
        return new PartsViews.Offer(offer.getId(), offer.getCategory(),
                context.categories().name(offer.getCategory(), false), offer.getStatus(), offer.getCondition(),
                offer.getBrandId(), brand == null ? null : brand.getName(), brand == null ? null : brand.getSlug(),
                brand == null ? null : brand.shownLogo(), offer.getLine(),
                offer.title(brand == null ? null : brand.getName()), internal ? offer.getSku() : null,
                tire == null ? null : tire.size().code(), tire == null ? null : tire.size().label(),
                tire == null ? null : tire.getLoadIndex(), tire == null ? null : tire.getSpeedIndex(),
                tire == null ? null : tire.getUsage(), tire == null ? null : tire.getDotYear(),
                offer.getAttributes(), offer.isUniversal(), fits, compatible, offer.getPhotos(),
                offer.getWarrantyMonths(), offer.getPrice(), offer.getCurrency(), offer.getStock(),
                offer.isInstallAtStore(), rules != null && rules.installable(), offer.isPickup(), offer.isShipping(),
                offer.getInstallPrice(), offer.getAlignmentPrice(), offer.getShippingPrice(),
                set == null ? null : set.amount(), set == null ? null : set.mode(), offer.getStoreId(),
                store == null ? null : store.getName(), store != null && store.isPayInStore(), offer.getProvince(),
                offer.getCanton(), offer.getDescription(), sponsored, bestSeller,
                internal ? offer.getModerationNote() : null, internal ? offer.getSponsoredFrom() : null,
                internal ? offer.getSponsoredUntil() : null, offer.getUpdatedAt(), offer.getRequiredDrive(),
                offer.getBodyTypes(), offer.getFitNote());
    }

    static PartsViews.Store store(PartsStore store, List<String> operators, long activeOffers) {
        return store(store, operators, activeOffers, 0);
    }

    static PartsViews.Store store(PartsStore store, List<String> operators, long activeOffers,
                                  long cancelledAfterConfirm) {
        return new PartsViews.Store(store.getId(), store.getName(), store.getLegalName(), store.getLegalId(),
                store.getKind(), store.getProvince(), store.getCanton(), store.getAddress(), store.getPhone(),
                store.getEmail(), store.getBankAccount(), store.getStatus(), store.getCommissionPct(),
                store.getCategoryCommissions(), store.isPayInStore(), store.getApprovedAt(),
                store.getSuspensionReason(), store.getCreatedAt(), operators, activeOffers, cancelledAfterConfirm);
    }

    /**
     * @param buyer contact of the buyer, only for the store and the backoffice (null for the buyer's own view)
     */
    static PartsViews.Order order(PartsOrder o, PartsStore store, UserContactSnapshot buyer, String chargeStatus,
                                  String checkoutUrl, BigDecimal commission, Instant now) {
        List<PartsViews.OrderItem> items = o.getItems().stream().map(PartsViewMapper::item).toList();
        return new PartsViews.Order(o.getId(), o.getCode(), o.getStatus(), o.getStoreId(),
                store == null ? null : store.getName(), store == null ? null : store.getPhone(),
                store == null ? null : store.getAddress() + ", " + store.getCanton() + ", " + store.getProvince(),
                o.getPaymentMode(), o.getChargeId(), chargeStatus, checkoutUrl, o.getDelivery(), o.getWorkshopId(),
                o.getWorkshopName(), o.getPreferredDate(), items, o.getProductsTotal(), o.getServicesTotal(),
                o.getShippingTotal(), o.getTotal(), o.getCurrency(), buyer == null ? null : buyer.fullName(),
                buyer == null ? null : buyer.phone(), buyer == null ? null : buyer.email(), o.getBuyerNote(),
                o.getStoreNote(), o.getReason(), o.getReturnReason(), o.isRefundRequested(), o.returnable(now),
                o.getCreatedAt(), o.getPaidAt(), o.getConfirmBy(), o.getConfirmedAt(), o.getDeliveredAt(),
                o.getReturnUntil(), o.getReturnRequestedAt(), o.getCompletedAt(), o.getClosedAt(), commission,
                o.getStoreCancelledAt(), o.getDiscountTotal(), o.getRefundAmount(),
                o.getRefundAmount() == null ? null : o.getPackDiscountLost());
    }

    static PartsViews.OrderItem item(PartsOrderItem i) {
        return new PartsViews.OrderItem(i.getId(), i.getOfferId(), i.getCategory(), i.getTitle(), i.getCondition(),
                i.getQuantity(), i.getUnitPrice(), i.isInstall(), i.getInstallPrice(), i.isAlignment(),
                i.getAlignmentPrice(), i.getLineProducts(), i.getLineServices(), i.getKitId(), i.getDiscount());
    }

    static PartsViews.LedgerLine line(StoreLedgerEntry entry, String orderCode) {
        return new PartsViews.LedgerLine(entry.getId(), entry.getOrderId(), orderCode, entry.getKind(),
                entry.getAccruedAt(), entry.getBaseAmount(), entry.getRatePct(), entry.getAmount());
    }

    static PartsViews.Settlement settlement(StoreSettlement s, PartsStore store, List<PartsViews.LedgerLine> lines) {
        SettlementPeriod period = SettlementPeriod.parse(s.getPeriod());
        return new PartsViews.Settlement(s.getId(), s.getStoreId(), store == null ? null : store.getName(),
                store == null ? null : store.getBankAccount(), s.getPeriod(), period.firstDay(), period.lastDay(),
                s.getStatus(), s.getCurrency(), s.getSalesTotal(), s.getCommissionTotal(), s.getRefundsTotal(),
                s.getNetAmount(), s.getLineCount(), s.getGeneratedAt(), s.getPaidAt(), s.getPaidBy(),
                s.getTransferReference(), s.getTransferDate(), s.getNote(), lines);
    }

    static BigDecimal commissionOf(List<StoreLedgerEntry> entries) {
        return entries.stream().filter(entry -> entry.getKind() == LedgerKind.COMMISSION)
                .map(entry -> entry.getAmount().negate()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
