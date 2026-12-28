package ai.motoria.bluebook.service;

import ai.motoria.bluebook.domain.MarketSnapshot;
import ai.motoria.bluebook.dto.BluebookViews;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.BluebookSeoPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The guide for the pages search engines read (add-bluebook): only what has enough sample.
 */
@ApplicationScoped
public class BluebookSeoPortAdapter implements BluebookSeoPort {

    @Inject
    BluebookService bluebookService;

    @Inject
    BluebookSettings settings;

    @Override
    @Transactional
    public List<GuideEntry> indexable() {
        int minSample = settings.minSample();
        List<GuideEntry> entries = new ArrayList<>();
        for (BluebookService.ModelGroup group : bluebookService.modelGroups()) {
            MarketSnapshot all = group.all();
            if (all.pricedCount() < minSample || !pathSafe(all.makeKey(), all.modelKey())) {
                continue;
            }
            entries.add(new GuideEntry(all.makeKey(), all.modelKey(), all.brand(), all.model(),
                    MarketSnapshot.ALL_YEARS, group.day()));
            group.years().stream().filter(row -> row.pricedCount() >= minSample)
                    .forEach(row -> entries.add(new GuideEntry(row.makeKey(), row.modelKey(), row.brand(), row.model(),
                            row.modelYear(), group.day())));
        }
        return entries;
    }

    @Override
    public Optional<GuideFigures> figures(String makeKey, String modelKey, Integer modelYear) {
        BluebookViews.Guide guide;
        try {
            guide = bluebookService.guide(makeKey, modelKey, modelYear);
        } catch (InvalidRequestException invalid) {
            return Optional.empty();
        }
        if (!BluebookViews.STATUS_OK.equals(guide.status()) || guide.figures() == null || guide.brand() == null) {
            return Optional.empty();
        }
        BluebookViews.Figures figures = guide.figures();
        return Optional.of(new GuideFigures(guide.brand(), guide.modelName(), guide.year(), figures.listings(),
                figures.average(), figures.median(), figures.low(), figures.high(),
                guide.mileage() == null ? null : guide.mileage().median()));
    }

    /** Keys that make a path of the portal: MAKE and MAKE.MODEL of letters, digits and hyphens. */
    private static boolean pathSafe(String makeKey, String modelKey) {
        if (!BluebookKeys.PART.matcher(makeKey).matches() || !modelKey.startsWith(makeKey + ".")) {
            return false;
        }
        return BluebookKeys.PART.matcher(modelKey.substring(makeKey.length() + 1)).matches();
    }
}
