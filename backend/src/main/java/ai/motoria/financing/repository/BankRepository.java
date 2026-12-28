package ai.motoria.financing.repository;

import ai.motoria.financing.domain.Bank;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class BankRepository implements PanacheRepositoryBase<Bank, UUID> {

    public List<Bank> all() {
        return listAll(Sort.ascending("name"));
    }

    public boolean nameTaken(String name, UUID exceptId) {
        return count("lower(name) = ?1 and id <> ?2", name.toLowerCase(java.util.Locale.ROOT),
                exceptId == null ? new UUID(0, 0) : exceptId) > 0;
    }
}
