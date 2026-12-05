import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useCompareList } from './compareList';
import './pricing.css';

/** Boton para agregar o quitar un anuncio de la comparacion (hasta 4). aria-pressed indica el estado. */
export function CompareToggle({ listingId, name }: { listingId: string; name: string }) {
  const { t } = useTranslation();
  const { ids, toggle, full } = useCompareList();
  const selected = ids.includes(listingId);
  const disabled = !selected && full;
  return (
    <button
      type="button"
      className={selected ? 'm-compare-toggle m-compare-toggle--on' : 'm-compare-toggle'}
      aria-pressed={selected}
      aria-label={(selected ? t('pricing.compare.remove') : t('pricing.compare.add')) + ': ' + name}
      title={disabled ? t('pricing.compare.full') : undefined}
      disabled={disabled}
      onClick={() => toggle(listingId)}
    >
      <span aria-hidden="true">{selected ? '✓' : '+'}</span> {selected ? t('pricing.compare.added') : t('pricing.compare.add')}
    </button>
  );
}

/** Barra con el numero de anuncios elegidos y el enlace al comparador; no se muestra si la lista esta vacia. */
export function CompareTray() {
  const { t } = useTranslation();
  const { ids, clear } = useCompareList();
  if (ids.length === 0) return null;
  return (
    <aside className="m-compare-tray" aria-label={t('pricing.compare.trayTitle')}>
      <p className="m-compare-tray__count" aria-live="polite">
        {t('pricing.compare.trayCount', { count: ids.length })}
      </p>
      {ids.length >= 2 ? (
        <Link className="m-btn m-btn--primary m-compare-tray__go" to={'/compare?ids=' + ids.map(encodeURIComponent).join(',')}>
          {t('pricing.compare.go')}
        </Link>
      ) : (
        <p className="m-compare-tray__hint">{t('pricing.compare.needMore')}</p>
      )}
      <button type="button" className="m-btn m-btn--secondary" onClick={clear}>
        {t('pricing.compare.clear')}
      </button>
    </aside>
  );
}
