package ai.motoria.promotion.service;

import ai.motoria.promotion.domain.RoundupTheme;
import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.IsoFields;

/**
 * Weekly roundup drafts (add-captacion-mercado D9), Mondays at 7:00 Costa Rica time. The theme rotates by week; the
 * drafts wait for a person of the backoffice to approve them, like any other post.
 */
@ApplicationScoped
public class SocialRoundupJob {

    @Inject
    SocialPostService socialPostService;

    @ConfigProperty(name = "motoria.promotion.jobs.enabled", defaultValue = "true")
    boolean enabled;

    @ConfigProperty(name = "motoria.promotion.roundup.enabled", defaultValue = "true")
    boolean roundupEnabled;

    @Scheduled(cron = "{motoria.promotion.roundup.cron:0 0 7 ? * MON}", timeZone = "America/Costa_Rica",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void weekly() {
        if (!enabled || !roundupEnabled) {
            return;
        }
        RoundupTheme theme = themeFor(LocalDate.now(ZoneId.of("America/Costa_Rica")));
        try {
            int created = socialPostService.createWeeklyRoundups(theme);
            Log.infov("promotion.roundup.weekly theme={0} drafts={1}", theme, created);
        } catch (RuntimeException exception) {
            Log.warnv(exception, "promotion.roundup.weekly-failed theme={0}", theme);
        }
    }

    static RoundupTheme themeFor(LocalDate day) {
        RoundupTheme[] themes = RoundupTheme.values();
        return themes[day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) % themes.length];
    }
}
