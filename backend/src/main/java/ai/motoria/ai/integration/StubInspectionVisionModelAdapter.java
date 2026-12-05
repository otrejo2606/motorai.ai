package ai.motoria.ai.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;

import java.util.List;

/**
 * Deterministic model for dev and tests (motoria.ai.inspection-vision.provider=stub, the default). It never calls out
 * and never looks at the photos: no damage, nothing read and confidence 0, so every inspection goes to the analyst
 * for manual review (design D4).
 */
@ApplicationScoped
@Typed(StubInspectionVisionModelAdapter.class)
public class StubInspectionVisionModelAdapter implements InspectionVisionModelPort {

    public static final String PROVIDER = "stub";
    static final String MODEL_VERSION = "stub-1";

    private final ObjectMapper objectMapper;

    @Inject
    public StubInspectionVisionModelAdapter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public InspectionVisionModelAnswer analyze(List<InspectionVisionModelPhoto> photos) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("modelVersion", MODEL_VERSION);
        root.put("overallConfidence", 0.0);
        root.putArray("damages");
        root.putNull("odometer");
        root.putNull("vin");
        root.putNull("plate");
        root.putNull("color");
        root.putArray("otherVehicleSlots");
        root.putArray("editSuspectedSlots");
        return new InspectionVisionModelAnswer(root.toString(), MODEL_VERSION, 0L);
    }

    @Override
    public String providerName() {
        return PROVIDER;
    }
}
