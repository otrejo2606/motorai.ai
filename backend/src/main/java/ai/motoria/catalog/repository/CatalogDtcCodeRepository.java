package ai.motoria.catalog.repository;

import ai.motoria.catalog.domain.CatalogDtcCode;
import ai.motoria.common.port.ObdProtocol;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence only. Queries use fixed fragments with named parameters.
 */
@ApplicationScoped
public class CatalogDtcCodeRepository implements PanacheRepositoryBase<CatalogDtcCode, UUID> {

    /** The entry with exactly this key (null parts match null). */
    public Optional<CatalogDtcCode> findByKey(ObdProtocol protocol, String makeCode, String code, Integer yearFrom,
                                              Integer yearTo) {
        StringBuilder query = new StringBuilder("protocol = :protocol and code = :code");
        Parameters parameters = Parameters.with("protocol", protocol).and("code", code);
        nullable(query, parameters, "makeCode", "make", makeCode);
        nullable(query, parameters, "yearFrom", "yearFrom", yearFrom);
        nullable(query, parameters, "yearTo", "yearTo", yearTo);
        return find(query.toString(), parameters).firstResultOptional();
    }

    private static void nullable(StringBuilder query, Parameters parameters, String field, String name, Object value) {
        if (value == null) {
            query.append(" and ").append(field).append(" is null");
        } else {
            query.append(" and ").append(field).append(" = :").append(name);
            parameters.and(name, value);
        }
    }

    /** Active entries of the codes in the protocol, generic or of the make. */
    public List<CatalogDtcCode> listActiveFor(ObdProtocol protocol, Collection<String> codes, String makeCode) {
        if (codes.isEmpty()) {
            return List.of();
        }
        if (makeCode == null) {
            return list("active = true and protocol = :protocol and code in :codes and makeCode is null",
                    Parameters.with("protocol", protocol).and("codes", codes));
        }
        return list("active = true and protocol = :protocol and code in :codes and (makeCode is null or makeCode = :make)",
                Parameters.with("protocol", protocol).and("codes", codes).and("make", makeCode));
    }

    /** Active OBD-I entries of a make. */
    public List<CatalogDtcCode> listActiveObd1(String makeCode) {
        return list("active = true and protocol = :protocol and makeCode = :make",
                Parameters.with("protocol", ObdProtocol.OBD_I).and("make", makeCode));
    }

    public List<CatalogDtcCode> listActiveBySource(String source) {
        return list("active = true and source = :source", Parameters.with("source", source));
    }

    /**
     * Backoffice search.
     *
     * @param text start of the code or part of the description, case-insensitive; null for all
     * @param make make code, "-" for generic entries only; null for all
     */
    public PanacheQuery<CatalogDtcCode> search(String text, String make, ObdProtocol protocol, String source,
                                               Boolean active, int page, int size) {
        StringBuilder query = new StringBuilder("1 = 1");
        Parameters parameters = new Parameters();
        if (text != null) {
            query.append(TEXT_CLAUSE);
            parameters.and("code", escapeLike(text.toUpperCase(Locale.ROOT)) + "%")
                    .and("text", "%" + escapeLike(text.toLowerCase(Locale.ROOT)) + "%");
        }
        if ("-".equals(make)) {
            query.append(" and makeCode is null");
        } else if (make != null) {
            query.append(" and makeCode = :make");
            parameters.and("make", make);
        }
        if (protocol != null) {
            query.append(" and protocol = :protocol");
            parameters.and("protocol", protocol);
        }
        if (source != null) {
            query.append(" and source = :source");
            parameters.and("source", source);
        }
        if (active != null) {
            query.append(" and active = :active");
            parameters.and("active", active);
        }
        return find(query.toString(), Sort.ascending("code", "makeCode", "yearFrom"), parameters).page(page, size);
    }

    public List<String> sources() {
        return getEntityManager()
                .createQuery("select distinct e.source from CatalogDtcCode e order by e.source", String.class)
                .getResultList();
    }

    /** Text search; the wildcards of the typed text are escaped with a backslash (audit B5). */
    static final String TEXT_CLAUSE = " and (code like :code escape '\\' or lower(descriptionEs) like :text escape '\\')";

    /** The text as a literal inside a LIKE pattern: {@code \}, {@code %} and {@code _} are escaped with {@code \}. */
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
