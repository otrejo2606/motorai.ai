package ai.motoria.assistedsale.service;

import ai.motoria.assistedsale.domain.AssistedSale;
import ai.motoria.assistedsale.domain.AssistedSaleCommission;
import ai.motoria.assistedsale.domain.AssistedSaleLead;
import ai.motoria.assistedsale.domain.AssistedSaleStatus;
import ai.motoria.assistedsale.domain.AssistedSaleTerms;
import ai.motoria.assistedsale.domain.CommissionChargeStatus;
import ai.motoria.assistedsale.dto.AssistedSaleRequests;
import ai.motoria.assistedsale.dto.AssistedSaleViews;
import ai.motoria.assistedsale.exception.AssistedSaleErrorCodes;
import ai.motoria.assistedsale.repository.AssistedSaleLeadRepository;
import ai.motoria.assistedsale.repository.AssistedSaleRepository;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.ListingCodePort;
import ai.motoria.common.port.VerificationOrderingPort;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Assisted sale «Cierre Seguro» (add-plan-maestro-comercial D6). The seller asks from its listing accepting the
 * current terms; the backoffice accepts the service, registers the buyers it introduces and confirms the closing with
 * the documented final price and evidence. Only a confirmed closing with an attributable buyer fixes a positive
 * commission, which is charged through the payment port (OmniaBrain when it is the provider). Never before.
 */
@ApplicationScoped
public class AssistedSaleService {

    static final ZoneId COSTA_RICA = ZoneId.of("America/Costa_Rica");

    @Inject
    AssistedSaleRepository repository;

    @Inject
    AssistedSaleLeadRepository leads;

    @Inject
    AssistedSaleSettings settings;

    @Inject
    ListingCodePort listings;

    @Inject
    VerificationOrderingPort verifications;

    @Inject
    ChargePort chargePort;

    // ---------- Terms ----------

    public AssistedSaleViews.Terms terms() {
        AssistedSaleTerms privateTerms = settings.terms(false);
        AssistedSaleTerms dealerTerms = settings.terms(true);
        return new AssistedSaleViews.Terms(settings.enabled(), privateTerms.version(), privateTerms.currency(),
                privateTerms.attributionDays(), privateTerms.credit(),
                new AssistedSaleViews.Rate(privateTerms.rate(), privateTerms.minFee(), privateTerms.maxFee()),
                new AssistedSaleViews.Rate(dealerTerms.rate(), dealerTerms.minFee(), dealerTerms.maxFee()),
                settings.usdCrcRate());
    }

    // ---------- Seller ----------

    @Transactional
    public AssistedSaleViews.Sale request(UUID sellerId, AssistedSaleRequests.Create request) {
        if (!settings.enabled()) {
            throw new BusinessRuleException(AssistedSaleErrorCodes.ASSISTED_SALE_DISABLED,
                    "The assisted sale is not offered now");
        }
        if (!request.accepted()) {
            throw new BusinessRuleException(AssistedSaleErrorCodes.ASSISTED_SALE_TERMS_NOT_ACCEPTED,
                    "The terms must be accepted");
        }
        if (!settings.termsVersion().equals(request.termsVersion())) {
            throw new BusinessRuleException(AssistedSaleErrorCodes.ASSISTED_SALE_TERMS_CHANGED,
                    "The terms changed; read them again");
        }
        ListingCodePort.ListingRef listing = listings.findById(request.listingId())
                .filter(found -> sellerId.equals(found.sellerId()))
                .orElseThrow(() -> new NotFoundException(AssistedSaleErrorCodes.ASSISTED_SALE_LISTING_NOT_AVAILABLE,
                        "Listing not found"));
        if (!listing.published()) {
            throw new BusinessRuleException(AssistedSaleErrorCodes.ASSISTED_SALE_LISTING_NOT_AVAILABLE,
                    "Only a published listing can use the assisted sale");
        }
        if (repository.hasOpen(listing.id())) {
            throw new InvalidStateException(AssistedSaleErrorCodes.ASSISTED_SALE_ALREADY_OPEN,
                    "The listing already has an assisted sale in course");
        }
        AssistedSale sale = AssistedSale.request(listing.id(), listing.code(), listing.name(), sellerId,
                listing.dealer(), listing.plate(), settings.terms(listing.dealer()), Instant.now());
        repository.persist(sale);
        Log.infov("assisted_sale.requested sale={0} listing={1}", sale.getId(), listing.code());
        return toView(sale, false);
    }

    @Transactional
    public List<AssistedSaleViews.Sale> mine(UUID sellerId) {
        return repository.listBySeller(sellerId).stream().map(sale -> toView(sale, false)).toList();
    }

    @Transactional
    public AssistedSaleViews.Sale cancelMine(UUID sellerId, UUID saleId, String reason) {
        AssistedSale sale = lock(saleId);
        if (!sale.getSellerId().equals(sellerId)) {
            throw notFound();
        }
        guard(() -> {
            sale.cancel(reason, "seller:" + sellerId, Instant.now());
            return null;
        });
        return toView(sale, false);
    }

    // ---------- Backoffice ----------

    @Transactional
    public PageResponse<AssistedSaleViews.Sale> list(AssistedSaleStatus status, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        PanacheQuery<AssistedSale> query = repository.page(status, Math.max(page, 0), safeSize);
        return new PageResponse<>(query.list().stream().map(sale -> toView(sale, false)).toList(), Math.max(page, 0),
                safeSize, query.count());
    }

    @Transactional
    public AssistedSaleViews.Sale get(UUID saleId) {
        return toView(repository.findByIdOptional(saleId).orElseThrow(AssistedSaleService::notFound), true);
    }

    @Transactional
    public AssistedSaleViews.Sale accept(UUID saleId, String operator) {
        AssistedSale sale = lock(saleId);
        guard(() -> {
            sale.accept(operator, Instant.now());
            return null;
        });
        return toView(sale, true);
    }

    @Transactional
    public AssistedSaleViews.Sale addLead(UUID saleId, AssistedSaleRequests.AddLead request) {
        AssistedSale sale = lock(saleId);
        guard(() -> {
            sale.assertActive();
            return null;
        });
        LocalDate today = LocalDate.now(COSTA_RICA);
        if (request.introducedOn().isAfter(today)) {
            throw invalid("The introduction date cannot be in the future");
        }
        String phone = request.phone().strip();
        if (phone.replaceAll("\\D", "").length() < 8) {
            throw invalid("Write a phone with at least 8 digits");
        }
        leads.persist(AssistedSaleLead.of(sale.getId(), request.name().strip(), phone, request.introducedOn(),
                request.priorContact(), request.note()));
        return toView(sale, true);
    }

    /**
     * Confirmed closing: fixes the commission (minimum, maximum and credit) and, when positive, opens its charge.
     * Without an attributable buyer the commission is 0 and nothing is charged.
     */
    @Transactional
    public AssistedSaleViews.Sale close(UUID saleId, AssistedSaleRequests.Close request, String operator) {
        AssistedSale sale = lock(saleId);
        LocalDate closedOn = request.closedOn() == null ? LocalDate.now(COSTA_RICA) : request.closedOn();
        if (closedOn.isAfter(LocalDate.now(COSTA_RICA))) {
            throw invalid("The closing date cannot be in the future");
        }
        AssistedSaleLead lead = null;
        if (request.buyerLeadId() != null) {
            lead = leads.findByIdOptional(request.buyerLeadId())
                    .filter(found -> found.getRequestId().equals(sale.getId()))
                    .orElseThrow(() -> new NotFoundException(AssistedSaleErrorCodes.ASSISTED_SALE_LEAD_NOT_FOUND,
                            "The buyer is not registered in this sale"));
        }
        AssistedSaleTerms terms = sale.terms();
        boolean attributed = lead != null && lead.attributableOn(closedOn, terms.attributionDays());
        BigDecimal rate = request.currency().equals(terms.currency()) ? null : settings.usdCrcRate();
        BigDecimal priceInFeeCurrency;
        try {
            priceInFeeCurrency = AssistedSaleCommission.toFeeCurrency(request.finalPrice(), request.currency(),
                    terms.currency(), settings.usdCrcRate());
        } catch (IllegalArgumentException exception) {
            throw invalid(exception.getMessage());
        }
        boolean creditApplies = attributed
                && (request.priorFilePaid() || verifications.paidFor(sale.getSellerId(), sale.getPlate()));
        AssistedSaleCommission.Result result = AssistedSaleCommission.compute(priceInFeeCurrency, terms, attributed,
                creditApplies);
        Instant now = Instant.now();
        AssistedSaleLead buyer = lead;
        guard(() -> {
            sale.close(new AssistedSale.Closing(request.finalPrice(), request.currency(), rate, priceInFeeCurrency,
                    request.evidence(), buyer == null ? null : buyer.getId(), attributed, creditApplies, result,
                    operator, now));
            return null;
        });
        Log.infov("assisted_sale.closed sale={0} attributed={1} commission={2}", sale.getId(), attributed,
                result.commission());
        charge(sale);
        return toView(sale, true);
    }

    /** Issues the commission charge again (expired checkout, or no provider at the closing). */
    @Transactional
    public AssistedSaleViews.Sale retryCharge(UUID saleId) {
        AssistedSale sale = lock(saleId);
        if (!sale.chargeable()) {
            throw new InvalidStateException(AssistedSaleErrorCodes.ASSISTED_SALE_INVALID_STATE, "Nothing to charge");
        }
        charge(sale);
        return toView(sale, true);
    }

    @Transactional
    public AssistedSaleViews.Sale cancel(UUID saleId, String reason, String operator) {
        AssistedSale sale = lock(saleId);
        guard(() -> {
            sale.cancel(reason, operator, Instant.now());
            return null;
        });
        return toView(sale, true);
    }

    // ---------- Helpers ----------

    private void charge(AssistedSale sale) {
        if (!sale.chargeable()) {
            return;
        }
        if (!chargePort.available()) {
            sale.noPaymentProvider();
            Log.warnv("assisted_sale.charge.no_provider sale={0}", sale.getId());
            return;
        }
        ChargeSnapshot charge = chargePort.open(new ChargeRequest(ChargePurpose.ASSISTED_SALE, sale.getId(),
                sale.getSellerId(), sale.getCommission(), sale.getFeeCurrency(),
                "Comisión de venta asistida " + sale.getListingCode()));
        sale.chargeOpened(charge.id());
    }

    private AssistedSale lock(UUID saleId) {
        return repository.findForUpdate(saleId).orElseThrow(AssistedSaleService::notFound);
    }

    private static <T> T guard(Supplier<T> action) {
        try {
            return action.get();
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(AssistedSaleErrorCodes.ASSISTED_SALE_INVALID_STATE, exception.getMessage());
        } catch (IllegalArgumentException exception) {
            throw invalid(exception.getMessage());
        }
    }

    private static NotFoundException notFound() {
        return new NotFoundException(AssistedSaleErrorCodes.ASSISTED_SALE_NOT_FOUND, "Assisted sale not found");
    }

    private static InvalidRequestException invalid(String message) {
        return new InvalidRequestException(AssistedSaleErrorCodes.ASSISTED_SALE_INVALID_DATA, message);
    }

    AssistedSaleViews.Sale toView(AssistedSale sale, boolean backoffice) {
        List<AssistedSaleViews.Lead> leadViews = backoffice ? leads.listByRequest(sale.getId()).stream()
                .map(lead -> new AssistedSaleViews.Lead(lead.getId(), lead.getName(), lead.getPhone(),
                        lead.getIntroducedOn(), lead.isPriorContact(), lead.getNote(),
                        lead.isPriorContact() ? null : lead.getIntroducedOn().plusDays(sale.getAttributionDays())))
                .toList() : null;
        long leadCount = leadViews != null ? leadViews.size() : leads.countByRequest(sale.getId());
        String checkoutUrl = null;
        if (sale.getChargeStatus() == CommissionChargeStatus.PENDING && sale.getChargeId() != null) {
            checkoutUrl = chargePort.find(sale.getChargeId())
                    .filter(charge -> "PENDING".equals(charge.status()))
                    .map(ChargeSnapshot::checkoutUrl)
                    .orElse(null);
        }
        return new AssistedSaleViews.Sale(sale.getId(), sale.getListingId(), sale.getListingCode(),
                sale.getListingTitle(), backoffice ? sale.getSellerId() : null, sale.getSellerKind(), sale.getStatus(),
                sale.getTermsVersion(), sale.getTermsAcceptedAt(), sale.getRate(), sale.getMinFee(), sale.getMaxFee(),
                sale.getFeeCurrency(), sale.getAttributionDays(), sale.getCreditAmount(), sale.getCreatedAt(),
                sale.getAcceptedAt(), sale.getClosedAt(), sale.getFinalPrice(), sale.getFinalCurrency(),
                sale.getExchangeRate(), sale.getFinalPriceFee(), backoffice ? sale.getEvidence() : null,
                backoffice ? sale.getBuyerLeadId() : null, sale.getAttributed(), sale.getCreditApplied(),
                sale.getGrossFee(), sale.getCommission(), sale.getChargeStatus(), sale.getChargeId(), checkoutUrl,
                sale.getCancelledAt(), sale.getCancelReason(), leadCount, leadViews);
    }
}
