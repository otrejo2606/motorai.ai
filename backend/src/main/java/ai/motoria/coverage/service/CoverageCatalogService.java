package ai.motoria.coverage.service;

import ai.motoria.coverage.domain.ClaimComponent;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerType;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.repository.AgreementRepository;
import ai.motoria.coverage.repository.PartnerRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What the portal shows before the buyer asks (add-respaldo-aliados):
 * <ul>
 * <li>D12, the optional warranty: plans with their starting prices, engine and transmission first, exclusions,
 * deductible, cap, waiting period, workshops and target times. Values the provider has not confirmed in writing go out
 * empty, and the portal says «por confirmar con el aliado».</li>
 * <li>D13, the insurance broker: its configured name and license, and whether it can take requests.</li>
 * </ul>
 */
@ApplicationScoped
public class CoverageCatalogService {

    @Inject
    CoverageSettings settings;

    @Inject
    PartnerRepository partners;

    @Inject
    AgreementRepository agreements;

    @Transactional
    public CoverageViews.WarrantyCatalog warranty() {
        Map<Integer, BigDecimal> prices = settings.warrantyPlanPrices();
        Set<Integer> enabled = settings.warrantyEnabledMonths();
        List<CoverageViews.WarrantyPlan> plans = prices.entrySet().stream()
                .map(entry -> new CoverageViews.WarrantyPlan(entry.getKey(), entry.getValue(),
                        enabled.contains(entry.getKey())))
                .toList();
        Instant now = Instant.now();
        boolean confirmed = partners.activeOfType(PartnerType.WARRANTY_PROVIDER).stream()
                .anyMatch(partner -> agreements.inForce(partner.getId(), CoverageProduct.WARRANTY, now).isPresent());
        return new CoverageViews.WarrantyCatalog(settings.warrantyCurrency(), plans,
                ClaimComponent.POWERTRAIN.stream().sorted().toList(), settings.warrantyExclusions(),
                settings.warrantyDeductible().orElse(null), settings.warrantyMaxClaim().orElse(null),
                settings.warrantyWaitingDays(), settings.warrantyWaitingKm(), settings.warrantyWorkshops().orElse(null),
                settings.slaInReview().toHours(), settings.slaDiagnosis().toHours(), settings.slaQuoted().toHours(),
                settings.warrantyTermsVersion(), confirmed);
    }

    @Transactional
    public CoverageViews.InsuranceBroker broker() {
        boolean available = brokerPartner().isPresent();
        return new CoverageViews.InsuranceBroker(available, settings.brokerName(),
                settings.brokerLicense().orElse(null));
    }

    /**
     * The broker's partner row: the configured id, otherwise the first active partner of type INSURANCE_BROKER. Empty
     * while the broker is turned off or not registered (the portal then hides «Solicitar contacto de …»).
     */
    @Transactional
    public Optional<Partner> brokerPartner() {
        if (!settings.brokerEnabled()) {
            return Optional.empty();
        }
        Optional<java.util.UUID> configured = settings.brokerPartnerId();
        if (configured.isPresent()) {
            return partners.findByIdOptional(configured.get())
                    .filter(partner -> partner.isActive() && partner.getType() == PartnerType.INSURANCE_BROKER);
        }
        return partners.activeOfType(PartnerType.INSURANCE_BROKER).stream().findFirst();
    }
}
