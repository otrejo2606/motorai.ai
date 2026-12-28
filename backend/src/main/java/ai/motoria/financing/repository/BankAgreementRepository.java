package ai.motoria.financing.repository;

import ai.motoria.financing.domain.BankAgreement;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class BankAgreementRepository implements PanacheRepositoryBase<BankAgreement, UUID> {

    public Optional<BankAgreement> forBank(UUID bankId) {
        return find("bankId", bankId).firstResultOptional();
    }
}
