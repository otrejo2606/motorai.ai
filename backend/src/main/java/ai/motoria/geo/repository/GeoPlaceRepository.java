package ai.motoria.geo.repository;

import ai.motoria.common.port.GeoPlace;
import ai.motoria.geo.domain.GeoCanton;
import ai.motoria.geo.domain.GeoDistrict;
import io.quarkus.hibernate.orm.panache.Panache;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Reads the reference tables of {@code geo} (a few hundred rows; the service keeps them in memory). */
@ApplicationScoped
public class GeoPlaceRepository {

    public List<GeoPlace> cantons() {
        return Panache.getEntityManager().createQuery("select c from GeoCanton c order by c.code", GeoCanton.class)
                .getResultList().stream()
                .map(canton -> new GeoPlace(canton.getProvince(), canton.getCode(), canton.getName(), null, null,
                        canton.getLatitude().doubleValue(), canton.getLongitude().doubleValue()))
                .toList();
    }

    public List<GeoPlace> districts(List<GeoPlace> cantons) {
        Map<String, GeoPlace> byCode = cantons.stream().collect(Collectors.toMap(GeoPlace::cantonCode, Function.identity()));
        return Panache.getEntityManager().createQuery("select d from GeoDistrict d order by d.code", GeoDistrict.class)
                .getResultList().stream()
                .filter(district -> byCode.containsKey(district.getCantonCode()))
                .map(district -> {
                    GeoPlace canton = byCode.get(district.getCantonCode());
                    return new GeoPlace(canton.province(), canton.cantonCode(), canton.cantonName(), district.getCode(),
                            district.getName(), district.getLatitude().doubleValue(),
                            district.getLongitude().doubleValue());
                })
                .toList();
    }
}
