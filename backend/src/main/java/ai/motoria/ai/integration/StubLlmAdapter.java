package ai.motoria.ai.integration;

import ai.motoria.ai.domain.AiUseCase;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;

import java.io.IOException;

/**
 * Deterministic adapter for dev and test (motoria.ai.provider=stub). It never calls a provider:
 * the registry extraction returns no values (every case goes to the analyst) and the listing copy is a plain template
 * built only from the input data.
 */
@ApplicationScoped
@Typed(StubLlmAdapter.class)
public class StubLlmAdapter implements LlmPort {

    public static final String PROVIDER = "stub";

    private final ObjectMapper objectMapper;

    @Inject
    public StubLlmAdapter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public LlmResponse complete(LlmRequest request) {
        String content;
        if (request.useCase() == AiUseCase.LISTING_COPY) {
            content = listingCopy(request.userContent());
        } else if (request.useCase() == AiUseCase.OBD_REPORT_READING) {
            content = obdReading(request);
        } else if (request.useCase() == AiUseCase.TIVE_READING) {
            content = tiveReading(request);
        } else {
            content = emptyExtraction();
        }
        return new LlmResponse(content, PROVIDER, "stub-model", 0, 0, 0L);
    }

    /**
     * add-lectura-obd: with images (a photo of the scanner or a scanned PDF) a fixed sample reading, so the photo path
     * can be shown in the demo and tested (the workshop still confirms it); with text, no codes (the stub never
     * invents codes for a text the rules could not read).
     */
    private String obdReading(LlmRequest request) {
        ObjectNode root = objectMapper.createObjectNode();
        var codes = root.putArray("codes");
        if (request.pngImagesBase64() != null && !request.pngImagesBase64().isEmpty()) {
            ObjectNode first = codes.addObject();
            first.put("code", "P0301");
            first.put("status", "ACTIVE");
            first.put("scannerDescription", "Cylinder 1 misfire detected (stub sample)");
            ObjectNode second = codes.addObject();
            second.put("code", "P0420");
            second.put("status", "PENDING");
            second.put("scannerDescription", "Catalyst efficiency below threshold (stub sample)");
        }
        root.putNull("vin");
        root.putNull("odometerKm");
        return root.toString();
    }

    /**
     * add-lectura-tive-dekra: with images (a photo of the card or a scanned PDF) a fixed, entirely fictitious card
     * (favorable with one minor defect), so the photo path can be shown in the demo and tested; an analyst still
     * confirms it. Without images, no fields.
     */
    private String tiveReading(LlmRequest request) {
        ObjectNode root = objectMapper.createObjectNode();
        ObjectNode fields = root.putObject("fields");
        var defects = root.putArray("defects");
        var measurements = root.putArray("measurements");
        if (request.pngImagesBase64() == null || request.pngImagesBase64().isEmpty()) {
            return root.toString();
        }
        fields.put("cardNumber", "900-15032026-0000042");
        fields.put("plate", "TVE900");
        fields.put("vin", "9ZZDEM0STUB000042");
        fields.put("brand", "MARCA DEMO");
        fields.put("style", "MODELO DEMO");
        fields.put("model", "BASE");
        fields.put("modelYear", "2019");
        fields.put("previousOdometerKm", "58200 Km");
        fields.put("odometerKm", "71450 Km");
        fields.put("inspectionDate", "15/03/2026");
        fields.putNull("reinspectionDeadline");
        fields.put("validUntil", "marzo 2027");
        fields.put("result", "Favorable con defectos leve");
        fields.put("serviceType", "ITV Periódica");
        fields.put("station", "DEMO01-ESTACION");
        ObjectNode defect = defects.addObject();
        defect.put("code", "1.2");
        defect.put("group", "Luces (muestra stub)");
        defect.put("description", "(1.2.1) Faro de niebla delantero derecho sin funcionar");
        defect.put("rating", "LEVE");
        ObjectNode opacity = measurements.addObject();
        opacity.put("kind", "OPACITY");
        opacity.put("value", "OPACIDAD=0,40k[m-1]");
        return root.toString();
    }

    private String emptyExtraction() {
        ObjectNode root = objectMapper.createObjectNode();
        root.putNull("documentPlate");
        root.putNull("documentDate");
        root.putArray("attributes");
        root.putArray("encumbrances");
        return root.toString();
    }

    private String listingCopy(String userContent) {
        JsonNode input;
        try {
            input = objectMapper.readTree(userContent);
        } catch (IOException exception) {
            input = objectMapper.createObjectNode();
        }
        JsonNode registry = input.path("registry");
        String title = (registry.path("BRAND").asText("") + " " + registry.path("MODEL").asText("") + " "
                + registry.path("YEAR").asText("")).trim();
        ObjectNode root = objectMapper.createObjectNode();
        root.put("title", title.isEmpty() ? "Vehículo usado" : title);
        // Texto de ejemplo del proveedor simulado: no afirma ninguna verificación (eso lo decide la revisión de
        // Motoria, no el redactor) y deja claro que el vendedor debe completarlo.
        root.put("description", "Borrador de ejemplo: describa aquí el estado del vehículo, su mantenimiento y sus extras."
                + mileageSentence(input.path("seller").path("mileage")));
        return root.toString();
    }

    /** « Kilometraje declarado: 85 000 km.» con separador de miles; vacío si el vendedor no lo indicó. */
    static String mileageSentence(JsonNode mileage) {
        long km = mileage == null || mileage.isMissingNode() || mileage.isNull() ? -1 : mileage.asLong(-1);
        if (km < 0) {
            return "";
        }
        String digits = String.format(java.util.Locale.ROOT, "%,d", km).replace(',', '\u00a0');
        return " Kilometraje declarado: " + digits + " km.";
    }
}
