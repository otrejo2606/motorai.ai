package ai.motoria.financing.repository;

import ai.motoria.financing.domain.BankOperator;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class BankOperatorRepository implements PanacheRepositoryBase<BankOperator, BankOperator.Key> {

    public Optional<UUID> bankOf(UUID userId) {
        return find("key.userId", userId).firstResultOptional().map(BankOperator::getBankId);
    }

    public List<BankOperator> forBank(UUID bankId) {
        return list("key.bankId", bankId);
    }

    public List<UUID> userIds(UUID bankId) {
        return forBank(bankId).stream().map(BankOperator::getUserId).toList();
    }
}
