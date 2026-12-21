package ai.motoria.coverage.service;

import ai.motoria.coverage.domain.Agreement;
import ai.motoria.coverage.domain.AttributionEvent;
import ai.motoria.coverage.domain.ClaimCase;
import ai.motoria.coverage.domain.ClaimComponent;
import ai.motoria.coverage.domain.Contract;
import ai.motoria.coverage.domain.ContractStatus;
import ai.motoria.coverage.domain.CoverageEvent;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.IncludedWarranty;
import ai.motoria.coverage.domain.Offer;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.domain.RemunerationRule;
import ai.motoria.coverage.domain.RequestStatus;
import ai.motoria.coverage.domain.VehicleInfo;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.integration.PartnerHandoff;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Entity to view. Pure: the services load what each view needs. */
final class CoverageViewMapper {

    private CoverageViewMapper() {
    }

    static CoverageViews.Vehicle vehicle(VehicleInfo vehicle) {
        return new CoverageViews.Vehicle(vehicle.plate(), vehicle.vinPartial(), vehicle.brand(), vehicle.model(),
                vehicle.year(), vehicle.mileage(), vehicle.capturedAt(), vehicle.label());
    }

    static CoverageViews.OfferView offer(Offer offer) {
        return new CoverageViews.OfferView(offer.getId(), offer.getLabel(), offer.getCoverages(), offer.getPlanMonths(),
                offer.getPrice(), offer.getDeductible(), offer.getCurrency(), offer.getValidUntil(),
                offer.getDocumentUrl(), offer.getTerms(), offer.getStatus());
    }

    static CoverageViews.TimelineEntry entry(CoverageEvent event) {
        return new CoverageViews.TimelineEntry(event.getKind().name(), event.getFromStatus(), event.getToStatus(),
                event.getNote(), event.getRecipient(), event.getOccurredAt());
    }

    static CoverageViews.Handoff handoff(PartnerHandoff handoff) {
        return handoff == null ? null
                : new CoverageViews.Handoff(handoff.mode(), handoff.whatsappUrl(), handoff.portalUrl(), handoff.message());
    }

    static CoverageViews.RequestView request(PartnerRequest request, Partner partner, List<Offer> offers,
                                             Contract contract, PartnerHandoff handoff, List<CoverageEvent> timeline) {
        RequestStatus status = request.getStatus();
        // «Asegurado» / «Con garantía activa» only with the contract (design D3); a disbursed loan has none. A policy
        // also needs its document and verified dates (design D13).
        boolean covered = status.isCovered()
                && (request.getProduct() == CoverageProduct.FINANCING || (contract != null
                && contract.getStatus() == ContractStatus.ACTIVE && contract.evidenced()));
        boolean awaitingDecision = request.getProduct() == CoverageProduct.WARRANTY
                && request.getRecordedFailures() != null && request.getPartnerDecisionNote() == null
                && status.isOpen();
        return new CoverageViews.RequestView(request.getId(), request.getCode(), request.getProduct(), status, covered,
                partner == null ? null : partner.getName(), request.getPartnerId(),
                partner == null ? null : partner.getType(), partner == null ? null : partner.getLicense(),
                vehicle(request.vehicle()),
                request.getListingId(), request.getVerificationOrderId(), request.getCreditApplicationId(),
                request.getSource(), request.getStatusNote(), awaitingDecision, request.getCreatedAt(),
                request.getAttributionUntil(), request.getClosingAmount(), request.getClosingCurrency(),
                offers.stream().map(CoverageViewMapper::offer).toList(), contract == null ? null : contract.getId(),
                handoff(handoff), timeline.stream().map(CoverageViewMapper::entry).toList(), request.getOrigin(),
                request.getRequestedPlanMonths(), request.getRequestedPrice(), request.getRequestedCurrency(),
                request.getRvScope());
    }

    static CoverageViews.ContractView contract(Contract contract, Partner partner, String requestCode, Instant now) {
        return new CoverageViews.ContractView(contract.getId(), contract.getProduct(), contract.getNumber(),
                partner == null ? null : partner.getName(), contract.getStartsAt(), contract.getEndsAt(),
                contract.getClaimsChannel(), contract.getPlanMonths(), components(contract), contract.getPremium(),
                contract.getMaxClaimAmount(), contract.getCurrency(), contract.getWaitingDays(),
                contract.getWaitingKm(), contract.getStatus(), contract.inForceAt(now),
                contract.getIncludedWarrantyId() != null, contract.isUpgradeOffered(), contract.getVehicleLabel(),
                contract.getListingId(), requestCode, contract.getDocumentUrl(), contract.getDatesVerifiedAt() != null);
    }

    static List<ClaimComponent> components(Contract contract) {
        return contract.components().stream().sorted().toList();
    }

    static CoverageViews.ClaimView claim(ClaimCase claim, Contract contract, List<CoverageEvent> timeline, Instant now) {
        return new CoverageViews.ClaimView(claim.getId(), claim.getCode(), claim.getContractId(),
                contract == null ? null : contract.getNumber(), claim.getComponent(), claim.getDescription(),
                claim.getMileage(), claim.getStatus(), claim.isPreexisting(), claim.coverageWarnings(),
                claim.getDecisionNote(), claim.getDecisionClause(), claim.getAuthorizedAmount(), claim.getDeductible(),
                claim.getWorkshop(), claim.reviewAvailable(), claim.getReviewRequestedAt(), claim.getStatusSince(),
                claim.getStatusDueAt(), claim.isOverdue() || claim.isLate(now), claim.getCreatedAt(),
                claim.getClosedAt(), timeline.stream().map(CoverageViewMapper::entry).toList());
    }

    static CoverageViews.PartnerView partner(Partner partner) {
        return new CoverageViews.PartnerView(partner.getId(), partner.getName(), partner.getType(),
                partner.getContactEmail(), partner.getWhatsapp(), partner.getPortalUrl(), partner.getClaimsChannel(),
                partner.getBankId(), partner.isDemo(), partner.isActive(), partner.getUpdatedAt(), partner.getLicense());
    }

    static CoverageViews.AgreementView agreement(Agreement agreement, Partner partner, Instant now) {
        return new CoverageViews.AgreementView(agreement.getId(), agreement.getPartnerId(),
                partner == null ? null : partner.getName(), agreement.getProduct(), agreement.getReference(),
                agreement.getSignedAt(), agreement.getValidFrom(), agreement.getValidUntil(),
                agreement.getAttributionDays(), agreement.getComplianceApprovedAt(), agreement.getCurrency(),
                agreement.getNotes(), agreement.isActive(), agreement.inForceAt(now), agreement.payableAt(now),
                agreement.getRules().stream().map(CoverageViewMapper::rule).toList());
    }

    static CoverageViews.RuleView rule(RemunerationRule rule) {
        return new CoverageViews.RuleView(rule.getId(), rule.getEvent(), rule.getMode(), rule.getAmount(),
                rule.getPercent(), rule.getMinAmount(), rule.getMaxAmount(), rule.isDeductAdvance());
    }

    static CoverageViews.AttributionLine line(AttributionEvent event, Map<UUID, PartnerRequest> requests) {
        PartnerRequest request = requests.get(event.getRequestId());
        return new CoverageViews.AttributionLine(event.getId(), event.getRequestId(),
                request == null ? null : request.getCode(), request == null ? null : request.getProduct(),
                event.getKind(), event.getRuleEvent(), event.getBaseAmount(), event.getCurrency(),
                event.getExpectedAmount(), event.isAttributable(), event.getReason(), event.getPeriod(),
                event.getOccurredAt(), event.getLineStatus(), event.getLineNote());
    }

    static CoverageViews.IncludedView included(IncludedWarranty warranty, String checkoutUrl, Instant now) {
        return new CoverageViews.IncludedView(warranty.getId(), warranty.getListingId(), warranty.getStatus(),
                warranty.getSurcharge(), warranty.getCurrency(), warranty.getPlanMonths(), warranty.getTermsVersion(),
                checkoutUrl, warranty.getPaidAt(), warranty.getCertificationValidUntil(),
                warranty.sellsWithWarranty(now), warranty.getSoldAt(), warranty.getContractId(),
                warranty.getClosedAt(), warranty.getCloseReason(), warranty.getCreatedAt());
    }
}
