package ai.motoria.media.repository;

import ai.motoria.media.domain.PhotoProtocolSlot;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class PhotoProtocolSlotRepository implements PanacheRepositoryBase<PhotoProtocolSlot, UUID> {

    /** Car protocol of the country. */
    public List<PhotoProtocolSlot> listByCountry(String countryCode) {
        return listByCountry(countryCode, "CAR");
    }

    public List<PhotoProtocolSlot> listByCountry(String countryCode, String category) {
        return list("countryCode = ?1 and category = ?2", Sort.ascending("displayOrder"), countryCode, category);
    }

    /** Any kind of vehicle: an upload only needs to know that the slot exists. */
    public Optional<PhotoProtocolSlot> findByCountryAndCode(String countryCode, String code) {
        return find("countryCode = ?1 and code = ?2", countryCode, code).firstResultOptional();
    }

    public Optional<PhotoProtocolSlot> findByCountryCategoryAndCode(String countryCode, String category, String code) {
        return find("countryCode = ?1 and category = ?2 and code = ?3", countryCode, category, code)
                .firstResultOptional();
    }
}
