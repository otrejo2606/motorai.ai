package ai.motoria.exchangerate.integration;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;

import static ai.motoria.exchangerate.integration.BccrXmlParserTest.row;
import static ai.motoria.exchangerate.integration.BccrXmlParserTest.wrapped;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-tipo-cambio-bccr: the BCCR client against a fake HTTP server (the real host is never called in tests). */
class BccrIndicatorsClientTest {

    private static final String TOKEN = "TOKEN-SECRETO-123";
    private static final String EMAIL = "fx@example.test";

    private HttpServer server;
    private String base;
    private final List<Map<String, String>> calls = new CopyOnWriteArrayList<>();
    private final List<String> paths = new CopyOnWriteArrayList<>();
    /** Scripted answers (status, body) per indicator; when empty the indicator answers its default. */
    private final Map<String, Deque<Object[]>> script = new LinkedHashMap<>();
    private final Map<String, String> defaults = new LinkedHashMap<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            Map<String, String> query = new LinkedHashMap<>();
            for (String pair : exchange.getRequestURI().getRawQuery().split("&")) {
                String[] parts = pair.split("=", 2);
                query.put(parts[0], URLDecoder.decode(parts.length > 1 ? parts[1] : "", StandardCharsets.UTF_8));
            }
            calls.add(query);
            paths.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
            String indicator = query.get("Indicador");
            Deque<Object[]> queue = script.get(indicator);
            Object[] answer = queue != null && !queue.isEmpty() ? queue.poll()
                    : new Object[]{200, defaults.getOrDefault(indicator, wrapped())};
            byte[] bytes = ((String) answer[1]).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders((Integer) answer[0], bytes.length == 0 ? -1 : bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort() + "/WS/wsindicadoreseconomicos.asmx";
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private BccrIndicatorsClient client(Optional<String> email, Optional<String> token) {
        return new BccrIndicatorsClient(HttpClient.newHttpClient(), true, base + "/", email, token, "Motoria",
                "317", "318", Duration.ofSeconds(5), 3, Duration.ZERO);
    }

    private BccrIndicatorsClient client() {
        return client(Optional.of(EMAIL), Optional.of(TOKEN));
    }

    private void answer(String indicator, int status, String body) {
        script.computeIfAbsent(indicator, key -> new ConcurrentLinkedDeque<>()).add(new Object[]{status, body});
    }

    @Test
    void asksBothIndicatorsForTheRangeAndJoinsThemByDate() {
        defaults.put("317", wrapped(row("317", "2026-12-21", "500.10"), row("317", "2026-12-22", "500.40"),
                row("317", "2026-12-23", "501.00")));
        defaults.put("318", wrapped(row("318", "2026-12-21", "506.55"), row("318", "2026-12-22", "507.10")));

        List<ExchangeRateSource.DayRate> days = client().fetch(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 23));

        assertEquals(List.of(
                new ExchangeRateSource.DayRate(LocalDate.of(2026, 12, 21), new BigDecimal("500.1000"), new BigDecimal("506.5500")),
                new ExchangeRateSource.DayRate(LocalDate.of(2026, 12, 22), new BigDecimal("500.4000"), new BigDecimal("507.1000"))),
                days, "the 23rd has only the buy rate: it waits for the next run");
        assertEquals(2, calls.size());
        Map<String, String> first = calls.get(0);
        assertEquals("317", first.get("Indicador"));
        assertEquals("21/12/2026", first.get("FechaInicio"));
        assertEquals("23/12/2026", first.get("FechaFinal"));
        assertEquals("Motoria", first.get("Nombre"));
        assertEquals("N", first.get("SubNiveles"));
        assertEquals(EMAIL, first.get("CorreoElectronico"));
        assertEquals(TOKEN, first.get("Token"));
        assertEquals("318", calls.get(1).get("Indicador"));
        assertEquals("GET /WS/wsindicadoreseconomicos.asmx/ObtenerIndicadoresEconomicosXML", paths.get(0));
    }

    @Test
    void retriesAServerErrorAndSucceeds() {
        answer("317", 503, "busy");
        answer("317", 500, "error");
        defaults.put("317", wrapped(row("317", "2026-12-22", "500")));
        defaults.put("318", wrapped(row("318", "2026-12-22", "507")));

        assertEquals(1, client().fetch(LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 22)).size());
        assertEquals(4, calls.size(), "two failed attempts, then 317 and 318");
    }

    @Test
    void retriesAreBoundedAndTheTokenNeverEndsUpInTheError() {
        for (int i = 0; i < 5; i++) {
            answer("317", 500, "error " + TOKEN);
        }
        ExchangeRateSourceException error = assertThrows(ExchangeRateSourceException.class,
                () -> client().fetch(LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 22)));
        assertEquals(3, calls.size());
        assertFalse(error.getMessage().contains(TOKEN));
        assertFalse(error.getMessage().contains(EMAIL));
        assertFalse(error.getMessage().contains("127.0.0.1"));
    }

    @Test
    void aClientErrorOrAnErrorAnswerIsNotRetried() {
        answer("317", 403, "forbidden");
        assertThrows(ExchangeRateSourceException.class,
                () -> client().fetch(LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 22)));
        assertEquals(1, calls.size());

        calls.clear();
        answer("317", 200, "<string xmlns=\"http://ws.sdde.bccr.fi.cr\">Token invalido " + TOKEN + "</string>");
        ExchangeRateSourceException error = assertThrows(ExchangeRateSourceException.class,
                () -> client().fetch(LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 22)));
        assertEquals(1, calls.size());
        assertFalse(error.getMessage().contains(TOKEN));
    }

    @Test
    void anUnreachableServiceFailsAfterTheRetries() {
        server.stop(0);
        ExchangeRateSourceException error = assertThrows(ExchangeRateSourceException.class,
                () -> client().fetch(LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 22)));
        assertTrue(error.retryable());
        assertFalse(error.getMessage().contains(TOKEN));
    }

    @Test
    void withoutCredentialsItIsNotConfiguredAndDoesNotCall() {
        BccrIndicatorsClient client = client(Optional.of(EMAIL), Optional.of("  "));
        assertFalse(client.configured());
        assertFalse(client(Optional.empty(), Optional.of(TOKEN)).configured());
        assertFalse(new BccrIndicatorsClient(HttpClient.newHttpClient(), false, base, Optional.of(EMAIL),
                Optional.of(TOKEN), "Motoria", "317", "318", Duration.ofSeconds(1), 1, Duration.ZERO).configured());
        assertTrue(client().configured());
        assertThrows(ExchangeRateSourceException.class,
                () -> client.fetch(LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 22)));
        assertTrue(calls.isEmpty());
    }
}
