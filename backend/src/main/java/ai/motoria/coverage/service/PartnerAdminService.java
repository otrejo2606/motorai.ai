package ai.motoria.coverage.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.coverage.domain.Agreement;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerType;
import ai.motoria.coverage.domain.RemunerationRule;
import ai.motoria.coverage.domain.RuleMode;
import ai.motoria.coverage.dto.CoverageRequests;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.exception.CoverageErrorCodes;
import ai.motoria.coverage.repository.AgreementRepository;
import ai.motoria.coverage.repository.PartnerRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Partners and agreements (design D5): the amounts are configuration loaded by the backoffice, never code. A rule
 * counts only while its agreement is signed and in force; an insurance rule also needs the compliance approval.
 */
@ApplicationScoped
public class PartnerAdminService {

    @Inject
    PartnerRepository partners;

    @Inject
    AgreementRepository agreements;

    @Transactional
    public List<CoverageViews.PartnerView> partners() {
        return partners.all().stream().map(CoverageViewMapper::partner).toList();
    }

    @Audited
    @Transactional
    public CoverageViews.PartnerView createPartner(CoverageRequests.SavePartner data) {
        Partner partner = invalidData(() -> Partner.create(data.name(), data.type()));
        apply(partner, data);
        partners.persist(partner);
        return CoverageViewMapper.partner(partner);
    }

    @Audited
    @Transactional
    public CoverageViews.PartnerView updatePartner(UUID partnerId, CoverageRequests.SavePartner data) {
        Partner partner = partner(partnerId);
        if (partner.getType() != data.type()) {
            throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA, "The partner type cannot change");
        }
        invalidData(() -> {
            partner.rename(data.name());
            return partner;
        });
        apply(partner, data);
        return CoverageViewMapper.partner(partner);
    }

    private static void apply(Partner partner, CoverageRequests.SavePartner data) {
        invalidData(() -> {
            partner.contact(data.contactEmail(), data.whatsapp(), data.portalUrl(), data.claimsChannel());
            partner.license(data.license());
            return partner;
        });
        partner.markDemo(data.demo());
        partner.setActive(data.active());
    }

    @Transactional
    public List<CoverageViews.AgreementView> agreements(UUID partnerId) {
        Instant now = Instant.now();
        Map<UUID, Partner> byId = partners.listAll().stream().collect(Collectors.toMap(Partner::getId, Function.identity()));
        List<Agreement> list = partnerId == null ? agreements.listAll() : agreements.forPartner(partnerId);
        return list.stream().map(agreement -> CoverageViewMapper.agreement(agreement, byId.get(agreement.getPartnerId()),
                now)).toList();
    }

    @Audited
    @Transactional
    public CoverageViews.AgreementView createAgreement(CoverageRequests.SaveAgreement data) {
        Partner partner = partner(data.partnerId());
        boolean broker = data.product() == CoverageProduct.INSURANCE
                && partner.getType() == PartnerType.INSURANCE_BROKER;
        if (partner.getType() != data.product().partnerType() && !broker) {
            throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA,
                    "The partner does not offer this product");
        }
        Agreement agreement = invalidData(() -> Agreement.create(partner.getId(), data.product(), data.validFrom(),
                data.currency()));
        apply(agreement, data);
        agreements.persist(agreement);
        return CoverageViewMapper.agreement(agreement, partner, Instant.now());
    }

    @Audited
    @Transactional
    public CoverageViews.AgreementView updateAgreement(UUID agreementId, CoverageRequests.SaveAgreement data) {
        Agreement agreement = agreements.findByIdOptional(agreementId)
                .orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_AGREEMENT_NOT_FOUND,
                        "Agreement not found"));
        if (!agreement.getPartnerId().equals(data.partnerId()) || agreement.getProduct() != data.product()) {
            throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA,
                    "The partner and product of an agreement cannot change");
        }
        apply(agreement, data);
        return CoverageViewMapper.agreement(agreement, partner(agreement.getPartnerId()), Instant.now());
    }

    private static void apply(Agreement agreement, CoverageRequests.SaveAgreement data) {
        invalidData(() -> {
            agreement.validity(data.validFrom(), data.validUntil());
            if (data.attributionDays() != null) {
                agreement.attributionDays(data.attributionDays());
            }
            agreement.details(data.reference(), data.notes());
            if (data.signedAt() != null) {
                agreement.sign(data.signedAt());
            }
            agreement.approveCompliance(data.complianceApprovedAt());
            agreement.setActive(data.active());
            agreement.replaceRules(rules(data.rules()));
            return agreement;
        });
    }

    static List<RemunerationRule> rules(List<CoverageRequests.SaveRule> data) {
        List<RemunerationRule> rules = new ArrayList<>();
        Set<Object> seen = new HashSet<>();
        for (CoverageRequests.SaveRule rule : data == null ? List.<CoverageRequests.SaveRule>of() : data) {
            if (!seen.add(rule.event())) {
                throw new IllegalArgumentException("One rule per event");
            }
            rules.add(rule.mode() == RuleMode.FIXED ? RemunerationRule.fixed(rule.event(), rule.amount())
                    : RemunerationRule.percent(rule.event(), rule.percent(), rule.minAmount(), rule.maxAmount(),
                    rule.deductAdvance()));
        }
        return rules;
    }

    Partner partner(UUID partnerId) {
        return partners.findByIdOptional(partnerId)
                .orElseThrow(() -> new NotFoundException(CoverageErrorCodes.COVERAGE_PARTNER_NOT_FOUND,
                        "Partner not found"));
    }

    private static <T> T invalidData(java.util.function.Supplier<T> action) {
        try {
            return action.get();
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(CoverageErrorCodes.COVERAGE_INVALID_DATA, exception.getMessage());
        }
    }
}
