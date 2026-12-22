package ai.motoria.financing.repository;

import ai.motoria.financing.domain.TransferTariffVersion;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class TransferTariffRepository implements PanacheRepositoryBase<TransferTariffVersion, UUID> {

    public List<TransferTariffVersion> all() {
        return listAll(Sort.descending("validFrom"));
    }

    /** The latest version already in force on the day. */
    public Optional<TransferTariffVersion> inForce(LocalDate day) {
        return find("validFrom <= ?1", Sort.descending("validFrom"), day).firstResultOptional();
    }

    public Optional<TransferTariffVersion> startingOn(LocalDate day) {
        return find("validFrom", day).firstResultOptional();
    }
}
