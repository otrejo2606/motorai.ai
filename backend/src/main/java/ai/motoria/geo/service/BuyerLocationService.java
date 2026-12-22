package ai.motoria.geo.service;

import ai.motoria.common.port.GeoPlace;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.geo.domain.BuyerLocation;
import ai.motoria.geo.dto.GeoViews;
import ai.motoria.geo.repository.BuyerLocationRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * «Cerca de» saved in the account of a signed-in buyer (add-ubicacion-cercania): canton and optional district only.
 * Anonymous visitors keep it in the browser.
 */
@ApplicationScoped
public class BuyerLocationService {

    @Inject
    BuyerLocationRepository repository;

    @Inject
    GeoPlaceService placeService;

    @Inject
    CurrentUser currentUser;

    @Transactional
    public Optional<GeoViews.PlaceView> current() {
        return repository.findByIdOptional(currentUser.id())
                .flatMap(saved -> placeService.find(saved.getCantonCode(), saved.getDistrictCode()))
                .map(GeoViews.PlaceView::of);
    }

    @Transactional
    public GeoViews.PlaceView save(GeoViews.BuyerLocationRequest request) {
        GeoPlace place = placeService.require(request.cantonCode(), blankToNull(request.districtCode()));
        UUID userId = currentUser.id();
        Instant now = Instant.now();
        repository.findByIdOptional(userId).ifPresentOrElse(
                saved -> saved.change(place.cantonCode(), place.districtCode(), now),
                () -> repository.persist(BuyerLocation.of(userId, place.cantonCode(), place.districtCode(), now)));
        return GeoViews.PlaceView.of(place);
    }

    @Transactional
    public void delete() {
        repository.deleteById(currentUser.id());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
