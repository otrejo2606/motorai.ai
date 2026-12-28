package ai.motoria.listing.service;

import ai.motoria.common.port.ListingBluebookPort;
import ai.motoria.listing.repository.ListingBluebookQueries;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Listings as anonymous observations for the price guide (add-bluebook) and the price trajectory of each listing.
 */
@ApplicationScoped
public class ListingBluebookPortAdapter implements ListingBluebookPort {

    @Inject
    ListingBluebookQueries queries;

    @Override
    @Transactional
    public List<Observation> published(String countryCode, String makeKey, String modelKey) {
        return queries.published(countryCode, makeKey, modelKey);
    }

    @Override
    @Transactional
    public List<Sale> soldBetween(String countryCode, Instant from, Instant to) {
        return queries.soldBetween(countryCode, from, to);
    }

    @Override
    @Transactional
    public int recordPriceTrajectory(String countryCode, LocalDate day) {
        return queries.recordPriceTrajectory(countryCode, day);
    }
}
