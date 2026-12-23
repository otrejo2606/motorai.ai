import { useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  DRIVETRAINS,
  FIT_SECTIONS,
  parseTireSize,
  tireSizeCode,
  useCatalogMakes,
  useCatalogModels,
  useForVehicle,
  usePartsContext,
  type Drivetrain,
  type FitVehicle,
  type ForVehicle,
} from '@motoria/api';
import { ComboboxField, ErrorAlert, Loading, SelectField, TextField } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { CartLink } from './CartLink';
import { FitHowItWorks, FitOfferCard, HowWeKnow, KitCard, VehicleCard, vehicleShortName } from './fitUi';
import { LegalNote } from './partsUi';
import './accesorios.css';

// «Accesorios para su carro» (add-accesorios-compatibles): elija un carro de Mi Garaje o escriba marca, modelo y año
// y vea lo que le calza por sección (4x4 y off-road, llantas, aros, iluminación, protección, interior…), el kit que
// arma Motoria y por qué sabemos que calza. Los aros que no calzan enseñan el patrón de pernos de su carro.

const PAGE_SIZE = 8;

/** El vehículo de la dirección: ?carro= (Mi Garaje), ?anuncio= (anuncio publicado) o ?marca=&modelo=&anio=. */
export function vehicleFromParams(params: URLSearchParams): FitVehicle | null {
  const drivetrain = (DRIVETRAINS as readonly string[]).includes(params.get('traccion') ?? '') ? (params.get('traccion') as Drivetrain) : null;
  const car = params.get('carro');
  if (car) return { kind: 'garage', carId: car, drivetrain };
  const listing = params.get('anuncio');
  if (listing) return { kind: 'listing', listingId: listing };
  const make = params.get('marca');
  if (!make) return null;
  const year = Number(params.get('anio'));
  const size = parseTireSize(params.get('medida'));
  return {
    kind: 'manual',
    make,
    model: params.get('modelo'),
    year: Number.isInteger(year) && year > 1900 ? year : null,
    drivetrain,
    tireSize: size ? tireSizeCode(size) : null,
  };
}

function ManualPicker({ onPick }: { onPick: (values: Record<string, string>) => void }) {
  const { t } = useTranslation();
  const makes = useCatalogMakes();
  const [make, setMake] = useState('');
  const models = useCatalogModels(make || null);
  const [model, setModel] = useState('');
  const [year, setYear] = useState('');
  const [drivetrain, setDrivetrain] = useState('');
  const [size, setSize] = useState('');
  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (!make) return;
    onPick({ marca: make, modelo: model, anio: year, traccion: drivetrain, medida: size.trim() });
  };
  return (
    <form className="m-parts-box m-fit-pick" onSubmit={submit} aria-label={t('parts.fit.pick.manual')}>
      <h3>{t('parts.fit.pick.manual')}</h3>
      <div className="m-parts-form__row">
        <ComboboxField
          label={t('parts.fit.pick.make')}
          value={make}
          placeholder={t('combobox.placeholder')}
          options={(makes.data ?? []).map((one) => ({ value: one.code, label: one.name }))}
          onChange={(event) => {
            setMake(event.target.value);
            setModel('');
          }}
        />
        <ComboboxField
          label={t('parts.fit.pick.model')}
          value={model}
          placeholder={t('combobox.placeholder')}
          options={(models.data ?? []).map((one) => ({ value: one.code, label: one.name }))}
          disabled={!make}
          disabledHint={t('combobox.makeFirst')}
          onChange={(event) => setModel(event.target.value)}
        />
        <TextField label={t('parts.fit.pick.year')} inputMode="numeric" maxLength={4} value={year} onChange={(event) => setYear(event.target.value.replace(/\D/g, ''))} />
        <SelectField
          label={t('parts.fit.pick.drivetrain')}
          value={drivetrain}
          placeholder={t('parts.fit.pick.dontKnow')}
          options={DRIVETRAINS.map((value) => ({ value, label: t('specs.drivetrain.' + value) }))}
          onChange={(event) => setDrivetrain(event.target.value)}
        />
        <TextField label={t('parts.fit.pick.tireSize')} hint={t('parts.fit.pick.tireSizeHint')} maxLength={20} value={size} onChange={(event) => setSize(event.target.value)} />
      </div>
      <button type="submit" className="m-btn m-btn--primary m-btn--pill" disabled={!make}>
        {t('parts.fit.pick.see')}
      </button>
    </form>
  );
}

function Results({ data, vehicle, section, page, onSection, onPage }: {
  data: ForVehicle;
  vehicle: FitVehicle;
  section: string | null;
  page: number;
  onSection: (section: string | null) => void;
  onPage: (page: number) => void;
}) {
  const { t } = useTranslation();
  const one = useForVehicle(section ? vehicle : null, section, page, PAGE_SIZE);
  const profile = data.profile;
  const tabs = FIT_SECTIONS.flatMap((code) => {
    const found = data.sections.find((item) => item.code === code);
    return found ? [found] : [];
  });
  const shown = section ? one.data?.sections.filter((item) => item.code === section) ?? [] : tabs;
  // «Ver aros 6×139,7»: la pestaña de aros solo lista los que calzan con el patrón de su carro.
  const showPattern = () => {
    onSection('aros');
    if (typeof window !== 'undefined' && typeof window.scrollTo === 'function') window.scrollTo({ top: 0, behavior: 'smooth' });
  };
  return (
    <div className="m-fit-layout">
      <div className="m-fit-main">
        <nav className="m-fit-tabs" aria-label={t('parts.fit.tabsLabel')}>
          <button type="button" className={'m-fit-tab' + (section === null ? ' m-fit-tab--on' : '')} aria-pressed={section === null} onClick={() => onSection(null)}>
            {t('parts.fit.tabAll')} <span>{data.total}</span>
          </button>
          {tabs.map((tab) => (
            <button
              key={tab.code}
              type="button"
              className={'m-fit-tab' + (section === tab.code ? ' m-fit-tab--on' : '')}
              aria-pressed={section === tab.code}
              onClick={() => onSection(tab.code)}
            >
              {t('parts.fit.section.' + tab.code)} <span>{tab.count}</span>
            </button>
          ))}
        </nav>
        {section && one.isLoading ? <Loading /> : null}
        {section && one.error ? <ErrorAlert error={one.error} /> : null}
        {tabs.length === 0 ? <p className="m-parts__sub">{t('parts.fit.empty', { car: vehicleShortName(profile) })}</p> : null}
        {shown.map((item) => (
          <section key={item.code} className="m-fit-section" aria-labelledby={'fit-' + item.code}>
            <header className="m-fit-section__head">
              <h2 id={'fit-' + item.code} className="m-parts__h2">
                {t('parts.fit.section.' + item.code)}
              </h2>
              <span className="m-parts__sub">{t('parts.fit.sectionCount', { count: item.count })}</span>
              {section === null && item.total > item.items.length ? (
                <button type="button" className="m-btn m-btn--link" onClick={() => onSection(item.code)}>
                  {t('parts.fit.seeAll', { count: item.total })}
                </button>
              ) : null}
            </header>
            <div className="m-parts-grid m-parts-grid--4">
              {item.items.map((fit) => (
                <FitOfferCard key={fit.offer.id} item={fit} profile={profile} />
              ))}
              {item.noFit.map((fit) => (
                <FitOfferCard key={fit.offer.id} item={fit} profile={profile} onShowPattern={showPattern} />
              ))}
            </div>
            {section !== null && item.total > item.size ? (
              <div className="m-fit-pages">
                <button type="button" className="m-btn m-btn--secondary m-btn--pill" disabled={page === 0} onClick={() => onPage(page - 1)}>
                  {t('parts.fit.prev')}
                </button>
                <span>{t('parts.fit.pageOf', { page: page + 1, pages: Math.ceil(item.total / item.size) })}</span>
                <button
                  type="button"
                  className="m-btn m-btn--secondary m-btn--pill"
                  disabled={(page + 1) * item.size >= item.total}
                  onClick={() => onPage(page + 1)}
                >
                  {t('parts.fit.next')}
                </button>
              </div>
            ) : null}
          </section>
        ))}
      </div>
      <div className="m-fit-side">
        <HowWeKnow profile={profile} />
        <FitHowItWorks />
      </div>
    </div>
  );
}

export function ForVehiclePage() {
  const { t } = useTranslation();
  const auth = useAuth();
  const [params, setParams] = useSearchParams();
  const vehicle = vehicleFromParams(params);
  const section = params.get('seccion');
  const page = Math.max(0, Number(params.get('pagina')) || 0);
  const context = usePartsContext(null, auth.isAuthenticated);
  const result = useForVehicle(vehicle, null, 0, PAGE_SIZE);
  const cars = context.data?.cars ?? [];
  usePageMeta({ title: t('parts.fit.title') + ' · Motoria', description: t('parts.fit.subtitle') });

  const pick = (values: Record<string, string>) => {
    const next = new URLSearchParams();
    for (const [key, value] of Object.entries(values)) if (value) next.set(key, value);
    setParams(next);
  };
  const update = (change: Record<string, string | null>) => {
    const next = new URLSearchParams(params);
    for (const [key, value] of Object.entries(change)) {
      if (value === null) next.delete(key);
      else next.set(key, value);
    }
    setParams(next);
  };

  return (
    <div className="m-parts m-fit">
      <header className="m-parts__head">
        <div>
          <p className="m-parts-eyebrow">
            <Link to="/accesorios">{t('parts.nav')}</Link>
          </p>
          <h1>{t('parts.fit.title')}</h1>
          <p className="m-parts__sub">{t('parts.fit.subtitle')}</p>
        </div>
        <CartLink />
      </header>

      <section className="m-fit-picker" aria-label={t('parts.fit.pick.title')}>
        {auth.isAuthenticated && cars.length > 0 ? (
          <div className="m-parts-box m-fit-pick">
            <h3>{t('parts.fit.pick.garage')}</h3>
            <div className="m-fit-pick__cars">
              {cars.map((car) => (
                <button
                  key={car.id}
                  type="button"
                  className={'m-fit-pick__car' + (vehicle?.kind === 'garage' && vehicle.carId === car.id ? ' m-fit-pick__car--on' : '')}
                  aria-pressed={vehicle?.kind === 'garage' && vehicle.carId === car.id}
                  onClick={() => pick({ carro: car.id })}
                >
                  {car.title}
                </button>
              ))}
            </div>
          </div>
        ) : !auth.isAuthenticated ? (
          <p className="m-parts__sub">{t('parts.fit.pick.signIn')}</p>
        ) : (
          <p className="m-parts__sub">
            <Link to="/mi-garaje">{t('parts.addCarToGarage')}</Link>
          </p>
        )}
        {vehicle ? (
          <details className="m-fit-pick__more">
            <summary>{t('parts.fit.pick.manualToggle')}</summary>
            <ManualPicker onPick={pick} />
          </details>
        ) : (
          <ManualPicker onPick={pick} />
        )}
      </section>

      {!vehicle ? <p className="m-parts__sub">{t('parts.fit.pick.prompt')}</p> : null}
      {vehicle && result.isLoading ? <Loading /> : null}
      {vehicle && result.error ? <ErrorAlert error={result.error} /> : null}
      {vehicle && result.data ? (
        <>
          <div className="m-fit-top">
            <VehicleCard profile={result.data.profile} total={result.data.total}>
              {vehicle.kind === 'garage' && !result.data.profile.drivetrain ? (
                <SelectField
                  label={t('parts.fit.pick.drivetrainOwn')}
                  value=""
                  placeholder={t('parts.fit.pick.dontKnow')}
                  options={DRIVETRAINS.map((value) => ({ value, label: t('specs.drivetrain.' + value) }))}
                  onChange={(event) => update({ traccion: event.target.value || null })}
                />
              ) : null}
            </VehicleCard>
            {result.data.kits[0] ? <KitCard kit={result.data.kits[0]} profile={result.data.profile} /> : null}
          </div>
          {result.data.kits.slice(1).map((kit) => (
            <KitCard key={kit.id} kit={kit} profile={result.data!.profile} />
          ))}
          <Results
            data={result.data}
            vehicle={vehicle}
            section={section && (FIT_SECTIONS as readonly string[]).includes(section) ? section : null}
            page={page}
            onSection={(code) => update({ seccion: code, pagina: null })}
            onPage={(next) => update({ pagina: next > 0 ? String(next) : null })}
          />
        </>
      ) : null}
      <LegalNote />
    </div>
  );
}
