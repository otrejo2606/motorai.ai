package ai.motoria.payment.integration.cybersource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The few CyberSource REST calls Motoria needs, with {@code java.net.http} only:
 * <ul>
 *   <li>{@code POST /tss/v2/searches}: Transaction Search by {@code clientReferenceInformation.code} (the charge id,
 *       sent as Secure Acceptance {@code reference_number}), for reconciliation and to make refunds idempotent;</li>
 *   <li>{@code POST /pts/v2/payments/{id}/voids}: «Void a Payment» (sale not yet settled);</li>
 *   <li>{@code POST /pts/v2/payments/{id}/refunds}: «Follow-On Refund» (within 180 days of the sale).</li>
 * </ul>
 * Errors never include the response body or the credentials.
 */
public class CybersourceRestClient {

    private final HttpClient http;
    private final ObjectMapper mapper;
    private final CybersourceSettings settings;
    private final Clock clock;

    public CybersourceRestClient(HttpClient http, ObjectMapper mapper, CybersourceSettings settings, Clock clock) {
        this.http = http;
        this.mapper = mapper;
        this.settings = settings;
        this.clock = clock;
    }

    public record Result(int status, JsonNode body) {

        public boolean created() {
            return status == 200 || status == 201;
        }

        public String field(String name) {
            JsonNode value = body == null ? null : body.get(name);
            return value == null || value.isNull() ? "" : value.asText();
        }
    }

    /** One application (service) of a transaction summary, for example ics_bill, ics_credit or ics_void. */
    public record Application(String name, boolean succeeded) {
    }

    public record TransactionSummary(String id, String code, BigDecimal amount, String currency,
                                     List<Application> applications) {

        public boolean succeeded(String application) {
            return applications.stream().anyMatch(app -> app.name().equals(application) && app.succeeded());
        }
    }

    /**
     * Transactions whose client reference code is the given one, in the last 7 days (the guide's best practice: one
     * identifier and a narrow date range per search).
     */
    public List<TransactionSummary> searchByCode(CybersourceProfile profile, String code) {
        ObjectNode body = mapper.createObjectNode();
        body.put("query", "clientReferenceInformation.code:" + code
                + " AND submitTimeUtc:[NOW/DAY-7DAYS TO NOW/DAY+1DAY}");
        body.put("sort", "submitTimeUtc:desc");
        body.put("offset", "0");
        body.put("limit", "50");
        body.put("timezone", "UTC");
        Result result = post(profile, "/tss/v2/searches", body);
        if (!result.created()) {
            throw new IllegalStateException("Transaction search answered HTTP " + result.status());
        }
        List<TransactionSummary> summaries = new ArrayList<>();
        JsonNode list = result.body().path("_embedded").path("transactionSummaries");
        for (JsonNode node : list) {
            List<Application> applications = new ArrayList<>();
            for (JsonNode app : node.path("applicationInformation").path("applications")) {
                applications.add(new Application(app.path("name").asText(""), succeeded(app)));
            }
            JsonNode amount = node.path("orderInformation").path("amountDetails");
            summaries.add(new TransactionSummary(node.path("id").asText(""),
                    node.path("clientReferenceInformation").path("code").asText(""),
                    CybersourceAmounts.parse(amount.path("totalAmount").asText(null)),
                    amount.path("currency").asText(""), List.copyOf(applications)));
        }
        return summaries;
    }

    public Result voidPayment(CybersourceProfile profile, String transactionId, String code) {
        ObjectNode body = mapper.createObjectNode();
        body.putObject("clientReferenceInformation").put("code", code);
        return post(profile, "/pts/v2/payments/" + pathSegment(transactionId) + "/voids", body);
    }

    public Result refundPayment(CybersourceProfile profile, String transactionId, String code, BigDecimal amount,
                                String currency) {
        ObjectNode body = mapper.createObjectNode();
        body.putObject("clientReferenceInformation").put("code", code);
        ObjectNode details = body.putObject("orderInformation").putObject("amountDetails");
        details.put("totalAmount", CybersourceAmounts.format(amount, currency));
        details.put("currency", currency);
        return post(profile, "/pts/v2/payments/" + pathSegment(transactionId) + "/refunds", body);
    }

    Result post(CybersourceProfile profile, String path, ObjectNode json) {
        byte[] body;
        try {
            body = mapper.writeValueAsBytes(json);
        } catch (IOException exception) {
            throw new IllegalStateException("Unserializable request", exception);
        }
        URI uri = URI.create(settings.restBaseUrl().replaceAll("/+$", "") + path);
        String host = uri.getPort() > 0 ? uri.getHost() + ":" + uri.getPort() : uri.getHost();
        HttpRequest.Builder request = HttpRequest.newBuilder(uri)
                .timeout(settings.httpTimeout())
                .header("Content-Type", "application/json")
                .header("Accept", "application/hal+json;charset=utf-8, application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(body));
        if (settings.jwt()) {
            request.header("Authorization", "Bearer " + CybersourceRestAuth.jwt("post", uri.getHost(), path, body,
                    profile.merchantId(), profile.restKeyId(), profile.restSecretKey(), clock.instant(),
                    UUID.randomUUID()));
        } else {
            for (Map.Entry<String, String> header : CybersourceRestAuth.httpSignature("post", host, path, body,
                    profile.merchantId(), profile.restKeyId(), profile.restSecretKey(), clock.instant()).entrySet()) {
                request.header(header.getKey(), header.getValue());
            }
        }
        try {
            HttpResponse<byte[]> response = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
            return new Result(response.statusCode(), readJson(response.body()));
        } catch (IOException exception) {
            throw new IllegalStateException("CyberSource is not reachable", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted", exception);
        }
    }

    private JsonNode readJson(byte[] body) {
        if (body == null || body.length == 0) {
            return mapper.createObjectNode();
        }
        try {
            return mapper.readTree(new String(body, StandardCharsets.UTF_8));
        } catch (IOException exception) {
            return mapper.createObjectNode();
        }
    }

    /** A succeeded service: rFlag SOK or reason code 100 (pending verification against a real search). */
    static boolean succeeded(JsonNode app) {
        return "SOK".equalsIgnoreCase(app.path("rFlag").asText("")) || "100".equals(app.path("reasonCode").asText(""));
    }

    private static String pathSegment(String value) {
        if (value == null || !value.matches("[A-Za-z0-9]{1,40}")) {
            throw new IllegalArgumentException("Invalid transaction id");
        }
        return value;
    }
}
