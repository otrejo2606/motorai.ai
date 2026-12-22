import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  RESTORATION_LEVELS,
  depositFor,
  restorationStep,
  type CollectionProfile,
  type HighEndListing,
  type ListingDetail,
} from '@motoria/api';
import { useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { FavoriteButton } from '../../components/FavoriteButton';
import { PhotoLightbox } from '../../components/PhotoLightbox';
import { ListingTiveSection } from '../../components/ListingTiveSection';
import { BookingPanel } from '../appointments/BookingPanel';
import { FinancingCard } from '../credit/FinancingCard';
import { ListingQuestions } from '../listing/ListingQuestions';
import { AdvisorButton } from './AdvisorDialog';
import { ClassicIllustration } from './ClassicIllustration';
import { VerifiedContact } from './HighEndPanel';
import { ReserveButton } from './ReserveDialog';
import { compactMillions, hasPublicPrice } from './highEndFormat';
import './highEnd.css';

/**
 * Ficha de un vehículo de colección (add-gama-alta-coleccion): la valoración por especialista reemplaza al precio justo
 * automático; originalidad, nivel de restauración, inspección de especialista, documentos verificados por Motoria y la
 * historia del dueño. «Reservar con depósito» cobra en la moneda del anuncio con el módulo de pagos.
 */
export function CollectionListingView({ listing, highEnd }: { listing: ListingDetail; highEnd: HighEndListing }) {
  const { t, i18n } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [viewerIndex, setViewerIndex] = useState<number | null>(null);
  const [storyOpen, setStoryOpen] = useState(false);
  const profile = highEnd.profile;
  const appraisal = highEnd.appraisal;
  const inspection = highEnd.inspection;
  const photos = listing.photos.filter((photo) => Boolean(photo.publicUrl));
  const name = listing.title || [listing.brand, listing.model, listing.modelYear].filter(Boolean).join(' ');
  const published = listing.status === 'PUBLISHED';
  const deposit = depositFor(highEnd.terms, listing.currency);
  const depositText = format.price(deposit.amount, deposit.currency);
  const level = profile?.restorationLevel ?? null;
  const sub = [
    level ? t('highEnd.detail.sub.restoration', { level: t('highEnd.restorationAdjective.' + level) }) : null,
    typeof profile?.ownersCount === 'number' ? t('highEnd.detail.sub.owners', { count: profile.ownersCount }) : null,
    listing.place?.cantonName ?? (listing.province ? t('province.' + listing.province) : null),
  ].filter(Boolean);
  const range = (amount: number, currency: string) =>
    compactMillions(amount, currency, i18n.language) ?? format.price(amount, currency);
  const reserved = Boolean(highEnd.reservedUntil);
  const illustration = listing.equipment?.bodyType === 'SEDAN' || listing.equipment?.bodyType === 'COUPE' ? 'sedan' : 'offroad';
  const thumbs: { key: string; href: string; label: string }[] = [
    { key: 'engine', href: '#originalidad', label: t('highEnd.detail.thumbs.engine') },
    { key: 'chassis', href: '#originalidad', label: t('highEnd.detail.thumbs.chassis') },
    { key: 'interior', href: '#inspeccion', label: t('highEnd.detail.thumbs.interior') },
    {
      key: 'restoration',
      href: '#originalidad',
      label: profile?.restorationYear
        ? t('highEnd.detail.thumbs.restoration', { year: profile.restorationYear })
        : t('highEnd.detail.restorationLevel'),
    },
    { key: 'documents', href: '#documentacion', label: t('highEnd.detail.thumbs.documents') },
  ];

  return (
    <article className="m-he-classic">
      <nav className="m-he-crumb" aria-label={t('highEnd.detail.breadcrumb')}>
        <Link to="/gama-alta">{t('highEnd.detail.breadcrumb')}</Link> ›{' '}
        <Link to="/gama-alta?seccion=coleccion" className="m-he-crumb__on">
          {t('highEnd.tabs.COLLECTION')}
        </Link>
        {listing.equipment?.bodyType ? <> › {t('specs.bodyType.' + listing.equipment.bodyType)}</> : null}
      </nav>

      <div className="m-he-classic__top">
        <div>
          <div className="m-he-classic__photo">
            {listing.modelYear ? (
              <span className="m-he-classic__label">
                {t('highEnd.card.collectionYear', { year: listing.modelYear })}
              </span>
            ) : null}
            {photos.length > 0 ? (
              <button type="button" className="m-he-classic__photo-btn" onClick={() => setViewerIndex(0)}>
                <img src={photos[0].publicUrl ?? ''} alt={name} />
              </button>
            ) : (
              <ClassicIllustration kind={illustration} className="m-he-classic__art" />
            )}
            <span className="m-he-classic__count">
              {photos.length > 0
                ? t('highEnd.detail.photos', { index: 1, total: photos.length })
                : t('highEnd.detail.noPhotos')}
            </span>
          </div>
          {photos.length > 1 ? (
            <ul className="m-he-classic__thumbs">
              {photos.slice(1, 6).map((photo, index) => (
                <li key={photo.mediaId ?? index}>
                  <button type="button" onClick={() => setViewerIndex(index + 1)}>
                    <img src={photo.publicUrl ?? ''} alt="" loading="lazy" />
                  </button>
                </li>
              ))}
            </ul>
          ) : (
            <ul className="m-he-classic__thumbs">
              {thumbs.map((thumb) => (
                <li key={thumb.key}>
                  <a href={thumb.href}>{thumb.label}</a>
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="m-he-classic__info">
          <p className="m-he-classic__eyebrow">{t('highEnd.detail.collectionEyebrow')}</p>
          <h1>{name}</h1>
          {sub.length ? <p className="m-he-classic__sub">{sub.join(' · ')}</p> : null}
          {listing.publicCode ? <p className="m-he-classic__code">{t('commercial.code', { code: listing.publicCode })}</p> : null}

          <section className="m-he-value" aria-labelledby="m-he-value-title">
            <p className="m-he-value__k" id="m-he-value-title">
              {appraisal ? t('highEnd.detail.appraisalTitle') : t('highEnd.detail.priceOnRequest')}
            </p>
            {appraisal ? (
              <>
                <p className="m-he-value__p">{format.price(appraisal.amount, appraisal.currency)}</p>
                <p className="m-he-value__chips">
                  <span className="m-he-value__range">
                    {t('highEnd.detail.appraisalRange', {
                      min: range(appraisal.rangeMin, appraisal.currency),
                      max: range(appraisal.rangeMax, appraisal.currency),
                    })}
                  </span>
                  <span className="m-he-value__date">
                    {t('highEnd.detail.appraisalDate', { date: format.date(appraisal.appraisedOn) })}
                  </span>
                </p>
                <p className="m-he-value__note">
                  {t('highEnd.detail.appraisalExplain', { partner: appraisal.partnerName })}
                </p>
                {hasPublicPrice(listing.price) ? (
                  <p className="m-he-value__asked">
                    {t('highEnd.detail.askedPrice', { price: format.price(listing.price, listing.currency) })}
                  </p>
                ) : null}
              </>
            ) : (
              <>
                <p className="m-he-value__p">
                  {hasPublicPrice(listing.price)
                    ? format.price(listing.price, listing.currency)
                    : t('highEnd.detail.priceOnRequest')}
                </p>
                <p className="m-he-value__note">{t('highEnd.detail.appraisalPending')}</p>
              </>
            )}
          </section>

          {reserved ? (
            <p className="m-he-classic__reserved" role="status">
              {highEnd.reservedByMe
                ? t('highEnd.detail.reservedByYou', { date: format.date(highEnd.reservedUntil) })
                : t('highEnd.detail.reservedUntil', { date: format.date(highEnd.reservedUntil) })}
            </p>
          ) : null}

          {highEnd.owner ? (
            <p>
              <Link className="m-he-cbtn m-he-cbtn--outline" to={'/my-listings/' + encodeURIComponent(listing.id) + '/gama-alta'}>
                {t('highEnd.detail.ownerEdit')}
              </Link>
            </p>
          ) : published ? (
            <>
              <div className="m-he-classic__btns">
                <ReserveButton
                  listingId={listing.id}
                  currency={listing.currency}
                  terms={highEnd.terms}
                  className="m-he-cbtn m-he-cbtn--gold"
                  disabled={reserved}
                />
                <AdvisorButton listingId={listing.id} kind="ADVISOR" className="m-he-cbtn m-he-cbtn--dark">
                  {t('highEnd.detail.talkAdvisor')}
                </AdvisorButton>
              </div>
              <div className="m-he-classic__btns">
                <a className="m-he-cbtn m-he-cbtn--outline" href="#agendar">
                  {t('highEnd.detail.schedule')}
                </a>
                <span className="m-he-classic__fav">
                  <FavoriteButton listingId={listing.id} name={name} />
                </span>
              </div>
              {highEnd.priceOnRequest ? (
                <div className="m-he-classic__btns">
                  <AdvisorButton listingId={listing.id} kind="PRICE" className="m-he-cbtn m-he-cbtn--outline">
                    {t('highEnd.detail.askPrice')}
                  </AdvisorButton>
                </div>
              ) : null}
              {highEnd.verifiedBuyersOnly && listing.sellerWhatsapp ? (
                <div className="m-he-classic__btns m-he-classic__btns--light">
                  <VerifiedContact listingId={listing.id} />
                </div>
              ) : null}
              <p className="m-he-classic__dep">{t('highEnd.detail.depositNote', { amount: depositText })}</p>
              {highEnd.verifiedBuyersOnly ? (
                <p className="m-he-classic__dep">
                  <strong>{t('highEnd.detail.verifiedOnly')}.</strong> {t('highEnd.detail.verifiedOnlyNote')}
                </p>
              ) : null}
            </>
          ) : null}
        </div>
      </div>

      <div className="m-he-classic__grid">
        <section className="m-he-box" id="originalidad" aria-labelledby="m-he-orig">
          <h2 id="m-he-orig">{t('highEnd.detail.originality')}</h2>
          <Originality profile={profile} />
        </section>
        <section className="m-he-box" id="inspeccion" aria-labelledby="m-he-insp">
          <h2 id="m-he-insp">{t('highEnd.detail.specialistInspection')}</h2>
          {inspection ? (
            <>
              <p className="m-he-box__meta">
                {t('highEnd.detail.extendedInspectionBy', {
                  points: inspection.pointsChecked,
                  partner: inspection.partnerName,
                  date: format.date(inspection.inspectedOn),
                })}
              </p>
              <ul className="m-he-checks">
                {inspection.items.map((item, index) => (
                  <li key={index} className={'m-he-checks__' + item.outcome.toLowerCase()}>
                    <span aria-hidden="true">{item.outcome === 'OK' ? '✓' : item.outcome === 'WARN' ? '!' : '✕'}</span>
                    <span>
                      {item.label}
                      {item.note ? <small> · {item.note}</small> : null}
                    </span>
                  </li>
                ))}
              </ul>
              {inspection.summary ? <p className="m-he-box__meta">{inspection.summary}</p> : null}
            </>
          ) : (
            <p className="m-he-box__meta">{t('highEnd.detail.specialistPending')}</p>
          )}
          {listing.modelYear && listing.modelYear < 1996 ? <p className="m-he-box__meta">{t('highEnd.detail.noObd')}</p> : null}
        </section>
        <section className="m-he-box" id="documentacion" aria-labelledby="m-he-docs">
          <h2 id="m-he-docs">{t('highEnd.detail.documentation')}</h2>
          {highEnd.documents.length === 0 ? <p className="m-he-box__meta">{t('highEnd.detail.noDocuments')}</p> : null}
          <ul className="m-he-docs">
            {highEnd.documents.map((document) => (
              <li key={document.id}>
                <span>{document.title}</span>
                <span className={'m-he-docs__' + document.status.toLowerCase()}>
                  {t('highEnd.detail.documentStatus.' + document.status)}
                </span>
              </li>
            ))}
            {profile?.ownerStory ? (
              <li>
                <span>{t('highEnd.detail.ownerStory')}</span>
                <button
                  type="button"
                  className="m-he-docs__read"
                  aria-expanded={storyOpen}
                  onClick={() => setStoryOpen((value) => !value)}
                >
                  {storyOpen ? t('highEnd.detail.hide') : t('highEnd.detail.read') + ' ›'}
                </button>
              </li>
            ) : null}
          </ul>
          {storyOpen && profile?.ownerStory ? <blockquote className="m-he-story">{profile.ownerStory}</blockquote> : null}
        </section>
      </div>

      {highEnd.terms.legalNote ? (
        <aside className="m-he-legal">
          <strong>{t('highEnd.detail.legalNote')}.</strong> {highEnd.terms.legalNote}
        </aside>
      ) : null}

      <div className="m-he-classic__more">
        <ListingTiveSection listingId={listing.id} />
        {published && !highEnd.owner ? (
          <div id="agendar">
            <BookingPanel listing={listing} />
          </div>
        ) : null}
        {published && hasPublicPrice(listing.price) ? <FinancingCard listingId={listing.id} /> : null}
        {published ? <ListingQuestions listingId={listing.id} published={published} /> : null}
      </div>

      <PhotoLightbox
        photos={photos.map((photo) => ({ src: photo.publicUrl ?? '', caption: t('photoProtocol.slots.' + photo.slot + '.label') }))}
        index={viewerIndex} name={name} onChange={setViewerIndex} onClose={() => setViewerIndex(null)} />
    </article>
  );
}

function Originality({ profile }: { profile: CollectionProfile | null }) {
  const { t } = useTranslation();
  if (!profile) return <p className="m-he-box__meta">{t('highEnd.detail.notDeclared')}</p>;
  const part = (description: string | null, original: boolean | null, matching?: boolean | null) => {
    const notes = [
      original === true ? t('highEnd.detail.original') : original === false ? t('highEnd.detail.notOriginal') : null,
      matching ? t('highEnd.detail.numbersMatching') : null,
    ].filter(Boolean);
    const text = [description, notes.length ? '(' + notes.join(', ') + ')' : null].filter(Boolean).join(' ');
    return text || t('highEnd.detail.notDeclared');
  };
  const paint =
    profile.factoryPaint === true
      ? t('highEnd.detail.factoryPaint') + (profile.paintColor ? ' (' + profile.paintColor + ')' : '')
      : profile.factoryPaint === false
        ? t('highEnd.detail.repainted') + (profile.paintColor ? ' (' + profile.paintColor + ')' : '')
        : profile.paintColor || t('highEnd.detail.notDeclared');
  const step = restorationStep(profile.restorationLevel);
  return (
    <>
      <dl className="m-he-kv">
        <div>
          <dt>{t('highEnd.detail.engine')}</dt>
          <dd>{part(profile.engineDescription, profile.engineOriginal, profile.numbersMatching)}</dd>
        </div>
        <div>
          <dt>{t('highEnd.detail.gearbox')}</dt>
          <dd>{part(profile.gearboxDescription, profile.gearboxOriginal)}</dd>
        </div>
        <div>
          <dt>{t('highEnd.detail.chassisVin')}</dt>
          <dd className={'m-he-kv__vin m-he-kv__vin--' + profile.chassisVinStatus.toLowerCase()}>
            {t('highEnd.detail.chassisVinStatus.' + profile.chassisVinStatus)}
          </dd>
        </div>
        <div>
          <dt>{t('highEnd.detail.paint')}</dt>
          <dd>{paint}</dd>
        </div>
      </dl>
      {profile.conditionSummary ? (
        <p className="m-he-box__meta">
          <strong>{t('highEnd.detail.condition')}:</strong> {profile.conditionSummary}
        </p>
      ) : null}
      <p className="m-he-meter__label" id="m-he-meter">
        {t('highEnd.detail.restorationLevel')}
      </p>
      <div
        className="m-he-meter"
        role="meter"
        aria-labelledby="m-he-meter"
        aria-valuemin={1}
        aria-valuemax={RESTORATION_LEVELS.length}
        aria-valuenow={step}
        aria-valuetext={t('highEnd.restoration.' + profile.restorationLevel)}
      >
        {RESTORATION_LEVELS.map((item, index) => (
          <i key={item} className={index < step ? 'on' : undefined} />
        ))}
      </div>
      <div className="m-he-meter__levels" aria-hidden="true">
        {RESTORATION_LEVELS.map((item) => (
          <span key={item} className={item === profile.restorationLevel ? 'on' : undefined}>
            {t('highEnd.restoration.' + item)}
          </span>
        ))}
      </div>
    </>
  );
}
