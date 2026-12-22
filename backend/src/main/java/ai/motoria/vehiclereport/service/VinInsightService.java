package ai.motoria.vehiclereport.service;

import ai.motoria.vehiclereport.domain.VinValidator;
import ai.motoria.vehiclereport.integration.DemoVinAdapter;
import ai.motoria.vehiclereport.integration.VinData;
import ai.motoria.vehiclereport.integration.VinDataProvider;
import ai.motoria.vehiclereport.repository.VinLookupRepository;
import ai.motoria.vehiclereport.repository.VinLookupRepository.StoredLookup;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * What Motoria knows of a VIN from the provider (NHTSA or the demo), through the cache: a VIN is validated first (a
 * chassis number of another market is never sent), a stored answer is reused until it expires, and a new call respects
 * the switch and the daily budget. Never throws and never runs inside a transaction (the call may be slow).
 */
@ApplicationScoped
public class VinInsightService {

    private static final TypeReference<List<VinData.Recall>> RECALLS = new TypeReference<>() {
    };

    public enum State {
        /** Motoria has no VIN for the vehicle. */
        NO_VIN,
        /** Not a 17 character VIN: a chassis number of another market. */
        NOT_STANDARD,
        /** 17 characters whose check digit does not match: not built for North America, or mistyped. */
        CHECK_DIGIT_MISMATCH,
        /** The provider is turned off and nothing is stored. */
        DISABLED,
        /** The provider could not answer (or the daily budget is spent) and nothing is stored. */
        UNAVAILABLE,
        /** The provider answered and has nothing for the VIN. */
        NO_DATA,
        DECODED
    }

    /**
     * @param vin            normalized VIN; null when there is none
     * @param recallsOutcome FOUND, NO_DATA, FAILED or NOT_ASKED; null unless state is DECODED
     */
    public record VinInsight(State state, String vin, String provider, Instant fetchedAt, VinData.Decoded decoded,
                             VinData.RecallsOutcome recallsOutcome, List<VinData.Recall> recalls) {

        static VinInsight of(State state, String vin) {
            return new VinInsight(state, vin, null, null, null, null, List.of());
        }
    }

    @Inject
    VinDataProvider provider;

    @Inject
    VinLookupRepository repository;

    @Inject
    VehicleReportSettings settings;

    @Inject
    ObjectMapper objectMapper;

    public VinInsight insight(String rawVin) {
        String vin = VinValidator.normalize(rawVin);
        if (vin == null) {
            return VinInsight.of(State.NO_VIN, null);
        }
        VinValidator.Validity validity = VinValidator.validate(vin);
        if (validity == VinValidator.Validity.NOT_STANDARD) {
            return VinInsight.of(State.NOT_STANDARD, vin);
        }
        if (validity == VinValidator.Validity.CHECK_DIGIT_MISMATCH) {
            return VinInsight.of(State.CHECK_DIGIT_MISMATCH, vin);
        }
        Instant now = Instant.now();
        Optional<StoredLookup> stored;
        try {
            stored = repository.find(vin);
        } catch (RuntimeException exception) {
            Log.warnv("VIN cache not readable: {0}", exception.getClass().getSimpleName());
            return VinInsight.of(State.UNAVAILABLE, vin);
        }
        if (stored.isPresent() && stored.get().freshAt(now)) {
            return fromStored(stored.get(), State.UNAVAILABLE);
        }
        boolean callsOut = !DemoVinAdapter.PROVIDER.equals(provider.name());
        if (callsOut && !settings.nhtsaEnabled()) {
            return stored.map(lookup -> fromStored(lookup, State.DISABLED)).orElse(VinInsight.of(State.DISABLED, vin));
        }
        if (callsOut && budgetSpent(now)) {
            return stored.map(lookup -> fromStored(lookup, State.UNAVAILABLE))
                    .orElse(VinInsight.of(State.UNAVAILABLE, vin));
        }
        VinData data = provider.lookup(vin);
        boolean failed = data.decodeOutcome() == VinData.DecodeOutcome.FAILED;
        try {
            if (failed && stored.isPresent() && !"FAILED".equals(stored.get().decodeOutcome())) {
                // The provider failed now: the stored answer stays and is asked again later.
                repository.postpone(vin, now.plus(settings.vinFailureRetry()));
                return fromStored(stored.get(), State.UNAVAILABLE);
            }
            StoredLookup lookup = new StoredLookup(vin, provider.name(), data.decodeOutcome().name(),
                    data.decoded() == null ? null : objectMapper.writeValueAsString(data.decoded()),
                    data.recallsOutcome().name(),
                    data.recallsOutcome() == VinData.RecallsOutcome.FOUND
                            ? objectMapper.writeValueAsString(data.recalls()) : null,
                    now, now.plus(retryAfter(data)));
            repository.store(lookup);
            return fromStored(lookup, State.UNAVAILABLE);
        } catch (JsonProcessingException | RuntimeException exception) {
            Log.warnv("VIN answer not stored: {0}", exception.getClass().getSimpleName());
            return failed ? VinInsight.of(State.UNAVAILABLE, vin) : fromData(vin, data, now);
        }
    }

    /** A complete answer lives the whole cache time; a failure (also of the recalls alone) is retried sooner. */
    private java.time.Duration retryAfter(VinData data) {
        boolean incomplete = data.decodeOutcome() == VinData.DecodeOutcome.FAILED
                || data.recallsOutcome() == VinData.RecallsOutcome.FAILED;
        return incomplete ? settings.vinFailureRetry() : settings.vinCacheTime();
    }

    private boolean budgetSpent(Instant now) {
        if (settings.vinDailyBudget() <= 0) {
            return true;
        }
        Instant startOfDay = LocalDate.now(settings.zone()).atStartOfDay(settings.zone()).toInstant();
        return repository.countFetchedSince(provider.name(), startOfDay.isAfter(now) ? now : startOfDay)
                >= settings.vinDailyBudget();
    }

    private VinInsight fromData(String vin, VinData data, Instant now) {
        if (data.decodeOutcome() != VinData.DecodeOutcome.DECODED) {
            return new VinInsight(State.NO_DATA, vin, provider.name(), now, null, null, List.of());
        }
        return new VinInsight(State.DECODED, vin, provider.name(), now, data.decoded(), data.recallsOutcome(),
                data.recalls());
    }

    /** @param whenFailed state of a stored FAILED answer */
    private VinInsight fromStored(StoredLookup lookup, State whenFailed) {
        try {
            if ("DECODED".equals(lookup.decodeOutcome()) && lookup.decoded() != null) {
                VinData.Decoded decoded = objectMapper.readValue(lookup.decoded(), VinData.Decoded.class);
                VinData.RecallsOutcome outcome = VinData.RecallsOutcome.valueOf(lookup.recallsOutcome());
                List<VinData.Recall> recalls = outcome == VinData.RecallsOutcome.FOUND && lookup.recalls() != null
                        ? objectMapper.readValue(lookup.recalls(), RECALLS) : List.of();
                return new VinInsight(State.DECODED, lookup.vin(), lookup.provider(), lookup.fetchedAt(), decoded,
                        outcome, recalls);
            }
        } catch (JsonProcessingException | IllegalArgumentException exception) {
            Log.warnv("Stored VIN answer not readable: {0}", exception.getClass().getSimpleName());
            return VinInsight.of(State.UNAVAILABLE, lookup.vin());
        }
        if ("NO_DATA".equals(lookup.decodeOutcome())) {
            return new VinInsight(State.NO_DATA, lookup.vin(), lookup.provider(), lookup.fetchedAt(), null, null,
                    List.of());
        }
        return VinInsight.of(whenFailed, lookup.vin());
    }
}
