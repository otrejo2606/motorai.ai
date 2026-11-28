package ai.motoria.notary.event;

import ai.motoria.common.event.DomainEventPublisher;
import ai.motoria.common.event.EventType;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.NotaryCredential;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;

/**
 * Domain events of the notary module through the transactional outbox (design D8). notary.approved carries the user id
 * so a future consumer can grant the NOTARY realm role in Keycloak (the backend has no Keycloak admin client today).
 */
@ApplicationScoped
public class NotaryEventProducer {

    static final String MODULE = "notary";

    @Inject
    DomainEventPublisher eventPublisher;

    public void submitted(NotaryApplication application) {
        publishStatus(EventType.NOTARY_APPLICATION_SUBMITTED, application);
    }

    public void approved(NotaryApplication application) {
        publishStatus(EventType.NOTARY_APPROVED, application);
    }

    public void rejected(NotaryApplication application) {
        publishStatus(EventType.NOTARY_REJECTED, application);
    }

    public void changesRequested(NotaryApplication application) {
        publishStatus(EventType.NOTARY_CHANGES_REQUESTED, application);
    }

    public void suspended(NotaryApplication application) {
        publishStatus(EventType.NOTARY_SUSPENDED, application);
    }

    public void reinstated(NotaryApplication application) {
        publishStatus(EventType.NOTARY_REINSTATED, application);
    }

    public void credentialsLapsed(NotaryApplication application, List<NotaryCredential> credentials) {
        eventPublisher.publish(
                EventType.NOTARY_CREDENTIALS_LAPSED,
                MODULE,
                application.getId(),
                new NotaryLapsedPayload(application.getId(), application.getUserId(),
                        credentials.stream().map(Enum::name).toList()));
    }

    private void publishStatus(EventType type, NotaryApplication application) {
        eventPublisher.publish(
                type,
                MODULE,
                application.getId(),
                new NotaryStatusPayload(application.getId(), application.getUserId(), application.getStatus()));
    }
}
