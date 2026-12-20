package ai.motoria.coverage.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.CertificationSnapshot;
import ai.motoria.common.port.CertificationStatusPort;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.ListingInspectionPort;
import ai.motoria.common.port.ListingInspectionSnapshot;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.port.UserLookupPort;
import ai.motoria.coverage.domain.ClaimComponent;
import ai.motoria.coverage.domain.Contract;
import ai.motoria.coverage.domain.CoverageEvent;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.IncludedWarranty;
import ai.motoria.coverage.domain.IncludedWarrantyStatus;
import ai.motoria.coverage.domain.PremiumPayable;
import ai.motoria.coverage.dto.CoverageRequests;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.exception.CoverageErrorCodes;
import ai.motoria.coverage.repository.ContractRepository;
import ai.motoria.coverage.repository.IncludedWarrantyRepository;
import ai.motoria.coverage.repository.PremiumPayableRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Warranty included in the certification (add-respaldo-aliados, design D11). The seller pays the surcharge with the
 * certification; Motoria adds the car to its collective policy with the insurer; the buyer becomes the insured on the
 * sale date and the premium is then owed to the insurer. A certification that ends without a sale activates nothing.
 */
@ApplicationScoped
public class IncludedWarrantyService {

    @Inject
    IncludedWarrantyRepository repository;

    @Inject
    ContractRepository contracts;

    @Inject
    PremiumPayableRepository premiums;

    @Inject
    CoverageSettings settings;

    @Inject
    ChargePort chargePort;

    @Inject
    ListingSalePort listingSalePort;

    @Inject
    ListingInspectionPort listingInspectionPort;

    @Inject
    CertificationStatusPort certificationStatusPort;

    @Inject
    UserLookupPort userLookupPort;

    @Inject
    VehicleResolver vehicleResolver;

    @Inject
    CoverageTimeline timeline;

    @Inject
    CoverageNotifier notifier;

    public CoverageViews.IncludedOffer offer() {
        boolean available = settings.includedConfigured() && chargePort.available();
        return new CoverageViews.IncludedOffer(available, settings.includedSurcharge().orElse(null),
                settings.includedTotalReference().orElse(null), settings.includedCurrency(),
                settings.includedPlanMonths(), ClaimComponent.POWERTRAIN.stream().sorted().toList(),
                settings.includedWaitingDays(), settings.includedWaitingKm(), settings.includedTermsVersion());
    }

    // ---------- Seller ----------

    @Audited
    @Transactional
    public CoverageViews.IncludedView enroll(UUID sellerId, CoverageRequests.EnrollIncluded request) {
        CoverageViews.IncludedOffer offer = offer();
        if (!offer.available()) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_INCLUDED_NOT_AVAILABLE,
                    "The included warranty is not offered yet");
        }
        if (!request.termsAccepted()) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_CONSENT_REQUIRED,
                    "The conditions of the included warranty must be accepted");
        }
        if (offer.surcharge().compareTo(request.acceptedSurcharge()) != 0) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_INCLUDED_PRICE_MISMATCH,
                    "The price changed; review it before paying");
        }
        ListingInspectionSnapshot listing = listingInspectionPort.findForInspection(request.listingId())
                .orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_LISTING_NOT_FOUND,
                        "Listing not found"));
        if (!listing.sellerId().equals(sellerId)) {
            throw new ForbiddenOperationException(CoverageErrorCodes.COVERAGE_LISTING_NOT_FOUND, "Not your listing");
        }
        if (!listing.isActive() || !listing.isCar()) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_INCLUDED_NOT_AVAILABLE,
                    "Only an active car listing can be sold with the warranty");
        }
        if (repository.openForListing(request.listingId()).isPresent()) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INCLUDED_ALREADY,
                    "The listing already has the included warranty");
        }
        IncludedWarranty warranty = IncludedWarranty.enroll(request.listingId(), sellerId, offer.surcharge(),
                offer.currency(), offer.planMonths(), offer.termsVersion());
        repository.persist(warranty);
        try {
            repository.flush();
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INCLUDED_ALREADY,
                        "The listing already has the included warranty");
            }
            throw exception;
        }
        ChargeSnapshot charge = chargePort.open(new ChargeRequest(ChargePurpose.INCLUDED_WARRANTY, warranty.getId(),
                sellerId, offer.surcharge(), offer.currency(), "Garantía incluida en la certificación"));
        warranty.attachCharge(charge.id());
        timeline.status(CoverageEvent.Subject.INCLUDED_WARRANTY, warranty.getId(), null, warranty.getStatus(),
                "Condiciones " + warranty.getTermsVersion(), Instant.now());
        return CoverageViewMapper.included(warranty, charge.checkoutUrl(), Instant.now());
    }

    @Transactional
    public List<CoverageViews.IncludedView> mine(UUID sellerId, UUID listingId) {
        Instant now = Instant.now();
        return repository.forSeller(sellerId).stream()
                .filter(warranty -> listingId == null || listingId.equals(warranty.getListingId()))
                .map(warranty -> CoverageViewMapper.included(warranty, checkout(warranty), now)).toList();
    }

    // ---------- Public ----------

    /** «Se vende con garantía»: on sale and the certification of the listing still current (checked now). */
    @Transactional
    public CoverageViews.PublicListingWarranty forListing(UUID listingId) {
        Instant now = Instant.now();
        Optional<IncludedWarranty> warranty = repository.openForListing(listingId)
                .filter(value -> value.sellsWithWarranty(now));
        boolean current = warranty.isPresent() && certificationStatusPort.findCurrentByListing(listingId)
                .filter(cert -> cert.isActiveAt(now) && cert.id().equals(warranty.get().getCertificationId()))
                .isPresent();
        if (!current) {
            return new CoverageViews.PublicListingWarranty(listingId, false, null, null, List.of(), null);
        }
        IncludedWarranty value = warranty.get();
        return new CoverageViews.PublicListingWarranty(listingId, true, value.getCertificationValidUntil(),
                value.getPlanMonths(), ClaimComponent.POWERTRAIN.stream().sorted().toList(), value.getTermsVersion());
    }

    /** For listing cards: ids of the listings sold with the warranty (relies on the refresh job for revocations). */
    @Transactional
    public List<UUID> listingsWithWarranty(Collection<UUID> listingIds) {
        Instant now = Instant.now();
        return repository.onSaleForListings(listingIds).stream().filter(value -> value.sellsWithWarranty(now))
                .map(IncludedWarranty::getListingId).distinct().toList();
    }

    // ---------- Lifecycle ----------

    /**
     * Follows the certification of the listing: issued → ON_SALE; ended without a sale → EXPIRED_UNSOLD (no coverage,
     * no premium). A SOLD listing waits for the operator to register the buyer and the sale date.
     */
    @Transactional
    public boolean refresh(UUID warrantyId, Instant now) {
        IncludedWarranty warranty = repository.findForUpdate(warrantyId).orElse(null);
        if (warranty == null) {
            return false;
        }
        return refresh(warranty, now);
    }

    boolean refresh(IncludedWarranty warranty, Instant now) {
        IncludedWarrantyStatus before = warranty.getStatus();
        if (before != IncludedWarrantyStatus.AWAITING_CERTIFICATION && before != IncludedWarrantyStatus.ON_SALE) {
            return false;
        }
        Optional<CertificationSnapshot> certification = certificationStatusPort
                .findCurrentByListing(warranty.getListingId()).filter(cert -> cert.isActiveAt(now));
        boolean sold = listingSalePort.findSale(warranty.getListingId())
                .map(sale -> sale.status() == ListingStatus.SOLD).orElse(false);
        if (certification.isPresent() && !sold) {
            CertificationSnapshot cert = certification.get();
            if (!cert.id().equals(warranty.getCertificationId())
                    || !cert.validUntil().equals(warranty.getCertificationValidUntil())) {
                warranty.certified(cert.id(), cert.validUntil());
            }
        } else if (!sold) {
            warranty.expireIfUnsold(now);
        }
        if (warranty.getStatus() != before) {
            timeline.status(CoverageEvent.Subject.INCLUDED_WARRANTY, warranty.getId(), before, warranty.getStatus(),
                    warranty.getCloseReason(), now);
            if (warranty.getStatus() == IncludedWarrantyStatus.EXPIRED_UNSOLD) {
                notifier.notify(warranty.getSellerId(), "Su anuncio dejó de mostrar «Se vende con garantía»",
                        "La certificación venció sin que se registrara la venta, así que la garantía incluida no se"
                                + " activó. Si renueva la certificación, puede volver a incluirla.");
            }
            return true;
        }
        return false;
    }

    @Transactional
    public int refreshWaiting(Instant now, int limit) {
        int changed = 0;
        for (IncludedWarranty warranty : repository.waiting(limit)) {
            if (refresh(warranty, now)) {
                changed++;
            }
        }
        return changed;
    }

    // ---------- Backoffice ----------

    @Transactional
    public PageResponse<CoverageViews.BackofficeIncluded> tray(IncludedWarrantyStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        PanacheQuery<IncludedWarranty> query = repository.tray(status, safePage, safeSize);
        List<IncludedWarranty> list = query.list();
        Map<UUID, PremiumPayable> premiumByWarranty = list.isEmpty() ? Map.of()
                : premiums.list("includedWarrantyId in ?1", list.stream().map(IncludedWarranty::getId).toList())
                .stream().collect(Collectors.toMap(PremiumPayable::getIncludedWarrantyId, Function.identity()));
        Instant now = Instant.now();
        return new PageResponse<>(list.stream().map(warranty -> backoffice(warranty,
                premiumByWarranty.get(warranty.getId()), now)).toList(), safePage, safeSize, query.count());
    }

    /**
     * Registers the sale (design D11): the coverage passes to the buyer on the sale date, if the certification was
     * current that day; the premium to the insurer is recorded and the buyer is offered the upgrade.
     */
    @Audited
    @Transactional
    public CoverageViews.BackofficeIncluded registerSale(UUID warrantyId, CoverageRequests.RegisterSale sale) {
        IncludedWarranty warranty = find(warrantyId);
        Instant now = Instant.now();
        if (sale.saleDate().isAfter(now)) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_INVALID_DATA, "The sale date is in the future");
        }
        ListingSaleSnapshot listing = listingSalePort.findSale(warranty.getListingId())
                .orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_LISTING_NOT_FOUND, "Listing not found"));
        if (listing.status() != ListingStatus.SOLD) {
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_LISTING_NOT_SOLD,
                    "Mark the listing as sold before registering the sale");
        }
        UUID buyerId = userLookupPort.findUserIdByEmail(sale.buyerEmail().strip())
                .orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_BUYER_NOT_FOUND,
                        "No Motoria profile with that e-mail"));
        return backoffice(activate(warranty, buyerId, sale.saleDate(), sale.mileage(), listing, now),
                premiums.forIncludedWarranty(warrantyId).orElse(null), now);
    }

    IncludedWarranty activate(IncludedWarranty warranty, UUID buyerId, Instant saleDate, Integer mileage,
                              ListingSaleSnapshot listing, Instant now) {
        if (warranty.getStatus() != IncludedWarrantyStatus.ON_SALE) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE,
                    "The included warranty is not on sale");
        }
        if (!warranty.certificationCurrentAt(saleDate)) {
            IncludedWarrantyStatus before = warranty.getStatus();
            warranty.certificationLost("La certificación no estaba vigente en la fecha de la venta", now);
            timeline.status(CoverageEvent.Subject.INCLUDED_WARRANTY, warranty.getId(), before, warranty.getStatus(),
                    warranty.getCloseReason(), now);
            throw new BusinessRuleException(CoverageErrorCodes.COVERAGE_CERTIFICATION_NOT_CURRENT,
                    "The certification was not current on the sale date");
        }
        String policy = settings.includedPolicyNumber().orElseThrow(() -> new BusinessRuleException(
                CoverageErrorCodes.COVERAGE_INCLUDED_NOT_AVAILABLE, "The collective policy is not configured"));
        String channel = settings.includedClaimsChannel().orElseThrow(() -> new BusinessRuleException(
                CoverageErrorCodes.COVERAGE_INCLUDED_NOT_AVAILABLE, "The claims channel is not configured"));
        UUID partnerId = settings.includedPartnerId().orElse(null);
        Instant ends = ZonedDateTime.ofInstant(saleDate, ai.motoria.coverage.domain.Agreement.ZONE)
                .plusMonths(warranty.getPlanMonths()).toInstant();
        Contract contract = Contract.issue(CoverageProduct.WARRANTY, null, warranty.getId(), buyerId, partnerId,
                policy + "-" + warranty.getId().toString().substring(0, 8).toUpperCase(), saleDate, ends, channel,
                new Contract.Terms(warranty.getPlanMonths(), EnumSet.copyOf(ClaimComponent.POWERTRAIN), null,
                        settings.includedMaxClaim().orElse(null), warranty.getCurrency(),
                        settings.includedWaitingDays(), settings.includedWaitingKm(), mileage, null));
        String title = listing == null ? null : listing.title();
        contract.describeVehicle(warranty.getListingId(), title, vehicleResolver.failuresOfListing(warranty.getListingId()));
        contract.offerUpgrade();
        contracts.persist(contract);
        IncludedWarrantyStatus before = warranty.getStatus();
        warranty.activate(buyerId, saleDate, contract);
        BigDecimal premium = settings.includedPremium().orElse(BigDecimal.ZERO);
        premiums.persist(PremiumPayable.owe(warranty.getId(), partnerId, premium, warranty.getCurrency(),
                saleDate.plus(settings.includedPremiumDue())));
        timeline.status(CoverageEvent.Subject.INCLUDED_WARRANTY, warranty.getId(), before, warranty.getStatus(),
                "Venta registrada; póliza " + contract.getNumber(), now);
        notifier.notify(buyerId, "Su carro tiene garantía activa",
                "La garantía incluida de " + warranty.getPlanMonths() + " meses (motor y transmisión) quedó a su nombre."
                        + " Número " + contract.getNumber() + ". Reclamos: " + channel + ". Puede ampliarla a 6 o 12"
                        + " meses con cobertura completa desde «Mis respaldos». No reemplaza la garantía legal del vendedor.");
        Log.infov("coverage.included.activated warranty={0} contract={1}", warranty.getId(), contract.getId());
        return warranty;
    }

    @Audited
    @Transactional
    public CoverageViews.BackofficeIncluded markPremiumPaid(UUID warrantyId) {
        IncludedWarranty warranty = find(warrantyId);
        PremiumPayable premium = premiums.forIncludedWarranty(warrantyId)
                .orElseThrow(() -> new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE,
                        "No premium is owed: the warranty was not activated by a sale"));
        try {
            premium.markPaid(Instant.now());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(CoverageErrorCodes.COVERAGE_INVALID_STATE, exception.getMessage());
        }
        return backoffice(warranty, premium, Instant.now());
    }

    @Transactional
    public CoverageViews.BackofficeIncluded refreshOne(UUID warrantyId) {
        IncludedWarranty warranty = find(warrantyId);
        refresh(warranty, Instant.now());
        return backoffice(warranty, premiums.forIncludedWarranty(warrantyId).orElse(null), Instant.now());
    }

    private IncludedWarranty find(UUID warrantyId) {
        return repository.findForUpdate(warrantyId)
                .orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_INCLUDED_NOT_FOUND,
                        "Included warranty not found"));
    }

    private String checkout(IncludedWarranty warranty) {
        if (warranty.getStatus() != IncludedWarrantyStatus.PENDING_PAYMENT || warranty.getChargeId() == null) {
            return null;
        }
        return chargePort.find(warranty.getChargeId()).map(ChargeSnapshot::checkoutUrl).orElse(null);
    }

    private CoverageViews.BackofficeIncluded backoffice(IncludedWarranty warranty, PremiumPayable premium, Instant now) {
        return new CoverageViews.BackofficeIncluded(CoverageViewMapper.included(warranty, null, now),
                warranty.getSellerId(), warranty.getBuyerId(), premium == null ? null : premium.getStatus(),
                premium == null ? null : premium.getAmount(), premium == null ? null : premium.getCurrency(),
                premium == null ? null : premium.getDueAt(), premium == null ? null : premium.getId());
    }
}
