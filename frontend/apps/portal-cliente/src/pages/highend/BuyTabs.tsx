import { NavLink } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import './highEnd.css';

/**
 * Pestañas de «Comprar» (add-gama-alta-coleccion): «Todos los vehículos» y «Gama alta y colección». El menú superior ya
 * no cabe a 1366 px, así que la sección vive como pestaña de «Comprar» en vez de un ítem más del menú.
 */
export function BuyTabs({ tone = 'light' }: { tone?: 'light' | 'dark' }) {
  const { t } = useTranslation();
  return (
    <nav className={'m-buy-tabs m-buy-tabs--' + tone} aria-label={t('highEnd.buyTabs.label')}>
      <NavLink to="/search" end className={({ isActive }) => (isActive ? 'on' : undefined)}>
        {t('highEnd.buyTabs.all')}
      </NavLink>
      <NavLink to="/gama-alta" className={({ isActive }) => (isActive ? 'on' : undefined)}>
        <span className="m-buy-tabs__dot" aria-hidden="true" />
        {t('highEnd.nav')}
      </NavLink>
    </nav>
  );
}
