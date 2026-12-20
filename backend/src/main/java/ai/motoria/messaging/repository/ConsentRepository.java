package ai.motoria.messaging.repository;

import ai.motoria.messaging.domain.Consent;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;
import java.util.UUID;

/** Append-only ledger: the latest row of the number decides. */
@ApplicationScoped
public class ConsentRepository implements PanacheRepositoryBase<Consent, UUID> {

    public Optional<Consent> latest(String waId) {
        return find("waId", Sort.descending("recordedAt"), waId).firstResultOptional();
    }
}
