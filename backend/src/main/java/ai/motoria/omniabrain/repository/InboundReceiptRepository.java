package ai.motoria.omniabrain.repository;

import ai.motoria.omniabrain.domain.InboundReceipt;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class InboundReceiptRepository implements PanacheRepositoryBase<InboundReceipt, String> {

    public boolean exists(String eventId) {
        return count("eventId", eventId) > 0;
    }
}
