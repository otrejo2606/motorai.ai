package ai.motoria.bluebook.service;

import ai.motoria.bluebook.domain.MarketSnapshot;
import ai.motoria.bluebook.dto.BluebookViews;
import ai.motoria.bluebook.repository.MarketSnapshotRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Backoffice view of the price guide (add-bluebook): which models and years reach the minimum sample in the last
 * snapshot and which do not, and when the daily job last ran. Aggregates only.
 */
@ApplicationScoped
public class BluebookCoverageService {

    static final int MAX_ROWS = 500;

    @Inject
    BluebookService bluebookService;

    @Inject
    BluebookSnapshotService snapshotService;

    @Inject
    MarketSnapshotRepository repository;

    @Inject
    BluebookSettings settings;

    /**
     * @param text   part of the brand or the model; null for every model
     * @param sample ENOUGH, INSUFFICIENT or null for both
     */
    @Transactional
    public BluebookViews.Coverage coverage(String text, String sample) {
        int minSample = settings.minSample();
        String needle = text == null || text.isBlank() ? null : text.trim().toLowerCase(Locale.ROOT);
        List<BluebookService.ModelGroup> groups = bluebookService.modelGroups();
        LocalDate day = groups.isEmpty() ? null : groups.get(0).day();
        int withSample = 0;
        int yearGroups = 0;
        int yearGroupsWithSample = 0;
        boolean truncated = false;
        List<BluebookViews.CoverageModel> rows = new ArrayList<>();
        for (BluebookService.ModelGroup group : groups) {
            MarketSnapshot all = group.all();
            boolean enough = all.pricedCount() >= minSample;
            withSample += enough ? 1 : 0;
            yearGroups += group.years().size();
            yearGroupsWithSample += (int) group.years().stream().filter(row -> row.pricedCount() >= minSample).count();
            if (needle != null && !(all.brand() + " " + all.model()).toLowerCase(Locale.ROOT).contains(needle)) {
                continue;
            }
            if (("ENOUGH".equals(sample) && !enough) || ("INSUFFICIENT".equals(sample) && enough)) {
                continue;
            }
            if (rows.size() >= MAX_ROWS) {
                truncated = true;
                continue;
            }
            rows.add(new BluebookViews.CoverageModel(all.makeKey(), all.modelKey(), all.brand(), all.model(),
                    all.category(), all.activeCount(), all.pricedCount(), enough, all.soldCount(), all.demo(),
                    group.years().stream().map(row -> new BluebookViews.CoverageYear(row.modelYear(),
                            row.activeCount(), row.pricedCount(), row.pricedCount() >= minSample)).toList()));
        }
        BluebookViews.RunInfo run = repository.lastRun(settings.country())
                .map(last -> new BluebookViews.RunInfo(last.snapshotDate(), last.trigger(), last.groups(),
                        last.listings(), last.sold(), last.priceChanges(), last.finishedAt()))
                .orElse(null);
        return new BluebookViews.Coverage(day, run, minSample, groups.size(), withSample, yearGroups,
                yearGroupsWithSample, truncated, rows);
    }

    /** Takes today's snapshot again on request (its rows are replaced). */
    public BluebookViews.SnapshotOutcome snapshotNow() {
        BluebookSnapshotService.Outcome outcome = snapshotService.take(settings.today(),
                BluebookSnapshotService.TRIGGER_MANUAL, true);
        return new BluebookViews.SnapshotOutcome(outcome.taken(), outcome.day(), outcome.groups(), outcome.listings(),
                outcome.sold(), outcome.priceChanges());
    }
}
