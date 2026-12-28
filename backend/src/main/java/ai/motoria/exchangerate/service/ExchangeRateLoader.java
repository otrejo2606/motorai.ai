package ai.motoria.exchangerate.service;

import ai.motoria.exchangerate.domain.LoadOutcome;
import ai.motoria.exchangerate.domain.LoadPlan;
import ai.motoria.exchangerate.domain.LoadRun;
import ai.motoria.exchangerate.domain.LoadTrigger;
import ai.motoria.exchangerate.domain.RateSource;
import ai.motoria.exchangerate.integration.ExchangeRateSource;
import ai.motoria.exchangerate.integration.ExchangeRateSourceException;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Loads the BCCR rates (add-tipo-cambio-bccr, design D4): plans the missing range ({@link LoadPlan}), asks the
 * provider once for it, upserts by date and records the attempt. One load at a time per instance; several instances
 * are safe because the upsert is idempotent.
 * <p>
 * Without credentials the job does not call: it logs it and records nothing (the backoffice shows «sin configurar»);
 * «Cargar ahora» records a SKIPPED attempt so the person sees why nothing happened.
 */
@ApplicationScoped
public class ExchangeRateLoader {

    @Inject
    ExchangeRateSource source;

    @Inject
    ExchangeRateStore store;

    @Inject
    ExchangeRateSettings settings;

    @Inject
    ExchangeRateService service;

    public record Result(LoadOutcome outcome, LocalDate from, LocalDate to, int received, int changed, String detail) {
    }

    public synchronized Result load(LoadTrigger trigger, LocalDate today, Instant startedAt) {
        if (!source.configured()) {
            Log.infov("fx.load.skipped trigger={0} reason=not-configured (MOTORIA_BCCR_EMAIL / MOTORIA_BCCR_TOKEN)",
                    trigger);
            Result result = new Result(LoadOutcome.SKIPPED, null, null, 0, 0, "The BCCR service is not configured");
            if (trigger == LoadTrigger.MANUAL) {
                record(trigger, startedAt, result);
            }
            return result;
        }
        int window = settings.backfillDays();
        Optional<LoadPlan.Range> plan = LoadPlan.plan(trigger, today,
                store.storedDates(today.minusDays(window - 1L), today.plusDays(1)), window);
        if (plan.isEmpty()) {
            return new Result(LoadOutcome.UP_TO_DATE, null, null, 0, 0, null);
        }
        LocalDate from = plan.get().from();
        LocalDate to = plan.get().to();
        Result result;
        try {
            List<ExchangeRateSource.DayRate> days = source.fetch(from, to);
            if (days.isEmpty()) {
                result = new Result(LoadOutcome.EMPTY, from, to, 0, 0, "The BCCR answered without rates");
            } else {
                int changed = store.save(days, RateSource.valueOf(source.name()), null, Instant.now());
                result = new Result(LoadOutcome.OK, from, to, days.size(), changed, null);
            }
        } catch (ExchangeRateSourceException exception) {
            result = new Result(LoadOutcome.FAILED, from, to, 0, 0, exception.getMessage());
        }
        service.invalidate();
        if (result.changed() > 0) {
            service.rateChanged();
        }
        record(trigger, startedAt, result);
        if (result.outcome() == LoadOutcome.FAILED) {
            Log.warnv("fx.load.failed trigger={0} from={1} to={2} reason={3}", trigger, from, to, result.detail());
        } else {
            Log.infov("fx.load trigger={0} outcome={1} from={2} to={3} received={4} changed={5}", trigger,
                    result.outcome(), from, to, result.received(), result.changed());
        }
        return result;
    }

    private void record(LoadTrigger trigger, Instant startedAt, Result result) {
        try {
            store.record(new LoadRun(startedAt, Instant.now(), trigger, result.outcome(), result.from(), result.to(),
                    result.received(), result.detail()));
        } catch (RuntimeException exception) {
            Log.warnv("fx.load.unrecorded error={0}", exception.getClass().getSimpleName());
        }
    }
}
