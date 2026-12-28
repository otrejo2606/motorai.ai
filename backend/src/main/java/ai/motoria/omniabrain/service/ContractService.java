package ai.motoria.omniabrain.service;

import ai.motoria.common.port.AgencyEntitlementPort;
import ai.motoria.common.port.AgencyPlanPort;
import ai.motoria.omniabrain.domain.AgencyContract;
import ai.motoria.omniabrain.domain.LogDirection;
import ai.motoria.omniabrain.repository.AgencyContractRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Agency contracts as OmniaBrain reports them (design D2) and the rights that follow. Motoria only applies them: a
 * suspended or ended agency publishes no new listing; its current listings stay visible until the paid period ends.
 */
@ApplicationScoped
public class ContractService implements AgencyEntitlementPort {

    @Inject
    AgencyContractRepository repository;

    @Inject
    OmniaBrainSettings settings;

    @Inject
    IntegrationLog log;

    @Inject
    AgencyPlanPort plans;

    /**
     * Applies a contract change (webhook, operator or simulator).
     *
     * @return false when the change is older than the last one applied
     * @throws IllegalStateException for an invalid transition; IllegalArgumentException for invalid data
     */
    @Transactional(Transactional.TxType.MANDATORY)
    public boolean apply(UUID dealerId, AgencyContract.Change requested, LogDirection direction, String eventId) {
        AgencyContract.Change change = withPlanLimit(requested);
        Optional<AgencyContract> current = repository.lock(dealerId);
        boolean applied;
        if (current.isEmpty()) {
            AgencyContract.validate(null, change);
            repository.persist(AgencyContract.first(dealerId, change));
            applied = true;
        } else {
            applied = current.get().update(change);
        }
        log.record(direction, "contract.status_changed", eventId, change.contractRef(), applied ? change.status().name()
                : "OUT_OF_ORDER", "dealer=" + dealerId + " plan=" + change.plan());
        Log.infov("omniabrain.contract dealer={0} status={1} applied={2}", dealerId, change.status(), applied);
        return applied;
    }

    /**
     * A configured plan (add-plan-maestro-comercial D5) defines the listing limit: AGENCIA-25 allows 25 listings at once
     * whatever limit came with the change. A plan that is not configured (a quoted agreement above the largest plan)
     * keeps the limit given with the change.
     */
    AgencyContract.Change withPlanLimit(AgencyContract.Change change) {
        if (plans == null) {
            return change;
        }
        return plans.find(change.plan())
                .filter(plan -> !Integer.valueOf(plan.maxListings()).equals(change.maxListings()))
                .map(plan -> new AgencyContract.Change(change.contractRef(), change.status(), plan.code(),
                        plan.maxListings(), change.limitsJson(), change.periodEnd(), change.occurredAt(),
                        change.source()))
                .orElse(change);
    }

    /** The configured plan of a contract, if its plan code is one of them. */
    public Optional<AgencyPlanPort.Plan> plan(AgencyContract contract) {
        return plans == null ? Optional.empty() : plans.find(contract.getPlan());
    }

    @Override
    @Transactional
    public Optional<Entitlement> find(UUID dealerId) {
        if (!settings.enabled() || dealerId == null) {
            return Optional.empty();
        }
        return repository.findByIdOptional(dealerId).map(ContractService::entitlement);
    }

    @Transactional
    public Optional<AgencyContract> get(UUID dealerId) {
        return repository.findByIdOptional(dealerId);
    }

    @Transactional
    public List<AgencyContract> recent(int limit) {
        return repository.recent(Math.min(Math.max(limit, 1), 500));
    }

    static Entitlement entitlement(AgencyContract contract) {
        return new Entitlement(contract.getContractRef(), contract.getStatus().name(), contract.getPlan(),
                contract.getMaxListings(), contract.getPeriodEnd());
    }
}
