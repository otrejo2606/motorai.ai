package ai.motoria.catalog.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;

/**
 * OBD cut of one make (add-lectura-obd, design D1, V83 catalog.obd_make_setting): the first model year with OBD-II,
 * when the make differs from the general cut (1996). A side table so catalog.make is not altered; maintained by SQL.
 */
@Entity
@Table(name = "obd_make_setting", schema = "catalog")
public class CatalogObdMakeSetting extends AuditableEntity {

    @Id
    @Column(name = "make_code", nullable = false, length = 40)
    private String makeCode;

    @Column(name = "obd2_from_year", nullable = false)
    private int obd2FromYear;

    protected CatalogObdMakeSetting() {
    }

    public static CatalogObdMakeSetting create(String makeCode, int obd2FromYear) {
        CatalogObdMakeSetting setting = new CatalogObdMakeSetting();
        setting.makeCode = Objects.requireNonNull(makeCode);
        setting.obd2FromYear = obd2FromYear;
        return setting;
    }

    public String getMakeCode() {
        return makeCode;
    }

    public int getObd2FromYear() {
        return obd2FromYear;
    }
}
