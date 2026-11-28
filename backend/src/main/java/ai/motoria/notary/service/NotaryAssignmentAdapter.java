package ai.motoria.notary.service;

import ai.motoria.common.port.NotaryAssignmentPort;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.LocalDate;
import java.util.UUID;

@ApplicationScoped
public class NotaryAssignmentAdapter implements NotaryAssignmentPort {

    @Inject
    NotaryApplicationRepository applicationRepository;

    @Override
    public boolean isAssignable(UUID notaryUserId, LocalDate date) {
        return applicationRepository.findByUser(notaryUserId)
                .map(application -> application.isAssignable(date))
                .orElse(false);
    }
}
