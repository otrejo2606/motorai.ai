package ai.motoria.catalog.repository;

import ai.motoria.catalog.domain.CatalogObdMakeSetting;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class CatalogObdMakeSettingRepository implements PanacheRepositoryBase<CatalogObdMakeSetting, String> {
}
