package ai.motoria.ai.service;

import ai.motoria.ai.domain.MaintenancePlan;
import ai.motoria.ai.dto.PricingRequests;
import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.repository.MaintenancePlanRepository;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.AuditSubject;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Reference maintenance plan loaded by an ADMIN (add-costo-de-uso): lines of a brand and model or of a segment, each
 * with its declared source. Lines are retired, never edited. Motoria never fills this in by itself.
 */
@ApplicationScoped
public class MaintenancePlanService {

    static final int MAX_PAGE_SIZE = 100;

    @Inject
    MaintenancePlanRepository repository;

    @Inject
    PricingSettings settings;

    @Inject
    OwnershipCostSettings ownershipCostSettings;

    @Transactional
    public PageResponse<PricingViews.MaintenancePlanView> list(String country, boolean activeOnly, int page,
                                                               int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        PanacheQuery<MaintenancePlan> query = repository.page(country(country), activeOnly, safePage, safeSize);
        return new PageResponse<>(query.list().stream().map(PricingViewMapper::maintenancePlan).toList(), safePage,
                safeSize, query.count());
    }

    @Transactional
    public PricingViews.MaintenancePlanView create(PricingRequests.CreateMaintenancePlan request) {
        List<String> problems = problems(request);
        if (!problems.isEmpty()) {
            throw new InvalidRequestException(AiErrorCodes.MAINTENANCE_PLAN_INVALID,
                    "The maintenance plan line is not valid", problems);
        }
        MaintenancePlan plan = MaintenancePlan.load(new MaintenancePlan.Data(country(request.countryCode()),
                ReferencePriceService.blankToNull(request.brand()), ReferencePriceService.blankToNull(request.model()),
                ReferencePriceService.blankToNull(request.vehicleSize()), request.yearFrom(), request.yearTo(),
                request.serviceKind(), request.intervalKm(), request.intervalMonths(), request.costMin(),
                request.costMax(), request.currency(), request.sourceName().trim(), request.sourceDate(),
                ReferencePriceService.blankToNull(request.notes())));
        repository.persist(plan);
        return PricingViewMapper.maintenancePlan(plan);
    }

    @Transactional
    public PricingViews.MaintenancePlanView deactivate(UUID id) {
        MaintenancePlan plan = repository.findByIdOptional(id)
                .orElseThrow(() -> new NotFoundException(AiErrorCodes.MAINTENANCE_PLAN_NOT_FOUND,
                        "The maintenance plan line does not exist"));
        plan.deactivate(AuditSubject.current(), Instant.now());
        return PricingViewMapper.maintenancePlan(plan);
    }

    /** Values in force of the fuel cost estimate, for the backoffice (read only). */
    public PricingViews.OwnershipCostConfig config() {
        OwnershipCostCalculator.FuelPrices prices = ownershipCostSettings.prices();
        return new PricingViews.OwnershipCostConfig(prices.annualKm(), prices.currency(), prices.gasoline(),
                prices.diesel(), prices.electricityKwh(), prices.effectiveDate(), prices.source());
    }

    /** Names of what is wrong with a line; empty when it is valid. */
    static List<String> problems(PricingRequests.CreateMaintenancePlan request) {
        List<String> problems = new ArrayList<>();
        boolean brand = request.brand() != null && !request.brand().isBlank();
        boolean model = request.model() != null && !request.model().isBlank();
        boolean size = request.vehicleSize() != null && !request.vehicleSize().isBlank();
        if (brand != model || brand == size) {
            // A brand and model, or a segment: one of both and never a mix.
            problems.add("scope");
        }
        if ((request.yearFrom() == null) != (request.yearTo() == null)
                || request.yearFrom() != null && request.yearTo() < request.yearFrom()) {
            problems.add("yearRange");
        }
        if (request.intervalKm() == null && request.intervalMonths() == null) {
            problems.add("interval");
        }
        if (request.costMin() != null && request.costMax() != null
                && request.costMax().compareTo(request.costMin()) < 0) {
            problems.add("costRange");
        }
        return problems;
    }

    private String country(String requested) {
        return requested == null || requested.isBlank() ? settings.country() : requested;
    }
}
