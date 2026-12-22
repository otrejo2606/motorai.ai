package ai.motoria.exchangerate.integration;

import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Client of the BCCR economic indicators, classic web service {@code wsindicadoreseconomicos.asmx}, HTTP GET method
 * {@code ObtenerIndicadoresEconomicosXML} (add-tipo-cambio-bccr, design D1). Parameters: Indicador, FechaInicio and
 * FechaFinal (dd/MM/yyyy), Nombre, SubNiveles=N, CorreoElectronico and Token. Indicator 317 is the reference buy rate
 * and 318 the sell rate (colones per dollar). The e-mail and the token come from the BCCR subscription (free sign-up
 * on the BCCR site) and only from environment variables (MOTORIA_BCCR_EMAIL, MOTORIA_BCCR_TOKEN).
 * <p>
 * IMPORTANT: the base URL is a property ({@code motoria.fx.bccr.url}) because the BCCR renewed its site in November
 * 2025 and the path may have changed. VERIFY the path, the parameters and the answer format with the official BCCR
 * documentation before production; a new version of the service goes in another {@link ExchangeRateSource}.
 * <p>
 * Short timeouts and bounded retries (network errors, 5xx and 429 only). The request URL carries the token, so it is
 * never logged nor put in an exception.
 */
@ApplicationScoped
public class BccrIndicatorsClient implements ExchangeRateSource {

    public static final String NAME = "BCCR";
    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final String METHOD = "ObtenerIndicadoresEconomicosXML";

    private final HttpClient httpClient;
    private final boolean enabled;
    private final String baseUrl;
    private final Optional<String> email;
    private final Optional<String> token;
    private final String requesterName;
    private final String buyIndicator;
    private final String sellIndicator;
    private final Duration requestTimeout;
    private final int attempts;
    private final Duration backoff;

    @Inject
    public BccrIndicatorsClient(
            @ConfigProperty(name = "motoria.fx.bccr.enabled", defaultValue = "true") boolean enabled,
            @ConfigProperty(name = "motoria.fx.bccr.url",
                    defaultValue = "https://gee.bccr.fi.cr/Indicadores/Suscripciones/WS/wsindicadoreseconomicos.asmx")
            String baseUrl,
            @ConfigProperty(name = "motoria.fx.bccr.email") Optional<String> email,
            @ConfigProperty(name = "motoria.fx.bccr.token") Optional<String> token,
            @ConfigProperty(name = "motoria.fx.bccr.requester-name", defaultValue = "Motoria") String requesterName,
            @ConfigProperty(name = "motoria.fx.bccr.buy-indicator", defaultValue = "317") String buyIndicator,
            @ConfigProperty(name = "motoria.fx.bccr.sell-indicator", defaultValue = "318") String sellIndicator,
            @ConfigProperty(name = "motoria.fx.bccr.connect-timeout", defaultValue = "PT5S") Duration connectTimeout,
            @ConfigProperty(name = "motoria.fx.bccr.request-timeout", defaultValue = "PT10S") Duration requestTimeout,
            @ConfigProperty(name = "motoria.fx.bccr.attempts", defaultValue = "3") int attempts,
            @ConfigProperty(name = "motoria.fx.bccr.retry-backoff", defaultValue = "PT2S") Duration backoff) {
        this(HttpClient.newBuilder().connectTimeout(connectTimeout).followRedirects(HttpClient.Redirect.NEVER).build(),
                enabled, baseUrl, email, token, requesterName, buyIndicator, sellIndicator, requestTimeout, attempts,
                backoff);
    }

    BccrIndicatorsClient(HttpClient httpClient, boolean enabled, String baseUrl, Optional<String> email,
                         Optional<String> token, String requesterName, String buyIndicator, String sellIndicator,
                         Duration requestTimeout, int attempts, Duration backoff) {
        this.httpClient = httpClient;
        this.enabled = enabled;
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        this.email = email.map(String::trim).filter(value -> !value.isEmpty());
        this.token = token.map(String::trim).filter(value -> !value.isEmpty());
        this.requesterName = requesterName;
        this.buyIndicator = buyIndicator;
        this.sellIndicator = sellIndicator;
        this.requestTimeout = requestTimeout;
        this.attempts = Math.max(1, Math.min(attempts, 5));
        this.backoff = backoff;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean configured() {
        return enabled && !baseUrl.isEmpty() && email.isPresent() && token.isPresent();
    }

    @Override
    public List<DayRate> fetch(LocalDate from, LocalDate to) {
        if (!configured()) {
            throw new ExchangeRateSourceException("The BCCR service is not configured", false);
        }
        Map<LocalDate, BigDecimal> buy = indicator(buyIndicator, from, to);
        Map<LocalDate, BigDecimal> sell = indicator(sellIndicator, from, to);
        Map<LocalDate, DayRate> days = new LinkedHashMap<>();
        for (Map.Entry<LocalDate, BigDecimal> entry : sell.entrySet()) {
            BigDecimal buyValue = buy.get(entry.getKey());
            // A day with only one of the two rates is not complete yet: the next run takes it.
            if (buyValue != null && !entry.getKey().isBefore(from) && !entry.getKey().isAfter(to)) {
                days.put(entry.getKey(), new DayRate(entry.getKey(), buyValue, entry.getValue()));
            }
        }
        return new ArrayList<>(days.values());
    }

    private Map<LocalDate, BigDecimal> indicator(String indicator, LocalDate from, LocalDate to) {
        URI uri = URI.create(baseUrl + "/" + METHOD
                + "?Indicador=" + encode(indicator)
                + "&FechaInicio=" + encode(DAY.format(from))
                + "&FechaFinal=" + encode(DAY.format(to))
                + "&Nombre=" + encode(requesterName)
                + "&SubNiveles=N"
                + "&CorreoElectronico=" + encode(email.orElseThrow())
                + "&Token=" + encode(token.orElseThrow()));
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(requestTimeout)
                .header("Accept", "text/xml, application/xml")
                .GET()
                .build();
        ExchangeRateSourceException last = null;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                return BccrXmlParser.parse(send(request), indicator);
            } catch (ExchangeRateSourceException exception) {
                last = exception;
                if (!exception.retryable() || attempt == attempts) {
                    break;
                }
                Log.warnv("fx.bccr.retry indicator={0} attempt={1} reason={2}", indicator, attempt,
                        exception.getMessage());
                pause(attempt);
            }
        }
        throw last;
    }

    private String send(HttpRequest request) {
        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException exception) {
            // Only the class name: some messages of the HTTP client could carry the request.
            throw new ExchangeRateSourceException("The BCCR is not reachable (" + exception.getClass().getSimpleName()
                    + ")", true);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ExchangeRateSourceException("The BCCR call was interrupted", false);
        }
        int status = response.statusCode();
        if (status == 429 || status >= 500) {
            throw new ExchangeRateSourceException("The BCCR answered status " + status, true);
        }
        if (status < 200 || status >= 300) {
            throw new ExchangeRateSourceException("The BCCR answered status " + status, false);
        }
        return response.body();
    }

    private void pause(int attempt) {
        long millis = backoff.toMillis() * attempt;
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
