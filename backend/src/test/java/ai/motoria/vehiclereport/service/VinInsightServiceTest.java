package ai.motoria.vehiclereport.service;

import ai.motoria.vehiclereport.integration.DemoVinAdapter;
import ai.motoria.vehiclereport.integration.VinData;
import ai.motoria.vehiclereport.integration.VinDataProvider;
import ai.motoria.vehiclereport.repository.VinLookupRepository;
import ai.motoria.vehiclereport.repository.VinLookupRepository.StoredLookup;
import ai.motoria.vehiclereport.service.VinInsightService.State;
import ai.motoria.vehiclereport.service.VinInsightService.VinInsight;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-informe-vehiculo: the VIN is validated before anything, the same VIN is not asked twice while its answer is
 * fresh, and the switch, the daily budget and a failing provider never break the report.
 */
class VinInsightServiceTest {

    private static final String VIN = "1HGCM82633A004352";

    private final VinDataProvider provider = mock(VinDataProvider.class);
    private final VinLookupRepository repository = mock(VinLookupRepository.class);
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private VinInsightService service;

    @BeforeEach
    void setUp() {
        service = new VinInsightService();
        service.provider = provider;
        service.repository = repository;
        service.settings = new VehicleReportSettings();
        service.objectMapper = mapper;
        when(provider.name()).thenReturn("NHTSA");
        when(repository.find(anyString())).thenReturn(Optional.empty());
    }

    private static VinData decoded() {
        VinData.Decoded decoded = new VinData.Decoded("HONDA", "Accord", 2003, "AMERICAN HONDA", "PASSENGER CAR",
                "Coupe", null, null, "UNITED STATES (USA)", null, "Gasoline", "3.0", "6", null, "Automatic", null,
                "2", null);
        return new VinData(VinData.DecodeOutcome.DECODED, decoded, VinData.RecallsOutcome.FOUND,
                List.of(new VinData.Recall("19V182000", LocalDate.of(2019, 3, 6), "AIR BAGS", "summary",
                        "consequence", "remedy", "Honda", false, false)));
    }

    private StoredLookup stored(VinData data, Instant fetchedAt, Instant expiresAt) throws Exception {
        return new StoredLookup(VIN, "NHTSA", data.decodeOutcome().name(),
                data.decoded() == null ? null : mapper.writeValueAsString(data.decoded()),
                data.recallsOutcome().name(),
                data.recalls().isEmpty() ? null : mapper.writeValueAsString(data.recalls()), fetchedAt, expiresAt);
    }

    @Test
    void aChassisNumberOfAnotherMarketIsNeverSentToTheProvider() {
        assertEquals(State.NO_VIN, service.insight(null).state());
        assertEquals(State.NO_VIN, service.insight("  ").state());
        assertEquals(State.NOT_STANDARD, service.insight("NZE121-3456789").state());
        assertEquals(State.CHECK_DIGIT_MISMATCH, service.insight("JTDBR32E720123456").state());
        verify(provider, never()).lookup(anyString());
        verify(repository, never()).find(anyString());
    }

    @Test
    void aNewVinIsAskedOnceAndStoredForTheCacheTime() {
        when(provider.lookup(VIN)).thenReturn(decoded());
        VinInsight insight = service.insight(" 1hgcm82633a004352 ");
        assertEquals(State.DECODED, insight.state());
        assertEquals("NHTSA", insight.provider());
        assertEquals("Accord", insight.decoded().model());
        assertEquals(1, insight.recalls().size());
        assertEquals(LocalDate.of(2019, 3, 6), insight.recalls().get(0).reportDate());

        ArgumentCaptor<StoredLookup> saved = ArgumentCaptor.forClass(StoredLookup.class);
        verify(repository).store(saved.capture());
        assertEquals(VIN, saved.getValue().vin());
        assertEquals("DECODED", saved.getValue().decodeOutcome());
        Duration life = Duration.between(saved.getValue().fetchedAt(), saved.getValue().expiresAt());
        assertEquals(Duration.ofDays(30), life);
    }

    @Test
    void aFreshStoredAnswerIsReusedWithoutCalling() throws Exception {
        Instant fetched = Instant.now().minus(Duration.ofDays(3));
        when(repository.find(VIN)).thenReturn(Optional.of(stored(decoded(), fetched, fetched.plus(Duration.ofDays(30)))));
        VinInsight insight = service.insight(VIN);
        assertEquals(State.DECODED, insight.state());
        assertEquals(fetched, insight.fetchedAt());
        assertEquals("19V182000", insight.recalls().get(0).campaignNumber());
        verify(provider, never()).lookup(anyString());
        verify(repository, never()).store(any());
    }

    @Test
    void anExpiredAnswerIsAskedAgain() throws Exception {
        Instant fetched = Instant.now().minus(Duration.ofDays(40));
        when(repository.find(VIN)).thenReturn(Optional.of(stored(decoded(), fetched, fetched.plus(Duration.ofDays(30)))));
        when(provider.lookup(VIN)).thenReturn(decoded());
        assertEquals(State.DECODED, service.insight(VIN).state());
        verify(provider, times(1)).lookup(VIN);
        verify(repository).store(any());
    }

    @Test
    void withTheNhtsaTurnedOffNothingIsCalledAndAStoredAnswerStillShows() throws Exception {
        service.settings.nhtsaEnabled = false;
        assertEquals(State.DISABLED, service.insight(VIN).state());

        Instant fetched = Instant.now().minus(Duration.ofDays(40));
        when(repository.find(VIN)).thenReturn(Optional.of(stored(decoded(), fetched, fetched.plus(Duration.ofDays(30)))));
        assertEquals(State.DECODED, service.insight(VIN).state());
        verify(provider, never()).lookup(anyString());
    }

    @Test
    void theDemoProviderAnswersEvenWithTheNhtsaTurnedOff() {
        service.settings.nhtsaEnabled = false;
        service.provider = new DemoVinAdapter();
        VinInsight insight = service.insight(DemoVinAdapter.SAMPLE_VIN);
        assertEquals(State.DECODED, insight.state());
        assertEquals("DEMO", insight.provider());
        verify(repository, never()).countFetchedSince(anyString(), any());
    }

    @Test
    void aSpentDailyBudgetStopsNewCalls() {
        service.settings.vinDailyBudget = 10;
        when(repository.countFetchedSince(eq("NHTSA"), any())).thenReturn(10L);
        assertEquals(State.UNAVAILABLE, service.insight(VIN).state());
        verify(provider, never()).lookup(anyString());
    }

    @Test
    void aFailureIsStoredBrieflySoTheProviderIsNotHammered() {
        when(provider.lookup(VIN)).thenReturn(VinData.failed());
        assertEquals(State.UNAVAILABLE, service.insight(VIN).state());
        ArgumentCaptor<StoredLookup> saved = ArgumentCaptor.forClass(StoredLookup.class);
        verify(repository).store(saved.capture());
        assertEquals("FAILED", saved.getValue().decodeOutcome());
        assertNull(saved.getValue().decoded());
        assertEquals(Duration.ofHours(1),
                Duration.between(saved.getValue().fetchedAt(), saved.getValue().expiresAt()));
    }

    @Test
    void aFreshStoredFailureIsNotRetriedYet() {
        Instant fetched = Instant.now().minus(Duration.ofMinutes(5));
        when(repository.find(VIN)).thenReturn(Optional.of(new StoredLookup(VIN, "NHTSA", "FAILED", null,
                "NOT_ASKED", null, fetched, fetched.plus(Duration.ofHours(1)))));
        assertEquals(State.UNAVAILABLE, service.insight(VIN).state());
        verify(provider, never()).lookup(anyString());
    }

    @Test
    void aFailureKeepsTheAnswerAlreadyStored() throws Exception {
        Instant fetched = Instant.now().minus(Duration.ofDays(40));
        when(repository.find(VIN)).thenReturn(Optional.of(stored(decoded(), fetched, fetched.plus(Duration.ofDays(30)))));
        when(provider.lookup(VIN)).thenReturn(VinData.failed());
        VinInsight insight = service.insight(VIN);
        assertEquals(State.DECODED, insight.state());
        assertEquals(fetched, insight.fetchedAt());
        verify(repository).postpone(eq(VIN), any());
        verify(repository, never()).store(any());
    }

    @Test
    void aVinTheProviderDoesNotKnowIsNoData() {
        when(provider.lookup(VIN)).thenReturn(VinData.noData());
        VinInsight insight = service.insight(VIN);
        assertEquals(State.NO_DATA, insight.state());
        assertTrue(insight.recalls().isEmpty());
    }

    @Test
    void aBrokenCacheNeverBreaksTheReport() {
        when(repository.find(VIN)).thenThrow(new IllegalStateException("no database"));
        assertEquals(State.UNAVAILABLE, service.insight(VIN).state());
    }
}
