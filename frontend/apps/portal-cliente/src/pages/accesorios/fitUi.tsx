import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  addKitToCart,
  boltPatternLabel,
  kitCartEntries,
  monthlyPayment,
  useCart,
  type FitKit,
  type FitOffer,
  type FitProfile,
  type FitReason,
  type FitStatus,
} from '@motoria/api';
import { CategoryIcon, OfferCard, usePartsFormat } from './partsUi';

// Piezas de «Accesorios para su carro» (add-accesorios-compatibles): la tarjeta oscura del vehículo con sus chips, la
// etiqueta de compatibilidad (verde calza, ámbar calza con nota, rojo no calza, gris confírmelo con la tienda), el kit
// armado por Motoria, «¿Cómo sabemos que calza?» y «Cómo funciona».

type T = (key: string, options?: Record<string, unknown>) => string;

/** Nombre corto del vehículo: «Montero Sport 2014» (o la marca si no hay modelo). */
export function vehicleShortName(profile: FitProfile): string {
  return [profile.modelName ?? profile.makeName, profile.year].filter(Boolean).join(' ');
}

/** Texto de una razón del motor; los valores llegan en orden (`{{0}}`, `{{1}}`…). */
export function fitReasonText(t: T, reason: FitReason, locale: string, profile?: FitProfile): string {
  const values: Record<string, unknown> = { car: profile ? vehicleShortName(profile) : '' };
  reason.values.forEach((value, index) => {
    values[String(index)] = /^\d+x\d+(\.\d+)?$/.test(value) ? boltPatternLabel(value, locale === 'en' ? 'en' : 'es') : value;
  });
  if (reason.code === 'BODY_TYPE') values['0'] = t('specs.bodyType.' + reason.values[0], { defaultValue: reason.values[0] });
  if (reason.code.startsWith('REQUIRES_')) values['0'] = t('specs.drivetrain.' + reason.values[0], { defaultValue: reason.values[0] });
  return t('parts.fit.reason.' + reason.code, { ...values, defaultValue: reason.code });
}

/** La razón que se muestra en la etiqueta: la primera que explica el estado. */
function mainReason(status: FitStatus, reasons: FitReason[]): FitReason | null {
  if (status === 'FITS') return null;
  return reasons[0] ?? null;
}

export function FitTag({ status, reasons, profile }: { status: FitStatus; reasons: FitReason[]; profile: FitProfile }) {
  const { t, i18n } = useTranslation();
  const reason = mainReason(status, reasons);
  const car = vehicleShortName(profile);
  const tone = status === 'FITS' ? 'fits' : status === 'FITS_WITH_NOTE' ? 'note' : status === 'NO_FIT' ? 'nofit' : 'unknown';
  const icon = status === 'FITS' ? '✓' : status === 'FITS_WITH_NOTE' ? '⚠' : status === 'NO_FIT' ? '✕' : '?';
  const label =
    status === 'FITS'
      ? t('parts.fit.tag.FITS', { car })
      : reason
        ? fitReasonText(t, reason, i18n.language, profile)
        : t('parts.fit.tag.' + status, { car });
  const detail = status === 'FITS_WITH_NOTE' || status === 'UNKNOWN' ? reasons.slice(1).map((one) => fitReasonText(t, one, i18n.language, profile)) : [];
  return (
    <p className={'m-fit-tag m-fit-tag--' + tone} data-status={status}>
      <span aria-hidden="true">{icon}</span> <span>{status === 'UNKNOWN' && !reason ? t('parts.fit.tag.UNKNOWN') : label}</span>
      {status === 'UNKNOWN' ? <small> · {t('parts.fit.tag.UNKNOWN')}</small> : null}
      {detail.length > 0 ? <small className="m-fit-tag__more">{detail.join(' · ')}</small> : null}
    </p>
  );
}

/** Patrón de pernos que piden las razones de un aro que no calza («su carro usa 6×139,7»). */
export function carBoltPattern(item: FitOffer): string | null {
  const reason = item.reasons.find((one) => one.code === 'BOLT_PATTERN');
  return reason?.values[1] ?? null;
}

export function FitOfferCard({
  item,
  profile,
  onShowPattern,
}: {
  item: FitOffer;
  profile: FitProfile;
  onShowPattern?: (pattern: string) => void;
}) {
  const { t, i18n } = useTranslation();
  const pattern = item.status === 'NO_FIT' ? carBoltPattern(item) ?? profile.boltPattern : null;
  return (
    <OfferCard
      offer={item.offer}
      carId={null}
      showCompat={false}
      tag={<FitTag status={item.status} reasons={item.reasons} profile={profile} />}
      hideActions={item.status === 'NO_FIT'}
      footer={
        item.status === 'NO_FIT' && pattern && onShowPattern ? (
          <div className="m-parts-card__actions">
            <button type="button" className="m-btn m-btn--secondary m-btn--pill" onClick={() => onShowPattern(pattern)}>
              {t('parts.fit.showPattern', { pattern: boltPatternLabel(pattern, i18n.language === 'en' ? 'en' : 'es') })}
            </button>
          </div>
        ) : null
      }
    />
  );
}

export function VehicleCard({ profile, total, children }: { profile: FitProfile; total: number; children?: React.ReactNode }) {
  const { t, i18n } = useTranslation();
  const locale = i18n.language === 'en' ? 'en' : 'es';
  const chips = [
    profile.drivetrain ? t('parts.fit.chip.drive.' + profile.drivetrain) : null,
    profile.bodyType ? t('specs.bodyType.' + profile.bodyType, profile.bodyType) : null,
    profile.tireSizeLabel ? t('parts.fit.chip.tire', { size: profile.tireSizeLabel }) : null,
    profile.boltPattern ? t('parts.fit.chip.bolts', { pattern: boltPatternLabel(profile.boltPattern, locale) }) : null,
  ].filter((chip): chip is string => Boolean(chip));
  return (
    <section className="m-fit-car" aria-label={profile.title}>
      <div className="m-fit-car__media" aria-hidden="true">
        {profile.photoUrl ? <img src={profile.photoUrl} alt="" /> : <CategoryIcon icon="car" size={64} />}
      </div>
      <div className="m-fit-car__body">
        <p className="m-fit-car__eyebrow">{t('parts.fit.source.' + profile.source)}</p>
        <h2>{profile.title}</h2>
        <ul className="m-fit-car__chips">
          {chips.map((chip) => (
            <li key={chip}>{chip}</li>
          ))}
        </ul>
        <p className="m-fit-car__count">{t('parts.fit.totalFits', { count: total, car: vehicleShortName(profile) })}</p>
        {children}
      </div>
    </section>
  );
}

/** El kit armado por Motoria: lista, precio tachado, ahorro, cuotas y «Armar mi kit». */
export function KitCard({ kit, profile, monthly }: { kit: FitKit; profile: FitProfile; monthly?: number | null }) {
  const { t } = useTranslation();
  const format = usePartsFormat();
  const cart = useCart();
  const inCart = kit.items.every((line) => cart.some((entry) => entry.offerId === line.offer.id && entry.kitId === kit.id));
  return (
    <section className="m-fit-kit" aria-labelledby={'kit-' + kit.id}>
      <p className="m-fit-kit__eyebrow">{t('parts.fit.kit.eyebrow', { car: vehicleShortName(profile) })}</p>
      <h3 id={'kit-' + kit.id}>{kit.name}</h3>
      {kit.description ? <p className="m-parts__sub">{kit.description}</p> : null}
      <ul className="m-fit-kit__items">
        {kit.items.map((line) => (
          <li key={line.offer.id}>
            <span>
              {line.quantity > 1 ? line.quantity + ' × ' : ''}
              {line.offer.title}
            </span>
            <span className="m-fit-kit__line">{format.price(line.lineTotal)}</span>
          </li>
        ))}
      </ul>
      <p className="m-fit-kit__price">
        {kit.discount > 0 ? <s>{format.price(kit.listTotal)}</s> : null} <b>{format.price(kit.total)}</b>
      </p>
      {kit.discount > 0 ? <p className="m-fit-kit__save">{t('parts.fit.kit.save', { amount: format.price(kit.discount), pct: kit.discountPct })}</p> : null}
      {kit.stores > 1 ? <p className="m-parts__sub">{t('parts.fit.kit.stores', { count: kit.stores })}</p> : null}
      {monthly ? <p className="m-parts__sub">{t('parts.fit.kit.monthly', { amount: format.price(monthly) })}</p> : null}
      {inCart ? (
        <Link className="m-btn m-btn--secondary m-btn--pill" to="/accesorios/carrito">
          {t('parts.fit.kit.inCart')}
        </Link>
      ) : (
        <button type="button" className="m-btn m-btn--primary m-btn--pill" onClick={() => addKitToCart(kitCartEntries(kit))}>
          {t('parts.fit.kit.build')}
        </button>
      )}
    </section>
  );
}

/** «¿Cómo sabemos que calza?»: de dónde sale cada dato del vehículo. */
export function HowWeKnow({ profile }: { profile: FitProfile }) {
  const { t } = useTranslation();
  const rows: [string, string | null][] = [
    ['model', profile.sources.model],
    ['drivetrain', profile.sources.drivetrain],
    ['tire', profile.sources.tire],
    ['wheel', profile.sources.wheel],
    ['product', 'STORE'],
  ];
  return (
    <aside className="m-parts-box m-fit-know" aria-labelledby="fit-know">
      <h3 id="fit-know">{t('parts.fit.know.title')}</h3>
      <dl>
        {rows.map(([row, source]) => (
          <div key={row}>
            <dt>{t('parts.fit.know.row.' + row)}</dt>
            <dd className={source ? '' : 'm-fit-know__missing'}>{source ? t('parts.fit.know.source.' + source) : t('parts.fit.know.missing')}</dd>
          </div>
        ))}
      </dl>
      <p className="m-parts__sub">{t('parts.fit.know.guarantee')}</p>
    </aside>
  );
}

export function FitHowItWorks() {
  const { t } = useTranslation();
  return (
    <aside className="m-fit-how" aria-labelledby="fit-how">
      <h3 id="fit-how">{t('parts.fit.how.title')}</h3>
      <ol>
        <li>{t('parts.fit.how.step1')}</li>
        <li>{t('parts.fit.how.step2')}</li>
        <li>{t('parts.fit.how.step3')}</li>
        <li>{t('parts.fit.how.step4')}</li>
      </ol>
    </aside>
  );
}

/** Cuota estimada que suma un monto al crédito del carro (la tasa más baja publicada en colones, a 60 meses). */
export function extraMonthly(amount: number, rate: number | null, months: number): number | null {
  if (rate === null || amount <= 0) return null;
  return monthlyPayment(amount, rate, months);
}

/** La tasa anual más baja de los créditos activos en colones (null si no hay ninguno publicado). */
export function lowestCrcRate(products: { currency: string; annualRate: number; active: boolean }[] | undefined): number | null {
  const rates = (products ?? []).filter((product) => product.active && product.currency === 'CRC' && product.annualRate > 0).map((product) => product.annualRate);
  return rates.length ? Math.min(...rates) : null;
}
