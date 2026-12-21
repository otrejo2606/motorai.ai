import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  GARAGE_FILTERS,
  garageInsuranceState,
  useBackofficeGarageCars,
  useGarageSummary,
  useVerifyGarageInsurance,
  type BackofficeGarageCar,
  type GarageFilter,
  type GarageSummary,
} from '@motoria/api';
import {
  Badge,
  Button,
  CheckboxField,
  Dialog,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TextField,
  useFormat,
} from '@motoria/ui';
import { pageFrom } from '../params';
import './garage.css';

const STATS: (keyof GarageSummary)[] = [
  'cars',
  'owners',
  'withInsurance',
  'withReminderConsent',
  'remindersSent',
  'whatsappSent',
  'brokerContacts',
  'verifiedInsurance',
];

/**
 * «Mi Garaje» (add-mi-garaje): conteos del piloto y lista paginada, de solo lectura. La unica accion es marcar una poliza
 * como verificada con su numero y fechas, despues de revisar el documento emitido.
 */
export function GaragePage() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const requested = params.get('filter') ?? 'ALL';
  const filter: GarageFilter = (GARAGE_FILTERS as readonly string[]).includes(requested)
    ? (requested as GarageFilter)
    : 'ALL';
  const page = pageFrom(params);
  const summary = useGarageSummary();
  const cars = useBackofficeGarageCars(filter, page);
  const format = useFormat('CRC');
  const [verifying, setVerifying] = useState<BackofficeGarageCar | null>(null);
  const items = cars.data?.items ?? [];
  return (
    <>
      <PageTitle subtitle={t('garage.bo.intro')}>{t('garage.bo.title')}</PageTitle>
      <ErrorAlert error={summary.error} />
      {summary.data ? (
        <dl className="m-bo-garage__stats">
          {STATS.map((key) => (
            <div key={key}>
              <dt>{t('garage.bo.stats.' + key)}</dt>
              <dd>{format.number(summary.data[key])}</dd>
            </div>
          ))}
        </dl>
      ) : null}
      <SelectField
        label={t('garage.bo.filter')}
        options={GARAGE_FILTERS.map((value) => ({ value, label: t('garage.bo.filters.' + value) }))}
        value={filter}
        onChange={(event) => setParams(event.target.value === 'ALL' ? {} : { filter: event.target.value })}
      />
      <ErrorAlert error={cars.error} />
      {cars.isLoading ? <Loading /> : null}
      {!cars.isLoading && items.length === 0 ? <EmptyState>{t('garage.bo.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <table className="m-table">
          <thead>
            <tr>
              <th>{t('garage.bo.car')}</th>
              <th>{t('garage.bo.owner')}</th>
              <th>{t('garage.bo.insurance')}</th>
              <th>{t('garage.bo.reminders')}</th>
              <th>{t('garage.bo.reports')}</th>
              <th>{t('garage.bo.created')}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {items.map((car) => (
              <tr key={car.id}>
                <td>
                  <strong>{car.plate}</strong>
                  <br />
                  <span className="m-field__hint">
                    {[car.brand, car.model, car.modelYear].filter(Boolean).join(' ')}
                    {car.nickname ? ' · ' + car.nickname : ''}
                  </span>
                </td>
                <td>{car.ownerName ?? '—'}</td>
                <td>
                  {car.insurance ? (
                    <>
                      <Badge
                        tone={
                          garageInsuranceState(car.insurance) === 'EXPIRED'
                            ? 'error'
                            : car.insurance.status === 'VERIFIED'
                              ? 'success'
                              : 'info'
                        }
                      >
                        {t('garage.insuranceStatus.' + car.insurance.status)}
                      </Badge>
                      <br />
                      {format.date(car.insurance.expiresOn)}
                      {car.insurance.insurer ? (
                        <>
                          <br />
                          <span className="m-field__hint">{car.insurance.insurer}</span>
                        </>
                      ) : null}
                    </>
                  ) : (
                    <span className="m-field__hint">{t('garage.bo.none')}</span>
                  )}
                </td>
                <td>
                  {car.reminderConsent ? t('garage.bo.consentYes') : t('garage.bo.consentNo')}
                  <br />
                  {format.number(car.remindersSent)}
                </td>
                <td>{format.number(car.reports)}</td>
                <td>{format.date(car.createdAt)}</td>
                <td>
                  {car.insurance ? (
                    <Button variant="secondary" onClick={() => setVerifying(car)}>
                      {t('garage.bo.verify')}
                    </Button>
                  ) : null}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : null}
      {cars.data && cars.data.total > cars.data.size ? (
        <Pagination
          page={page}
          size={cars.data.size}
          total={cars.data.total}
          onChange={(next) => setParams({ ...(filter !== 'ALL' ? { filter } : {}), page: String(next) })}
        />
      ) : null}
      {verifying ? <VerifyDialog car={verifying} onClose={() => setVerifying(null)} /> : null}
    </>
  );
}

function VerifyDialog({ car, onClose }: { car: BackofficeGarageCar; onClose: () => void }) {
  const { t } = useTranslation();
  const verify = useVerifyGarageInsurance();
  const [policyNumber, setPolicyNumber] = useState(car.insurance?.policyNumber ?? '');
  const [startsOn, setStartsOn] = useState(car.insurance?.startsOn ?? '');
  const [expiresOn, setExpiresOn] = useState(car.insurance?.expiresOn ?? '');
  const [insurer, setInsurer] = useState(car.insurance?.insurer ?? '');
  const [reviewed, setReviewed] = useState(false);
  const ready = policyNumber.trim() !== '' && startsOn !== '' && expiresOn !== '' && startsOn < expiresOn && reviewed;
  return (
    <Dialog
      open
      title={t('garage.bo.verifyTitle', { plate: car.plate })}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button
            disabled={!ready}
            loading={verify.isPending}
            onClick={() =>
              verify.mutate(
                {
                  id: car.id,
                  body: {
                    policyNumber: policyNumber.trim(),
                    startsOn,
                    expiresOn,
                    insurer: insurer.trim() || null,
                    documentReviewed: reviewed,
                  },
                },
                { onSuccess: onClose },
              )
            }
          >
            {t('garage.bo.submit')}
          </Button>
        </>
      }
    >
      <div className="m-form">
        <TextField
          label={t('garage.bo.policyNumber')}
          maxLength={60}
          required
          value={policyNumber}
          onChange={(event) => setPolicyNumber(event.target.value)}
        />
        <TextField
          label={t('garage.bo.startsOn')}
          type="date"
          required
          value={startsOn}
          onChange={(event) => setStartsOn(event.target.value)}
        />
        <TextField
          label={t('garage.bo.expiresOn')}
          type="date"
          required
          value={expiresOn}
          onChange={(event) => setExpiresOn(event.target.value)}
        />
        <TextField
          label={t('garage.bo.insurer')}
          maxLength={80}
          value={insurer}
          onChange={(event) => setInsurer(event.target.value)}
        />
        <CheckboxField
          label={t('garage.bo.documentReviewed')}
          checked={reviewed}
          onChange={(event) => setReviewed(event.target.checked)}
        />
        <ErrorAlert error={verify.error} />
      </div>
    </Dialog>
  );
}
