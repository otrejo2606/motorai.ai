import { useTranslation } from 'react-i18next';
import { Link } from 'react-router-dom';
import { AdminIcon, PageTitle, type AdminNavGroup } from '@motoria/ui';

/** Inicio del backoffice: las secciones que el rol puede abrir, en tarjetas agrupadas como el menu lateral. */
export function DashboardPage({ groups }: { groups: AdminNavGroup[] }) {
  const { t } = useTranslation();
  return (
    <>
      <PageTitle subtitle={t('backoffice.dashboard.subtitle')}>{t('backoffice.dashboard.title')}</PageTitle>
      {groups
        .filter((group) => group.label)
        .map((group) => (
          <section key={group.id} className={'m-dash__group m-dash__group--' + group.id} aria-labelledby={'dash-' + group.id}>
            <h2 id={'dash-' + group.id} className="m-dash__group-title">
              {group.label}
            </h2>
            <ul className="m-dash__grid">
              {group.items.map((item) => (
                <li key={item.to}>
                  <Link to={item.to} className="m-dash__card">
                    <span className="m-dash__icon">
                      <AdminIcon name={item.icon} size={22} />
                    </span>
                    <span>
                      <span className="m-dash__label">{item.label}</span>
                      {item.hint ? <span className="m-dash__hint">{item.hint}</span> : null}
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
          </section>
        ))}
    </>
  );
}
