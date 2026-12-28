import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { DEMO_SPONSORS, type Sponsor } from './sponsors';
import './sponsors.css';

function SponsorIcon({ sponsor }: { sponsor: Sponsor }) {
  const paths: Record<Sponsor['key'], string> = {
    workshop: 'M14.7 6.3a4 4 0 0 0-5.4 5.4L4 17l3 3 5.3-5.3a4 4 0 0 0 5.4-5.4l-2.5 2.5-2.4-.6-.6-2.4z',
    bank: 'M3 10l9-6 9 6M5 10v8M9.5 10v8M14.5 10v8M19 10v8M3 20h18',
    agency: 'M4 20V9l8-5 8 5v11M9 20v-6h6v6',
  };
  return (
    <span className="m-sponsor__icon" aria-hidden="true">
      <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
        <path d={paths[sponsor.key]} />
      </svg>
    </span>
  );
}

/** Tarjeta patrocinada, siempre rotulada «Patrocinado» (contenido de demostracion). */
export function SponsorCard({ sponsor, variant = 'grid' }: { sponsor: Sponsor; variant?: 'grid' | 'rail' }) {
  const { t } = useTranslation();
  const titleId = 'sponsor-' + variant + '-' + sponsor.key;
  return (
    <aside className={'m-sponsor m-sponsor--' + variant} aria-labelledby={titleId}>
      <p className="m-sponsor__badge">{t('sponsors.badge')}</p>
      <SponsorIcon sponsor={sponsor} />
      <h3 id={titleId} className="m-sponsor__title">
        {t('sponsors.' + sponsor.key + '.title')}
      </h3>
      <p className="m-sponsor__body">{t('sponsors.' + sponsor.key + '.body')}</p>
      <Link className="m-sponsor__cta" to={sponsor.to}>
        {t('sponsors.' + sponsor.key + '.cta')}
      </Link>
      <p className="m-sponsor__note">{t('sponsors.demoNote')}</p>
    </aside>
  );
}

/** Columna derecha de patrocinantes (solo ≥1680 px y sin carro abierto; lo decide quien la monta). */
export function SponsorRail({ sponsors = DEMO_SPONSORS }: { sponsors?: readonly Sponsor[] }) {
  const { t } = useTranslation();
  return (
    <section className="m-sponsor-rail" aria-label={t('sponsors.railLabel')}>
      {sponsors.map((sponsor) => (
        <SponsorCard key={sponsor.key} sponsor={sponsor} variant="rail" />
      ))}
    </section>
  );
}
