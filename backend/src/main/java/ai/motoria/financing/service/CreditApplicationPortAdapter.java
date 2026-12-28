package ai.motoria.financing.service;

import ai.motoria.common.port.CreditApplicationPort;
import ai.motoria.financing.domain.Bank;
import ai.motoria.financing.domain.CreditApplication;
import ai.motoria.financing.repository.BankRepository;
import ai.motoria.financing.repository.CreditApplicationRepository;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Implementation of {@link CreditApplicationPort} (add-respaldo-aliados): the coverage module links its financing
 * requests to these credit requests instead of duplicating them.
 */
@ApplicationScoped
public class CreditApplicationPortAdapter implements CreditApplicationPort {

    @Inject
    CreditApplicationRepository applications;

    @Inject
    BankRepository banks;

    @Inject
    FinancingSettings settings;

    @Override
    @Transactional
    public List<CreditApplicationSnapshot> forBuyer(UUID buyerId) {
        return applications.forBuyer(buyerId).stream().map(this::snapshot).toList();
    }

    @Override
    @Transactional
    public List<CreditApplicationSnapshot> createdSince(Instant since, int limit) {
        return applications.find("createdAt >= ?1", Sort.ascending("createdAt"), since).page(0, Math.max(1, limit))
                .list().stream().map(this::snapshot).toList();
    }

    @Override
    @Transactional
    public boolean loanIncludesInsurance(UUID buyerId, UUID listingId, Instant at) {
        if (buyerId == null || at == null) {
            return false;
        }
        return applications.withIncludedInsurance(buyerId).stream()
                .filter(application -> listingId == null || listingId.equals(application.getListingId()))
                .anyMatch(application -> {
                    Instant sent = application.getSentAt();
                    Instant until = application.getAttributionUntil() != null ? application.getAttributionUntil()
                            : sent == null ? null : sent.plus(Duration.ofDays(settings.attributionDays()));
                    return sent != null && !at.isBefore(sent) && !at.isAfter(until);
                });
    }

    private CreditApplicationSnapshot snapshot(CreditApplication application) {
        String bankName = banks.findByIdOptional(application.getBankId()).map(Bank::getName).orElse(null);
        return new CreditApplicationSnapshot(application.getId(), application.getBuyerId(), application.getListingId(),
                application.getBankId(), bankName, application.getStatus().name(), application.getLoanAmount(),
                application.getCurrency(), application.getVehicleTitle(), application.getVehicleYear(),
                application.getCreatedAt(), application.getMotCode(), application.getDisbursedAmount(),
                application.isIncludesInsurance());
    }
}
