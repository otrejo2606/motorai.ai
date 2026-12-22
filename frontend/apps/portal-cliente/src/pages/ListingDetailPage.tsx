import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { shareTitle, sortPhotosForGallery, useHighEndListing, useListing, useReportVerifyClick } from '@motoria/api';
import {
  Alert,
  AttributeList,
  Badge,
  Card,
  CertificationBadge,
  DeclaredStatusBadges,
  EquipmentByCategory,
  EquipmentHighlights,
  ErrorAlert,
  Loading,
  PageTitle,
  PublicationStatusCard,
  TechnicalSheet,
  TrustBadge,
  useBlockedReason,
  useBreadcrumbs,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';
import { FeaturedBadge } from '../components/ListingCard';
import { PhotoLightbox } from '../components/PhotoLightbox';
import { ShareButtons } from '../components/ShareButtons';
import { ContactButtons } from '../components/ContactButtons';
import { FavoriteButton } from '../components/FavoriteButton';
import { ListingSealModules } from '../components/ListingSealModules';
import { ListingTiveSection } from '../components/ListingTiveSection';
import { MobileListingActions, ResultsNav } from '../components/ResultsNav';
import { PriceDropBadge } from '../components/PriceDrop';
import { ExchangeRateNote } from '../components/ExchangeRateNote';
import { BookingPanel } from './appointments/BookingPanel';
import { ComparablesPanel } from './pricing/ComparablesPanel';
import { CompareToggle, CompareTray } from './pricing/CompareToggle';
import { FairPricePanel } from './pricing/FairPricePanel';
import { BluebookListingLink } from './bluebook/BluebookListingLink';
import { HealthyMileageChip } from './report/HealthyMileage';
import { FinancingCard } from './credit/FinancingCard';
import { ListingAccessories } from './accesorios/ListingAccessories';
import { ListingServices } from './servicios/ListingServices';
import { CoveragePanel } from './coverage/CoveragePanel';
import { ListingWarrantyBadge } from './coverage/ListingWarrantyBadge';
import { metaDescription, usePageMeta } from '../seo';
import { ListingQuestions } from './listing/ListingQuestions';
import { CollectionListingView } from './highend/CollectionListingView';
import { HighEndPanel } from './highend/HighEndPanel';
import { useDistanceKm } from '../components/location/DistanceLabel';
import { RESTORE_SCROLL_STATE, searchBackHref } from './search/searchReturn';
import { listingCrumbs } from './listing/listingCrumbs';

/** Fotos a la vista en la galería de la ficha: la principal y cuatro miniaturas. */
const GALLERY_VISIBLE = 5;

export function ListingDetailPage() {
  const { id } = useParams();
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const blockedReason = useBlockedReason();
  const listing = useListing(id);
  // add-gama-alta-coleccion: opciones de gama alta y ficha propia para los vehículos de colección.
  const highEndQuery = useHighEndListing(id);
  const highEnd = highEndQuery.data;
  const reportVerifyClick = useReportVerifyClick();
  // add-ubicacion-cercania: «a ~N km de usted» entre el punto aproximado del cantón del anuncio y el del comprador.
  const distanceKm = useDistanceKm(listing.data?.place);
  const [viewerIndex, setViewerIndex] = useState<number | null>(null);
  // «Volver a la búsqueda» lleva a la ultima busqueda de esta pestaña (filtros y pagina) y recupera el desplazamiento.
  const backToSearch = (
    <Link to={searchBackHref()} state={RESTORE_SCROLL_STATE}>
      {t('listing.backToSearch')}
    </Link>
  );
  const seoData = listing.data;
  const seoName = seoData
    ? seoData.title || [seoData.brand, seoData.model, seoData.modelYear].filter(Boolean).join(' ')
    : '';
  usePageMeta(
    seoData
      ? {
          title: t('seo.listingTitle', { name: seoName, price: format.price(seoData.price, seoData.currency) }),
          description: metaDescription(
            [
              format.price(seoData.price, seoData.currency),
              seoData.modelYear,
              seoData.mileage !== null ? t('listing.mileageValue', { value: format.number(seoData.mileage) }) : null,
              seoData.province ? t('province.' + seoData.province) : null,
              seoData.description,
            ]
              .filter(Boolean)
              .join(' · '),
          ),
          canonicalPath: '/listings/' + seoData.id,
          noindex: seoData.status !== 'PUBLISHED',
        }
      : null,
  );

  // Migas: «Inicio › Comprar › Buscar › Toyota Corolla 2019» (o la ruta de la colección) cuando el anuncio cargó.
  useBreadcrumbs(
    seoData && !highEndQuery.isLoading ? listingCrumbs(t, seoName || t('listing.untitled'), Boolean(highEnd?.collection)) : null,
  );

  if (listing.isLoading || highEndQuery.isLoading) return <Loading />;
  if (listing.error || !listing.data) {
    return (
      <>
        <ErrorAlert error={listing.error} />
        {backToSearch}
      </>
    );
  }

  const data = listing.data;
  if (highEnd?.collection) return <CollectionListingView listing={data} highEnd={highEnd} />;
  // Precio a consultar: el backend no publica el precio (null).
  const priceText =
    data.price == null ? t('highEnd.detail.priceOnRequest') : format.price(data.price, data.currency);
  const vehicle = data.vehicle;
  const attributes = vehicle?.attributes ?? [];
  const verified = attributes.filter((attribute) => attribute.verified);
  const declaredAttributes = attributes.filter((attribute) => !attribute.verified);
  // Puede faltar si el backend todavia no tiene V11 (despliegue escalonado); entonces no se muestran las secciones.
  const equipment = data.equipment ?? null;
  // La portada es el frente del vehículo, no la primera toma por orden alfabético (el tablero).
  const photos = sortPhotosForGallery(data.photos.filter((photo) => Boolean(photo.publicUrl)));
  const name = data.title || [data.brand, data.model, data.modelYear].filter(Boolean).join(' ') || t('listing.untitled');
  // Linea de metadatos del encabezado (design D24): carroceria, transmision, combustible, ubicacion y kilometraje con
  // el separador de miles del idioma (useFormat usa Intl.NumberFormat: «45 000 km» en es-CR, «45,000 km» en en-US).
  const meta = [
    equipment?.bodyType ? t('specs.bodyType.' + equipment.bodyType) : null,
    data.transmission ? t('transmission.' + data.transmission) : null,
    data.fuel ? t('fuel.' + data.fuel) : null,
    data.place
      ? (data.place.districtName ? data.place.districtName + ', ' : '') +
        data.place.cantonName +
        (data.province ? ', ' + t('province.' + data.province) : '')
      : data.province
        ? t('province.' + data.province)
        : null,
    data.mileage !== null ? t('listing.mileageValue', { value: format.number(data.mileage) }) : null,
  ].filter((item): item is string => Boolean(item));

  const published = data.status === 'PUBLISHED';
  return (
    <article className={published ? 'm-listing-with-actionbar' : undefined}>
      {/* Desde una busqueda: «← N resultados» y «‹ Anterior · k de N · Siguiente ›»; si no, el enlace de siempre. */}
      <ResultsNav listingId={data.id} />
      <PageTitle subtitle={<strong className="m-listing-price">{priceText}</strong>}>{name}</PageTitle>
      {/* add-tipo-cambio-bccr: equivalente en la otra moneda con la tasa diaria y su fluctuación a 30 días. */}
      <ExchangeRateNote price={data.price} currency={data.currency} />
      {distanceKm !== null ? (
        <p className="m-listing-distance">
          <span className="m-distance">
            <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" aria-hidden="true">
              <path d="M12 21s-7-6.2-7-11a7 7 0 0114 0c0 4.8-7 11-7 11z" />
              <circle cx="12" cy="10" r="2.5" />
            </svg>
            {distanceKm < 1 ? t('location.distanceFromYouUnder1') : t('location.distanceFromYou', { km: distanceKm })}
          </span>
        </p>
      ) : null}
      {data.publicCode ? (
        <p className="m-listing-code">
          {t('commercial.code', { code: data.publicCode })}
        </p>
      ) : null}
      {data.featuredUntil ? (
        <p>
          <FeaturedBadge className="m-featured-badge" />
        </p>
      ) : null}
      {data.status === 'PUBLISHED' ? (
        <p>
          <PriceDropBadge listing={data} />
        </p>
      ) : null}
      {data.status === 'PUBLISHED' ? <ListingWarrantyBadge listingId={data.id} /> : null}
      {photos.length > 0 ? (
        <section className="m-listing-gallery" aria-label={t('listing.photos')}>
          {/* Principal + máximo 4 miniaturas; el resto se ve en el visor («Ver las N fotos»). */}
          {photos.slice(0, GALLERY_VISIBLE).map((photo, index) => {
            const label = t('photoProtocol.slots.' + photo.slot + '.label');
            const hidden = index === GALLERY_VISIBLE - 1 ? photos.length - GALLERY_VISIBLE : 0;
            return (
              <figure key={photo.slot} className={index === 0 ? 'm-listing-gallery__main' : 'm-listing-gallery__item'}>
                <button
                  type="button"
                  className="m-listing-gallery__open"
                  aria-haspopup="dialog"
                  aria-label={t('listing.gallery.open', { index: index + 1, total: photos.length, label })}
                  onClick={() => setViewerIndex(index)}
                >
                  <img className="m-photo" src={photo.publicUrl ?? ''} alt="" loading={index === 0 ? 'eager' : 'lazy'} />
                  {hidden > 0 ? (
                    <span className="m-listing-gallery__more" aria-hidden="true">
                      +{hidden}
                    </span>
                  ) : null}
                </button>
                <figcaption aria-hidden="true">{label}</figcaption>
              </figure>
            );
          })}
          {photos.length > 1 ? (
            <button type="button" className="m-listing-gallery__all" aria-haspopup="dialog" onClick={() => setViewerIndex(0)}>
              {t('listing.gallery.viewAll', { count: photos.length })}
            </button>
          ) : null}
        </section>
      ) : null}
      <PhotoLightbox
        photos={photos.map((photo) => ({
          src: photo.publicUrl ?? '',
          caption: t('photoProtocol.slots.' + photo.slot + '.label'),
        }))}
        index={viewerIndex}
        name={name}
        onChange={setViewerIndex}
        onClose={() => setViewerIndex(null)}
      />
      {meta.length > 0 ? (
        <ul className="m-listing-meta" aria-label={t('listing.summaryLabel')}>
          {meta.map((item) => (
            <li key={item}>{item}</li>
          ))}
        </ul>
      ) : null}
      {data.negotiable ||
      data.acceptsTradeIn === true ||
      typeof data.plateLastDigit === 'number' ||
      data.includesNotarialTransfer ? (
        <ul className="m-listing-badges" aria-label={t('listing.saleTermsLabel')}>
          {data.includesNotarialTransfer ? (
            <li>
              <Badge tone="success">{t('listing.notarialTransferBadge')}</Badge>
            </li>
          ) : null}
          {data.negotiable ? (
            <li>
              <Badge tone="info">{t('listing.negotiableBadge')}</Badge>
            </li>
          ) : null}
          {data.acceptsTradeIn === true ? (
            <li>
              <Badge tone="info">{t('listing.tradeInBadge')}</Badge>
            </li>
          ) : null}
          {typeof data.plateLastDigit === 'number' ? (
            <li>
              <Badge tone="neutral">{t('listing.plateEndsIn', { digit: data.plateLastDigit })}</Badge>
            </li>
          ) : null}
        </ul>
      ) : null}
      {data.status !== 'PUBLISHED' ? (
        <Alert tone="info" title={t('listing.notPublished', { status: t('listingStatus.' + data.status) })} />
      ) : null}
      {data.publication ? <PublicationStatusCard publication={data.publication} /> : null}
      {data.includesNotarialTransfer && data.transferCostPayer ? (
        <p className="m-appt-transfer-note">
          {t('listing.notarialTransferPayer', { payer: t('transfers.payer.' + data.transferCostPayer) })}{' '}
          {t('listing.notarialTransferNote')}
        </p>
      ) : null}
      {data.status === 'PUBLISHED' ? (
        <p>
          <CompareToggle listingId={data.id} name={name} /> <FavoriteButton listingId={data.id} name={name} />
        </p>
      ) : null}
      {data.status === 'PUBLISHED' ? (
        <ContactButtons
          listingId={data.id}
          name={name}
          code={data.publicCode}
          sellerWhatsapp={Boolean(data.sellerWhatsapp) && !highEnd?.verifiedBuyersOnly}
          motoriaWhatsapp={appConfig.whatsappNumber}
          onVerify={() => reportVerifyClick(data.id)}
        />
      ) : null}
      {highEnd?.highEnd ? <HighEndPanel listing={data} highEnd={highEnd} /> : null}
      {data.status === 'PUBLISHED' ? (
        <ShareButtons listingId={data.id} title={shareTitle(name, priceText, data.publicCode)} />
      ) : null}
      {data.status === 'PUBLISHED' ? (
        <div id="agendar">
          <BookingPanel listing={data} />
        </div>
      ) : null}
      {data.status === 'PUBLISHED' ? <FairPricePanel listingId={data.id} price={data.price} /> : null}
      {data.status === 'PUBLISHED' ? <BluebookListingLink brand={data.brand} model={data.model} modelYear={data.modelYear} /> : null}
      {data.status === 'PUBLISHED' ? (
        <Card title={t('vehicleReport.title')}>
          <p>{t('vehicleReport.link.listingHint')}</p>
          <p>
            <Link className="m-btn m-btn--secondary" to={'/informe-motoria/anuncio/' + encodeURIComponent(data.id)}>
              {t('vehicleReport.link.listing')}
            </Link>
          </p>
        </Card>
      ) : null}
      {data.status === 'PUBLISHED' ? <FinancingCard listingId={data.id} /> : null}
      {data.status === 'PUBLISHED' ? <ListingAccessories listingId={data.id} /> : null}
      {data.status === 'PUBLISHED' ? <ListingServices listingId={data.id} /> : null}
      {data.status === 'PUBLISHED' ? <CoveragePanel origin="LISTING" listingId={data.id} category={data.category} /> : null}

      <Card title={t('listing.trustTitle')}>
        <p>
          <TrustBadge level={data.trustLevel} />
        </p>
        {data.trustLevel === 'REGISTRY_VERIFIED' && vehicle?.registryCheckedAt ? (
          <p>{t('listing.registryCheckedAt', { date: format.date(vehicle.registryCheckedAt) })}</p>
        ) : null}
        <p>{t('listing.trust.' + data.trustLevel)}</p>
        <h3>{t('listing.certificationTitle')}</h3>
        {data.certification ? (
          <>
            <p>
              <CertificationBadge level={data.certification.level} />{' '}
              {t('listing.certifiedUntil', { date: format.date(data.certification.validUntil) })}
            </p>
            <p>{t('listing.certificationExplain.' + data.certification.level)}</p>
            {data.certification.inspectionId ? (
              <p>
                <Link to={'/inspections/' + encodeURIComponent(data.certification.inspectionId) + '/report'}>
                  {t('listing.viewReport')}
                </Link>
              </p>
            ) : null}
          </>
        ) : (
          <p>{t('listing.noCertification')}</p>
        )}
        {data.trustSeal ? (
          <>
            <h3>{t('trustSeal.title')}</h3>
            <ListingSealModules seal={data.trustSeal} inspectionId={data.certification?.inspectionId ?? null} />
          </>
        ) : null}
        {vehicle?.transferBlocked ? (
          <Alert tone="warning" title={t('listing.transferBlocked')}>
            <p>{blockedReason(vehicle.transferBlockedReason)}</p>
          </Alert>
        ) : null}
      </Card>

      <ListingTiveSection listingId={data.id} />

      {equipment ? (
        <>
          <DeclaredStatusBadges equipment={equipment} />
          <EquipmentHighlights equipment={equipment} />
        </>
      ) : null}


      <div className="m-grid">
        <Card title={t('listing.verifiedTitle')}>
          <p>
            <Badge tone="success">{t('attributeSource.REGISTRY_DOCUMENT')}</Badge>
          </p>
          <AttributeList attributes={verified} hideOwner />
        </Card>

        <Card title={t('listing.declaredTitle')}>
          <p>
            <Badge tone="neutral">{t('attributeSource.SELLER_DECLARED')}</Badge>
          </p>
          <dl className="m-dl">
            {data.mileage !== null ? (
              <div className="m-dl__row">
                <dt>{t('listing.mileage')}</dt>
                <dd>
                  {t('listing.mileageValue', { value: format.number(data.mileage) })}
                  {data.status === 'PUBLISHED' ? <HealthyMileageChip listingId={data.id} /> : null}
                </dd>
              </div>
            ) : null}
            {data.province ? (
              <div className="m-dl__row">
                <dt>{t('listing.province')}</dt>
                <dd>{t('province.' + data.province)}</dd>
              </div>
            ) : null}
            {data.transmission ? (
              <div className="m-dl__row">
                <dt>{t('listing.transmission')}</dt>
                <dd>{t('transmission.' + data.transmission)}</dd>
              </div>
            ) : null}
            {data.fuel ? (
              <div className="m-dl__row">
                <dt>{t('listing.fuel')}</dt>
                <dd>{t('fuel.' + data.fuel)}</dd>
              </div>
            ) : null}
            <div className="m-dl__row">
              <dt>{t('listing.negotiable')}</dt>
              <dd>{data.negotiable ? t('common.yes') : t('common.no')}</dd>
            </div>
            {typeof data.acceptsTradeIn === 'boolean' ? (
              <div className="m-dl__row">
                <dt>{t('fields.acceptsTradeIn')}</dt>
                <dd>{data.acceptsTradeIn ? t('common.yes') : t('common.no')}</dd>
              </div>
            ) : null}
            {data.sellerKind === 'DEALER' ? (
              <div className="m-dl__row">
                <dt>{t('fields.sellerKind')}</dt>
                <dd>
                  {t('sellerKind.DEALER')} · {t('vehicleStock.' + (data.stock ?? 'USED'))}
                </dd>
              </div>
            ) : null}
            {data.condition ? (
              <div className="m-dl__row">
                <dt>{t('fields.condition')}</dt>
                <dd>
                  {t('condition.' + data.condition)}{' '}
                  <span className="m-text-muted">({t('declaredStatus.declaredBySeller')})</span>
                </dd>
              </div>
            ) : null}
            {typeof data.plateLastDigit === 'number' ? (
              <div className="m-dl__row">
                <dt>{t('fields.plateLastDigit')}</dt>
                <dd>{t('listing.plateEndsIn', { digit: data.plateLastDigit })}</dd>
              </div>
            ) : null}
          </dl>
          {declaredAttributes.length > 0 ? <AttributeList attributes={declaredAttributes} hideOwner /> : null}
          {data.maintenanceHistory ? (
            <>
              <h3>{t('listing.maintenanceHistory')}</h3>
              <p className="m-pre">{data.maintenanceHistory}</p>
            </>
          ) : null}
        </Card>
      </div>

      {equipment ? (
        <>
          <TechnicalSheet
            equipment={equipment}
            fuel={data.fuel}
            transmission={data.transmission}
            mileage={data.mileage}
          />
          <EquipmentByCategory equipment={equipment} />
        </>
      ) : null}

      {data.description ? (
        <Card title={t('listing.description')}>
          <p className="m-pre">{data.description}</p>
        </Card>
      ) : null}

      {published ? <ListingQuestions listingId={data.id} published={published} /> : null}
      {data.status === 'PUBLISHED' ? <ComparablesPanel listingId={data.id} /> : null}
      <CompareTray />
      {published ? <MobileListingActions listingId={data.id} sellerWhatsapp={Boolean(data.sellerWhatsapp)} /> : null}
    </article>
  );
}
