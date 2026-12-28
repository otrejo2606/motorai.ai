package ai.motoria.parts.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.common.port.UserLookupPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.parts.domain.OfferStatus;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.OrderStatus;
import ai.motoria.parts.domain.SettlementPeriod;
import ai.motoria.parts.domain.StoreOperator;
import ai.motoria.parts.domain.StoreStatus;
import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.parts.repository.PartOfferRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import ai.motoria.parts.repository.PartsOrderRepository;
import ai.motoria.parts.repository.StoreLedgerRepository;
import ai.motoria.parts.repository.StoreOperatorRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Partner stores (add-marketplace-accesorios: tire stores, parts, accessories, audio): a person asks to join from the portal, the backoffice approves the
 * store with its commission (the applicant becomes its first operator), suspends or reactivates it, and adds or removes
 * operators. Operators also need the STORE role in Keycloak.
 */
@ApplicationScoped
public class StoreService {

    @Inject
    PartsStoreRepository stores;

    @Inject
    StoreOperatorRepository operators;

    @Inject
    PartOfferRepository offers;

    @Inject
    PartsOrderRepository orders;

    @Inject
    StoreLedgerRepository ledger;

    @Inject
    UserLookupPort userLookup;

    @Inject
    UserContactPort userContacts;

    @Inject
    CurrentUser currentUser;

    @Inject
    PartsSettings settings;

    // ---------- applicant ----------

    @Transactional
    @Audited
    public PartsViews.Store apply(PartsRequests.StoreProfile request) {
        UUID applicant = currentUser.id();
        boolean open = stores.ofApplicant(applicant).stream().anyMatch(store -> store.getStatus() == StoreStatus.PENDING);
        if (open) {
            throw new BusinessRuleException(PartsErrorCodes.PARTS_STORE_STATE, "There is already a pending application");
        }
        PartsStore store;
        try {
            store = PartsStore.apply(applicant, profile(request));
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_STORE_INVALID, exception.getMessage(),
                    List.of(exception.getMessage()));
        }
        stores.persist(store);
        Log.infov("parts.store.applied store={0}", store.getId());
        return view(store);
    }

    @Transactional
    public List<PartsViews.Store> mine() {
        return stores.ofApplicant(currentUser.id()).stream().map(this::view).toList();
    }

    // ---------- operator ----------

    public UUID myStoreId() {
        return operators.storeOf(currentUser.id())
                .orElseThrow(() -> new ForbiddenOperationException(PartsErrorCodes.PARTS_NOT_STORE_OPERATOR,
                        "The signed-in person does not answer for any store"));
    }

    @Transactional
    public PartsViews.Store myStore() {
        return view(store(myStoreId()));
    }

    /** The store of the operator, which must be active to sell. */
    PartsStore myActiveStore() {
        PartsStore store = store(myStoreId());
        if (!store.isActive()) {
            throw new InvalidStateException(PartsErrorCodes.PARTS_STORE_STATE, "The store is not active");
        }
        return store;
    }

    // ---------- backoffice ----------

    @Transactional
    public List<PartsViews.Store> list(StoreStatus status) {
        return stores.search(status).stream().map(this::view).toList();
    }

    @Transactional
    public PartsViews.Store detail(UUID id) {
        return view(store(id));
    }

    @Transactional
    @Audited
    public PartsViews.Store approve(UUID id, BigDecimal commissionPct) {
        PartsStore store = store(id);
        try {
            store.approve(commissionPct, currentUser.email().orElse(String.valueOf(currentUser.id())), Instant.now());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(PartsErrorCodes.PARTS_STORE_STATE, exception.getMessage());
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_STORE_INVALID, exception.getMessage());
        }
        if (operators.storeOf(store.getApplicantId()).isEmpty()) {
            operators.persist(new StoreOperator(store.getId(), store.getApplicantId(), Instant.now()));
        }
        Log.infov("parts.store.approved store={0}", id);
        return view(store);
    }

    @Transactional
    @Audited
    public PartsViews.Store suspend(UUID id, String reason) {
        PartsStore store = store(id);
        try {
            store.suspend(reason);
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(PartsErrorCodes.PARTS_STORE_STATE, exception.getMessage());
        }
        return view(store);
    }

    @Transactional
    @Audited
    public PartsViews.Store reactivate(UUID id) {
        PartsStore store = store(id);
        try {
            store.reactivate();
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(PartsErrorCodes.PARTS_STORE_STATE, exception.getMessage());
        }
        return view(store);
    }

    @Transactional
    @Audited
    public PartsViews.Store changeCommission(UUID id, PartsRequests.Commission request) {
        PartsStore store = store(id);
        try {
            store.changeCommission(request.commissionPct());
            if (request.categories() != null) {
                for (Map.Entry<String, BigDecimal> entry : request.categories().entrySet()) {
                    store.changeCategoryCommission(entry.getKey(), entry.getValue());
                }
            }
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_STORE_INVALID, exception.getMessage());
        }
        return view(store);
    }

    @Transactional
    @Audited
    public PartsViews.Store addOperator(UUID id, String email) {
        PartsStore store = store(id);
        UUID userId = userLookup.findUserIdByEmail(email.strip())
                .orElseThrow(() -> new NotFoundException(PartsErrorCodes.PARTS_USER_NOT_FOUND, "No such user"));
        operators.storeOf(userId).ifPresent(other -> {
            throw new BusinessRuleException(PartsErrorCodes.PARTS_OPERATOR_TAKEN,
                    "The person already answers for a store");
        });
        operators.persist(new StoreOperator(store.getId(), userId, Instant.now()));
        return view(store);
    }

    @Transactional
    @Audited
    public PartsViews.Store removeOperator(UUID id, String email) {
        PartsStore store = store(id);
        userLookup.findUserIdByEmail(email.strip())
                .ifPresent(userId -> operators.deleteById(new StoreOperator.Key(store.getId(), userId)));
        return view(store);
    }

    @Transactional
    public PartsViews.Summary summary() {
        return new PartsViews.Summary(stores.count("status", StoreStatus.PENDING),
                stores.count("status", StoreStatus.ACTIVE), offers.count("status", OfferStatus.ACTIVE),
                orders.countByStatus(OrderStatus.OPEN), orders.countByStatus(List.of(OrderStatus.COMPLETED)),
                ledger.unsettledCommission(), SettlementPeriod.lastClosed(settings.today(),
                        settings.settlementFrequency() == PartsSettings.SettlementFrequency.SEMIMONTHLY).toString());
    }

    // ---------- internals ----------

    PartsStore store(UUID id) {
        PartsStore store = stores.findById(id);
        if (store == null) {
            throw new NotFoundException(PartsErrorCodes.PARTS_STORE_NOT_FOUND, "Store not found");
        }
        return store;
    }

    PartsViews.Store view(PartsStore store) {
        List<String> emails = operators.userIds(store.getId()).stream()
                .map(userId -> userContacts.findContact(userId).map(UserContactSnapshot::email).orElse(null))
                .filter(email -> email != null).toList();
        return PartsViewMapper.store(store, emails,
                offers.count("storeId = ?1 and status = ?2", store.getId(), OfferStatus.ACTIVE),
                orders.cancelledAfterConfirm(store.getId(), java.time.Instant.now().minus(java.time.Duration.ofDays(90))));
    }

    private static PartsStore.Profile profile(PartsRequests.StoreProfile request) {
        return new PartsStore.Profile(request.name(), request.legalName(), request.legalId(), request.kind(),
                request.province(), request.canton(), request.address(), request.phone(), request.email(),
                request.bankAccount());
    }

    @Transactional
    @Audited
    public PartsViews.Store updateMine(PartsRequests.StoreSettings request) {
        PartsStore store = store(myStoreId());
        try {
            store.update(profile(request.profile()));
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_STORE_INVALID, exception.getMessage(),
                    List.of(exception.getMessage()));
        }
        store.allowPayInStore(request.payInStore());
        return view(store);
    }
}
