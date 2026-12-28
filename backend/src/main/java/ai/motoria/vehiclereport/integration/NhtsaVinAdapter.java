package ai.motoria.vehiclereport.integration;

import ai.motoria.vehiclereport.domain.VinValidator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;

/**
 * Free public services of the NHTSA of the United States (no key): vPIC decodes the VIN and api.nhtsa.gov lists the
 * safety recalls of a make, model and model year. Both describe vehicles BUILT FOR THE UNITED STATES MARKET: a recall
 * may not apply to the same model sold in Costa Rica, and a vehicle built for another market is usually not there.
 * <p>
 * No SSRF: the two base URLs come only from configuration (https, or http for a local test double), redirects are not
 * followed, the VIN is only sent after {@link VinValidator} accepted it (17 letters and digits) and every value is URL
 * encoded. The answers are size limited. The VIN is never logged.
 */
@ApplicationScoped
@Typed(NhtsaVinAdapter.class)
public class NhtsaVinAdapter implements VinDataProvider {

    public static final String PROVIDER = "NHTSA";
    static final int MAX_BODY_BYTES = 2 * 1024 * 1024;

    private final ObjectMapper objectMapper;
    private final String vpicUrl;
    private final String recallsUrl;
    private final Duration timeout;
    private final HttpClient httpClient;

    @Inject
    public NhtsaVinAdapter(
            ObjectMapper objectMapper,
            @ConfigProperty(name = "motoria.vehicle-report.nhtsa.vpic-url",
                    defaultValue = "https://vpic.nhtsa.dot.gov/api/vehicles/DecodeVinValues") String vpicUrl,
            @ConfigProperty(name = "motoria.vehicle-report.nhtsa.recalls-url",
                    defaultValue = "https://api.nhtsa.gov/recalls/recallsByVehicle") String recallsUrl,
            @ConfigProperty(name = "motoria.vehicle-report.nhtsa.timeout", defaultValue = "PT8S") Duration timeout) {
        this.objectMapper = objectMapper;
        this.vpicUrl = vpicUrl;
        this.recallsUrl = recallsUrl;
        this.timeout = timeout;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public String name() {
        return PROVIDER;
    }

    @Override
    public VinData lookup(String vin) {
        if (VinValidator.validate(vin) != VinValidator.Validity.VALID) {
            return VinData.noData();
        }
        URI decodeUri = decodeUri(vpicUrl, vin);
        if (decodeUri == null) {
            Log.warn("NHTSA vPIC URL is not valid (motoria.vehicle-report.nhtsa.vpic-url): VIN not decoded");
            return VinData.failed();
        }
        Answer decodeAnswer = get(decodeUri);
        if (decodeAnswer == null || decodeAnswer.status() < 200 || decodeAnswer.status() >= 300) {
            return VinData.failed();
        }
        VinData.Decoded decoded = NhtsaParser.decoded(decodeAnswer.body());
        if (decoded == null) {
            return VinData.noData();
        }
        if (!decoded.identifiesModel()) {
            return new VinData(VinData.DecodeOutcome.DECODED, decoded, VinData.RecallsOutcome.NOT_ASKED, List.of());
        }
        URI recallsUri = recallsUri(recallsUrl, decoded.make(), decoded.model(), decoded.modelYear());
        Answer recallsAnswer = recallsUri == null ? null : get(recallsUri);
        // An unknown make or model answers 400 with {"Count":0,"results":[]}: the service has nothing, not a failure.
        List<VinData.Recall> recalls = recallsAnswer == null
                || (recallsAnswer.status() >= 300 && recallsAnswer.status() != 400)
                ? null : NhtsaParser.recalls(recallsAnswer.body());
        if (recalls == null) {
            return new VinData(VinData.DecodeOutcome.DECODED, decoded, VinData.RecallsOutcome.FAILED, List.of());
        }
        return new VinData(VinData.DecodeOutcome.DECODED, decoded, VinData.RecallsOutcome.FOUND, recalls);
    }

    static URI decodeUri(String base, String vin) {
        String root = checkedBase(base);
        if (root == null) {
            return null;
        }
        return URI.create(root + "/" + URLEncoder.encode(vin, StandardCharsets.UTF_8) + "?format=json");
    }

    static URI recallsUri(String base, String make, String model, int modelYear) {
        String root = checkedBase(base);
        if (root == null) {
            return null;
        }
        return URI.create(root + "?make=" + URLEncoder.encode(make, StandardCharsets.UTF_8)
                + "&model=" + URLEncoder.encode(model, StandardCharsets.UTF_8) + "&modelYear=" + modelYear);
    }

    /** The configured base without a trailing slash; null unless it is an absolute http(s) URL without a query. */
    static String checkedBase(String base) {
        if (base == null || base.isBlank()) {
            return null;
        }
        String trimmed = base.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if ((!"https".equals(scheme) && !"http".equals(scheme)) || uri.getHost() == null
                    || uri.getQuery() != null || uri.getFragment() != null || uri.getUserInfo() != null) {
                return null;
            }
            return trimmed;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private record Answer(int status, JsonNode body) {
    }

    private Answer get(URI uri) {
        try {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(timeout)
                    .header("Accept", "application/json")
                    .header("User-Agent", "Motoria-VehicleReport/1.0")
                    .GET()
                    .build();
            HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            byte[] bytes;
            try (InputStream stream = response.body()) {
                bytes = stream.readNBytes(MAX_BODY_BYTES + 1);
            }
            if (bytes.length > MAX_BODY_BYTES) {
                Log.warnv("NHTSA answer of {0} is larger than the limit: ignored", uri.getHost());
                return null;
            }
            JsonNode body;
            try {
                body = objectMapper.readTree(bytes);
            } catch (IOException exception) {
                body = null;
            }
            return new Answer(response.statusCode(), body);
        } catch (IOException | IllegalArgumentException exception) {
            Log.warnv("NHTSA ({0}) is not reachable: {1}", uri.getHost(), exception.getClass().getSimpleName());
            return null;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return null;
        }
    }
}
