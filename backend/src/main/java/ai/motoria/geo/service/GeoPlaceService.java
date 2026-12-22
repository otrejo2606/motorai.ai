package ai.motoria.geo.service;

import ai.motoria.common.domain.GeoPoint;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.GeoPlace;
import ai.motoria.common.port.GeoPlacePort;
import ai.motoria.geo.domain.GeoCatalog;
import ai.motoria.geo.dto.GeoViews;
import ai.motoria.geo.exception.GeoErrorCodes;
import ai.motoria.geo.repository.GeoPlaceRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Cantons and districts of Costa Rica (add-ubicacion-cercania). The reference tables only change with a migration, so
 * they are read once and kept in memory. Implements {@link GeoPlacePort} for the listing search.
 */
@ApplicationScoped
public class GeoPlaceService implements GeoPlacePort {

    @Inject
    GeoPlaceRepository repository;

    private volatile GeoCatalog catalog;

    @Transactional
    public GeoCatalog catalog() {
        GeoCatalog current = catalog;
        if (current == null) {
            List<GeoPlace> cantons = repository.cantons();
            current = new GeoCatalog(cantons, repository.districts(cantons));
            catalog = current;
        }
        return current;
    }

    public GeoViews.PlacesView places() {
        GeoCatalog current = catalog();
        Map<String, List<GeoViews.DistrictView>> districts = current.districts().stream()
                .collect(Collectors.groupingBy(GeoPlace::cantonCode, Collectors.mapping(
                        district -> new GeoViews.DistrictView(district.districtCode(), district.districtName(),
                                district.latitude(), district.longitude()), Collectors.toList())));
        return new GeoViews.PlacesView(current.cantons().stream()
                .map(canton -> new GeoViews.CantonView(canton.cantonCode(), canton.province(), canton.cantonName(),
                        canton.latitude(), canton.longitude(), districts.getOrDefault(canton.cantonCode(), List.of())))
                .toList());
    }

    /**
     * The nearest place to a point sent by the browser. The point is rounded to about 1 km first (the portal already
     * sends it rounded), it is not stored and it is not logged.
     */
    public GeoViews.PlaceView nearest(Double latitude, Double longitude) {
        GeoPoint point = point(latitude, longitude).coarse();
        return nearest(point).map(GeoViews.PlaceView::of)
                .orElseThrow(() -> new InvalidRequestException(GeoErrorCodes.GEO_PLACE_UNKNOWN, "No places loaded"));
    }

    @Override
    public Optional<GeoPlace> cantonByName(String province, String name) {
        if (province == null || name == null || name.isBlank()) {
            return Optional.empty();
        }
        String wanted = fold(name);
        List<GeoPlace> matches = catalog().cantons().stream()
                .filter(canton -> province.equals(canton.province()) && fold(canton.cantonName()).equals(wanted))
                .toList();
        return matches.size() == 1 ? Optional.of(matches.get(0)) : Optional.empty();
    }

    private static String fold(String value) {
        return java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    @Override
    public Optional<GeoPlace> find(String code) {
        return catalog().find(code);
    }

    @Override
    public Optional<GeoPlace> find(String cantonCode, String districtCode) {
        return catalog().find(cantonCode, districtCode);
    }

    @Override
    public Optional<GeoPlace> nearest(GeoPoint point) {
        return catalog().nearest(point);
    }

    public GeoPlace require(String cantonCode, String districtCode) {
        return find(cantonCode, districtCode).orElseThrow(() -> new InvalidRequestException(
                GeoErrorCodes.GEO_PLACE_UNKNOWN, "Unknown canton or district",
                List.of(districtCode == null ? String.valueOf(cantonCode) : cantonCode + "/" + districtCode)));
    }

    static GeoPoint point(Double latitude, Double longitude) {
        if (latitude == null || longitude == null || !GeoPoint.valid(latitude, longitude)) {
            throw new InvalidRequestException(GeoErrorCodes.GEO_COORDINATES_INVALID, "Invalid coordinates");
        }
        return new GeoPoint(latitude, longitude);
    }
}
