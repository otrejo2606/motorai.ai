package ai.motoria.inspection.service;

import ai.motoria.inspection.domain.TiveEffect;
import ai.motoria.inspection.domain.TivePolicy;
import ai.motoria.inspection.domain.TiveRating;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.EnumMap;
import java.util.Map;

/**
 * Settings of the TIVE card reading (add-lectura-tive-dekra, design D3). Every value has a default; the effect of each
 * rating is configurable (OBSERVATION, REINSPECTION or SUSPEND_SEAL).
 */
@ApplicationScoped
public class TiveSettings {

    @ConfigProperty(name = "motoria.inspection.tive.effect.leve", defaultValue = "OBSERVATION")
    TiveEffect leveEffect = TiveEffect.OBSERVATION;

    @ConfigProperty(name = "motoria.inspection.tive.effect.grave", defaultValue = "REINSPECTION")
    TiveEffect graveEffect = TiveEffect.REINSPECTION;

    @ConfigProperty(name = "motoria.inspection.tive.effect.muy-grave", defaultValue = "SUSPEND_SEAL")
    TiveEffect muyGraveEffect = TiveEffect.SUSPEND_SEAL;

    /** An inspection older than this raises an alert. */
    @ConfigProperty(name = "motoria.inspection.tive.max-age-months", defaultValue = "12")
    int maxAgeMonths = 12;

    @ConfigProperty(name = "motoria.inspection.tive.km-tolerance", defaultValue = "1000")
    int kmTolerance = 1000;

    @ConfigProperty(name = "motoria.inspection.tive.max-file-bytes", defaultValue = "8388608")
    int maxFileBytes = 8_388_608;

    @ConfigProperty(name = "motoria.inspection.tive.max-pdf-pages", defaultValue = "3")
    int maxPdfPages = 3;

    public TivePolicy.Settings policy() {
        Map<TiveRating, TiveEffect> effects = new EnumMap<>(TiveRating.class);
        effects.put(TiveRating.LEVE, leveEffect);
        effects.put(TiveRating.GRAVE, graveEffect);
        effects.put(TiveRating.MUY_GRAVE, muyGraveEffect);
        return new TivePolicy.Settings(effects, maxAgeMonths, kmTolerance);
    }

    public int maxFileBytes() {
        return maxFileBytes;
    }

    public int maxPdfPages() {
        return maxPdfPages;
    }
}
