package ai.motoria.notary.repository;

import ai.motoria.notary.domain.NotaryDocument;
import ai.motoria.notary.domain.NotaryDocumentType;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class NotaryDocumentRepository implements PanacheRepositoryBase<NotaryDocument, UUID> {

    public Map<NotaryDocumentType, NotaryDocument> mapByApplication(UUID applicationId) {
        Map<NotaryDocumentType, NotaryDocument> documents = new EnumMap<>(NotaryDocumentType.class);
        for (NotaryDocument document : list("applicationId", applicationId)) {
            documents.put(document.getDocumentType(), document);
        }
        return documents;
    }

    public Optional<NotaryDocument> findByApplicationAndType(UUID applicationId, NotaryDocumentType type) {
        return find("applicationId = :applicationId and documentType = :type",
                Parameters.with("applicationId", applicationId).and("type", type)).firstResultOptional();
    }
}
