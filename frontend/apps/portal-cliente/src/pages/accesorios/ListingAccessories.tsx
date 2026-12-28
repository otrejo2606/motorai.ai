import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { DEFAULT_CREDIT_TERM, useForVehicle, useLoanProducts, type FitOffer, type ForVehicle } from '@motoria/api';
import { CategoryIcon, usePartsFormat } from './partsUi';
import { extraMonthly, lowestCrcRate } from './fitUi';
import './accesorios.css';

// «Póngale su toque a este {modelo}» (add-accesorios-compatibles): en la ficha de un anuncio publicado, tres
// sugerencias que le calzan (el kit de Motoria, un juego de 4 llantas de su medida y unos aros de su patrón) y, si hay
// créditos en colones publicados, cuánto sumaría el kit a la cuota del crédito del carro.

interface Suggestion {
  key: string;
  icon: string;
  title: string;
  detail: string;
  amount: number;
  href: string;
}

function first(data: ForVehicle, section: string): FitOffer | null {
  return data.sections.find((item) => item.code === section)?.items.find((item) => item.status === 'FITS' || item.status === 'FITS_WITH_NOTE') ?? null;
}

export function suggestionsOf(data: ForVehicle, listingId: string, t: (key: string, options?: Record<string, unknown>) => string): Suggestion[] {
  const base = '/accesorios/para-su-carro?anuncio=' + encodeURIComponent(listingId);
  const list: Suggestion[] = [];
  const kit = data.kits[0];
  if (kit) {
    list.push({ key: 'kit', icon: 'box', title: kit.name, detail: t('parts.fit.teaser.kitDetail', { count: kit.items.length }), amount: kit.total, href: base });
  }
  const tire = first(data, 'llantas');
  if (tire) {
    list.push({
      key: 'tires',
      icon: 'tire',
      title: t('parts.fit.teaser.tires'),
      detail: tire.offer.title,
      amount: tire.offer.setPrice ?? tire.offer.price * 4,
      href: base + '&seccion=llantas',
    });
  }
  const wheel = first(data, 'aros');
  if (wheel) {
    list.push({ key: 'wheels', icon: 'wheel', title: t('parts.fit.teaser.wheels'), detail: wheel.offer.title, amount: wheel.offer.price * 4, href: base + '&seccion=aros' });
  }
  const offroad = first(data, 'offroad');
  if (list.length < 3 && offroad) {
    list.push({ key: 'offroad', icon: 'shield', title: offroad.offer.title, detail: offroad.offer.categoryName, amount: offroad.offer.price, href: base + '&seccion=offroad' });
  }
  return list.slice(0, 3);
}

export function ListingAccessories({ listingId }: { listingId: string }) {
  const { t } = useTranslation();
  const format = usePartsFormat();
  const fit = useForVehicle({ kind: 'listing', listingId }, null, 0, 4);
  const loans = useLoanProducts();
  if (!fit.data || fit.data.total === 0) return null;
  const suggestions = suggestionsOf(fit.data, listingId, t);
  if (suggestions.length === 0) return null;
  const model = fit.data.profile.modelName ?? fit.data.profile.makeName ?? '';
  const kit = fit.data.kits[0];
  const monthly = kit ? extraMonthly(kit.total, lowestCrcRate(loans.data), DEFAULT_CREDIT_TERM) : null;
  return (
    <section className="m-parts-box m-fit-teaser" aria-labelledby="fit-teaser">
      <header className="m-fit-section__head">
        <h2 id="fit-teaser">{t('parts.fit.teaser.title', { model })}</h2>
        <Link to={'/accesorios/para-su-carro?anuncio=' + encodeURIComponent(listingId)}>{t('parts.fit.teaser.all', { count: fit.data.total })}</Link>
      </header>
      <ul className="m-fit-teaser__list">
        {suggestions.map((item) => (
          <li key={item.key}>
            <Link to={item.href} className="m-fit-teaser__item">
              <CategoryIcon icon={item.icon} size={30} />
              <span>
                <b>{item.title}</b>
                <small>{item.detail}</small>
              </span>
              <span className="m-fit-teaser__price">{format.price(item.amount)}</span>
            </Link>
          </li>
        ))}
      </ul>
      {monthly ? (
        <p className="m-fit-teaser__credit">
          {t('parts.fit.teaser.credit', { amount: format.price(monthly) })} <small>{t('parts.fit.teaser.creditHint', { months: DEFAULT_CREDIT_TERM })}</small>
        </p>
      ) : null}
    </section>
  );
}
