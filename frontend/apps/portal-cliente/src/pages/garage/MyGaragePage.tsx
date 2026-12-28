import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  garageCarTitle,
  garageCoverageVehicle,
  garageInsuranceState,
  garageSellHref,
  garageVerifyHref,
  isoDatePlusDays,
  safeGarageReportLink,
  useChangeGarageConsent,
  useClearGarageInsurance,
  useDeleteGarage,
  useDeleteGarageCar,
  useMyGarage,
  useRemoveGarageReport,
  useSaveGarageInsurance,
  type Garage,
  type GarageCar,
  type GarageConsent,
  type GarageInsuranceState,
  type GarageReport,
} from '@motoria/api';
import { Alert, Badge, Button, CheckboxField, ErrorAlert, Loading, PageTitle, TextField, useFormat } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { InsuranceContactButton } from '../coverage/InsuranceContactDialog';
import { GarageQuotes } from '../coverage/MyInsuranceQuotes';
import { GarageCarDialog } from './GarageCarDialog';
import './garage.css';

// «Mi Garaje» (add-mi-garaje, Plan maestro: primeros 90 dias). Movil primero: una columna de tarjetas por carro con el
// seguro, los informes fechados y las acciones rapidas. Un seguro declarado nunca se muestra como «vigente».

const STATE_TONE: Record<GarageInsuranceState, 'success' | 'warning' | 'error' | 'info' | 'neutral'> = {
  NONE: 'neutral',
  DECLARED: 'info',
  DUE_SOON: 'warning',
  VERIFIED: 'success',
  EXPIRED: 'error',
};

export function MyGaragePage() {
  const { t } = useTranslation();
  usePageMeta({ title: t('garage.title'), noindex: true });
  const garage = useMyGarage();
  const [params] = useSearchParams();
  const [editing, setEditing] = useState<GarageCar | 'new' | null>(null);
  const cars = garage.data?.cars ?? [];
  const full = garage.data ? cars.length >= garage.data.maxCars : false;
  return (
    <div className="m-garage">
      <PageTitle subtitle={t('garage.subtitle')}>{t('garage.title')}</PageTitle>
      <ErrorAlert error={garage.error} />
      {garage.isLoading ? <Loading /> : null}
      {garage.data && cars.length === 0 ? <EmptyGarage onRegister={() => setEditing('new')} /> : null}
      {cars.length > 0 ? (
        <>
          <ul className="m-garage__cars">
            {cars.map((car) => (
              <li key={car.id}>
                <CarCard car={car} garage={garage.data as Garage} onEdit={() => setEditing(car)} />
              </li>
            ))}
          </ul>
          <p className="m-garage__more">
            <Button variant="secondary" disabled={full} onClick={() => setEditing('new')}>
              {t('garage.addAnother')}
            </Button>
            {full ? <span className="m-field__hint">{t('garage.limit', { count: garage.data?.maxCars })}</span> : null}
          </p>
        </>
      ) : null}
      {garage.data ? <ConsentCard consent={garage.data.consent} days={garage.data.reminderDaysBefore} /> : null}
      {garage.data ? <PrivacyCard hasData={cars.length > 0 || garage.data.consent.granted} /> : null}
      {editing ? (
        <GarageCarDialog
          car={editing === 'new' ? null : editing}
          initialPlate={editing === 'new' ? params.get('placa') ?? undefined : undefined}
          onClose={() => setEditing(null)}
        />
      ) : null}
    </div>
  );
}

function EmptyGarage({ onRegister }: { onRegister: () => void }) {
  const { t } = useTranslation();
  return (
    <section className="m-garage__empty" aria-labelledby="garage-empty-title">
      <span className="m-garage__empty-icon" aria-hidden="true">
        <svg viewBox="0 0 48 48" width="48" height="48" fill="none" stroke="currentColor" strokeWidth="2.5">
          <path d="M6 22 24 9l18 13" strokeLinecap="round" strokeLinejoin="round" />
          <path d="M10 20v19h28V20" strokeLinejoin="round" />
          <path d="M15 34h18M16 29l2.5-5h11l2.5 5" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      </span>
      <h2 id="garage-empty-title" className="m-garage__empty-title">
        {t('garage.emptyTitle')}
      </h2>
      <p>{t('garage.emptyBody')}</p>
      <Button className="m-btn--accent" onClick={onRegister}>
        {t('garage.register')}
      </Button>
    </section>
  );
}

function CarCard({ car, garage, onEdit }: { car: GarageCar; garage: Garage; onEdit: () => void }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const remove = useDeleteGarageCar();
  const details = [car.nickname ? [car.brand, car.model, car.modelYear].filter(Boolean).join(' ') : null,
    car.mileage !== null ? t('garage.car.mileage', { value: format.number(car.mileage) }) : null]
    .filter(Boolean)
    .join(' · ');
  return (
    <article className="m-garage-car" aria-labelledby={'garage-car-' + car.id}>
      <header className="m-garage-car__head">
        <div>
          <h2 id={'garage-car-' + car.id} className="m-garage-car__title">
            {garageCarTitle(car)}
          </h2>
          <p className="m-garage-car__plate">{t('garage.car.plate', { plate: car.plate })}</p>
          {details ? <p className="m-field__hint">{details}</p> : null}
        </div>
        <Button variant="link" onClick={onEdit}>
          {t('garage.car.edit')}
        </Button>
      </header>
      <InsuranceBlock car={car} garage={garage} />
      <GarageQuotes plate={car.plate} />
      <ReportsBlock car={car} />
      <div className="m-garage-car__actions" role="group" aria-label={t('garage.car.actions')}>
        <InsuranceContactButton origin="MI_GARAJE" target={{ vehicle: garageCoverageVehicle(car) }} />
        <Link className="m-btn m-btn--secondary" to={garageVerifyHref(car.plate)}>
          {t('garage.car.verify')}
        </Link>
        <Link className="m-btn m-btn--secondary" to={'/informe-motoria/garaje/' + encodeURIComponent(car.id)}>
          {t('vehicleReport.link.garage')}
        </Link>
        <Link className="m-btn m-btn--secondary" to={garageSellHref(car.plate)}>
          {t('garage.car.publish')}
        </Link>
        {/* add-accesorios-compatibles: solo el id del carro (la placa no viaja en la dirección). */}
        <Link className="m-btn m-btn--secondary" to={'/accesorios/para-su-carro?carro=' + encodeURIComponent(car.id)}>
          {t('parts.fit.garageLink')}
        </Link>
        {/* add-servicios-carro: los precios de servicios se calculan con el tamaño de este carro. */}
        <Link className="m-btn m-btn--secondary" to={'/servicios?carro=' + encodeURIComponent(car.id)}>
          {t('carServices.garage.services')}
        </Link>
      </div>
      <p className="m-field__hint m-garage-car__tip">
        ✨ {t('carServices.garage.ceramic')}{' '}
        <Link to={'/servicios/detailing?carro=' + encodeURIComponent(car.id)}>{t('carServices.nav')}</Link>
      </p>
      <ErrorAlert error={remove.error} />
      <p className="m-garage-car__remove">
        <Button
          variant="link"
          loading={remove.isPending}
          onClick={() => {
            if (window.confirm(t('garage.car.removeConfirm'))) remove.mutate(car.id);
          }}
        >
          {t('garage.car.remove')}
        </Button>
      </p>
    </article>
  );
}

function InsuranceBlock({ car, garage }: { car: GarageCar; garage: Garage }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const save = useSaveGarageInsurance();
  const clear = useClearGarageInsurance();
  const insurance = car.insurance;
  const [editing, setEditing] = useState(false);
  const [expiresOn, setExpiresOn] = useState(insurance?.expiresOn ?? '');
  const [insurer, setInsurer] = useState(insurance?.insurer ?? '');
  const [submitted, setSubmitted] = useState(false);
  const state = garageInsuranceState(insurance, garage.reminderDaysBefore);
  const dateValid = /^\d{4}-\d{2}-\d{2}$/.test(expiresOn);

  const submit = () => {
    setSubmitted(true);
    if (!dateValid) return;
    save.mutate(
      { id: car.id, body: { expiresOn, insurer: insurer.trim() || null } },
      { onSuccess: () => setEditing(false) },
    );
  };

  return (
    <section className="m-garage-car__section" aria-label={t('garage.insurance.title')}>
      <h3 className="m-garage-car__h3">{t('garage.insurance.title')}</h3>
      {insurance && !editing ? (
        <>
          <p>
            <Badge tone={STATE_TONE[state]}>
              {state === 'VERIFIED'
                ? t('garage.insurance.verified', { date: format.date(insurance.expiresOn) })
                : state === 'EXPIRED'
                  ? t('garage.insurance.expired', { date: format.date(insurance.expiresOn) })
                  : t('garage.insurance.declared', { date: format.date(insurance.expiresOn) })}
            </Badge>
            {state === 'DECLARED' || state === 'DUE_SOON' ? (
              <span className="m-garage-car__days"> {t('garage.insurance.daysLeft', { count: insurance.daysLeft })}</span>
            ) : null}
          </p>
          {insurance.insurer ? <p className="m-field__hint">{insurance.insurer}</p> : null}
          {insurance.status === 'DECLARED' ? <p className="m-field__hint">{t('garage.insurance.declaredNote')}</p> : null}
          {state !== 'EXPIRED' ? (
            <p className="m-field__hint">
              {insurance.reminderSentAt
                ? t('garage.insurance.reminderSent', { date: format.date(insurance.reminderSentAt) })
                : garage.consent.granted
                  ? t('garage.insurance.reminderOn', { date: format.date(insurance.reminderOn) })
                  : t('garage.insurance.reminderOff', { count: garage.reminderDaysBefore })}
            </p>
          ) : null}
          <p className="m-garage-car__inline">
            <Button variant="link" onClick={() => setEditing(true)}>
              {t('garage.insurance.edit')}
            </Button>
            <Button variant="link" loading={clear.isPending} onClick={() => clear.mutate(car.id)}>
              {t('garage.insurance.remove')}
            </Button>
          </p>
        </>
      ) : null}
      {!insurance && !editing ? (
        <>
          <p className="m-field__hint">{t('garage.insurance.none')}</p>
          <Button variant="secondary" onClick={() => setEditing(true)}>
            {t('garage.insurance.add')}
          </Button>
        </>
      ) : null}
      {editing ? (
        <form
          className="m-form m-garage-car__form"
          noValidate
          onSubmit={(event) => {
            event.preventDefault();
            submit();
          }}
        >
          <TextField
            label={t('garage.insurance.expiresOn')}
            type="date"
            required
            min={isoDatePlusDays(-365)}
            value={expiresOn}
            error={submitted && !dateValid ? t('garage.insurance.dateError') : undefined}
            onChange={(event) => setExpiresOn(event.target.value)}
          />
          <TextField
            label={t('garage.insurance.insurer')}
            hint={t('garage.insurance.insurerHint')}
            maxLength={80}
            value={insurer}
            onChange={(event) => setInsurer(event.target.value)}
          />
          <ErrorAlert error={save.error} />
          <div className="m-actions">
            <Button variant="secondary" onClick={() => setEditing(false)}>
              {t('common.cancel')}
            </Button>
            <Button type="submit" loading={save.isPending}>
              {t('garage.insurance.save')}
            </Button>
          </div>
        </form>
      ) : null}
      <ErrorAlert error={clear.error} />
    </section>
  );
}

function reportTitle(report: GarageReport, t: (key: string, options?: Record<string, unknown>) => string): string {
  if (report.kind === 'VERIFICATION') return t('garage.reports.verification', { code: report.code ?? '' });
  if (report.level && report.level !== 'NOT_CERTIFIED') return t('inspectionLevel.' + report.level);
  return t('garage.reports.inspection');
}

function ReportsBlock({ car }: { car: GarageCar }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const remove = useRemoveGarageReport();
  return (
    <section className="m-garage-car__section" aria-label={t('garage.reports.title')}>
      <h3 className="m-garage-car__h3">{t('garage.reports.title')}</h3>
      {car.reports.length === 0 ? <p className="m-field__hint">{t('garage.reports.empty')}</p> : null}
      {car.reports.length > 0 ? (
        <ul className="m-garage-reports">
          {car.reports.map((report) => {
            const link = safeGarageReportLink(report.link);
            return (
              <li key={report.id} className="m-garage-reports__item">
                <span>
                  <strong>{reportTitle(report, t)}</strong>
                  <br />
                  <span className="m-field__hint">{t('garage.reports.date', { date: format.date(report.reportDate) })}</span>
                </span>
                <span className="m-garage-reports__actions">
                  {link ? (
                    <Link className="m-btn m-btn--secondary" to={link}>
                      {t('garage.reports.open')}
                    </Link>
                  ) : null}
                  {report.kind === 'INSPECTION' ? (
                    <Link
                      className="m-btn m-btn--secondary"
                      to={'/servicios/cotizar?inspeccion=' + encodeURIComponent(report.sourceId) + '&carro=' + encodeURIComponent(car.id)}
                    >
                      {t('carServices.report.quote')}
                    </Link>
                  ) : null}
                  <Button
                    variant="link"
                    onClick={() => {
                      if (window.confirm(t('garage.reports.removeConfirm'))) {
                        remove.mutate({ carId: car.id, reportId: report.id });
                      }
                    }}
                  >
                    {t('garage.reports.remove')}
                  </Button>
                </span>
              </li>
            );
          })}
        </ul>
      ) : null}
      <ErrorAlert error={remove.error} />
    </section>
  );
}

function ConsentCard({ consent, days }: { consent: GarageConsent; days: number }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const change = useChangeGarageConsent();
  const [checked, setChecked] = useState(false);
  return (
    <section className="m-card m-garage__consent" aria-labelledby="garage-consent-title">
      <h2 id="garage-consent-title" className="m-card__title">
        {t('garage.consent.title')}
      </h2>
      <div className="m-card__body">
        <p>{t('garage.consent.body', { count: days })}</p>
        {consent.granted ? (
          <>
            <Alert tone="success">
              {t('garage.consent.accepted', {
                date: format.date(consent.acceptedAt),
                version: consent.textVersion ?? consent.currentVersion,
              })}
            </Alert>
            <Button
              variant="secondary"
              loading={change.isPending}
              onClick={() => change.mutate({ granted: false, textVersion: null })}
            >
              {t('garage.consent.withdraw')}
            </Button>
          </>
        ) : (
          <>
            {consent.withdrawnAt ? <p className="m-field__hint">{t('garage.consent.withdrawn')}</p> : null}
            <CheckboxField
              label={t('garage.consent.label')}
              checked={checked}
              onChange={(event) => setChecked(event.target.checked)}
            />
            <p className="m-field__hint">{t('garage.consent.version', { version: consent.currentVersion })}</p>
            <Button
              disabled={!checked}
              loading={change.isPending}
              onClick={() => change.mutate({ granted: true, textVersion: consent.currentVersion })}
            >
              {t('garage.consent.accept')}
            </Button>
          </>
        )}
        <ErrorAlert error={change.error} />
      </div>
    </section>
  );
}

function PrivacyCard({ hasData }: { hasData: boolean }) {
  const { t } = useTranslation();
  const removeAll = useDeleteGarage();
  return (
    <section className="m-garage__privacy" aria-labelledby="garage-privacy-title">
      <h2 id="garage-privacy-title" className="m-garage__privacy-title">
        {t('garage.purposeTitle')}
      </h2>
      <p>{t('garage.purpose')}</p>
      {hasData ? (
        <Button
          variant="link"
          loading={removeAll.isPending}
          onClick={() => {
            if (window.confirm(t('garage.privacy.deleteAllConfirm'))) removeAll.mutate(undefined);
          }}
        >
          {t('garage.privacy.deleteAll')}
        </Button>
      ) : null}
      <ErrorAlert error={removeAll.error} />
    </section>
  );
}
