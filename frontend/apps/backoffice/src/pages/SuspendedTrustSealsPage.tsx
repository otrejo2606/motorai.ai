import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  useLiftTrustSeal,
  useReportTrustSealDamage,
  trustSealSuspensionKeys,
  useSuspendedTrustSeals,
  type Uuid,
} from '@motoria/api';
import {
  Button,
  Card,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  TextAreaField,
  useFormat,
  useTrustSealCodeLabel,
} from '@motoria/ui';
import { appConfig } from '../config';
import { pageFrom } from './params';

/**
 * Cola de revision profesional del sello (add-sello-trust-verified D7): anuncios con el sello suspendido, del mas
 * antiguo al mas nuevo, con sus motivos. La revision se hace en la ficha del anuncio; alli se levanta con una nota.
 */
export function SuspendedTrustSealsPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const codeLabel = useTrustSealCodeLabel();
  const [searchParams, setSearchParams] = useSearchParams();
  const page = pageFrom(searchParams);
  const queue = useSuspendedTrustSeals(page);
  const items = queue.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('trustSeal.suspendedSubtitle')}>{t('trustSeal.suspendedTitle')}</PageTitle>
      {queue.isLoading ? <Loading /> : null}
      <ErrorAlert error={queue.error} />
      {queue.data && items.length === 0 ? <EmptyState>{t('trustSeal.suspendedEmpty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th scope="col">{t('trustSeal.suspendedColumns.listing')}</th>
                <th scope="col">{t('trustSeal.suspendedColumns.since')}</th>
                <th scope="col">{t('trustSeal.suspendedColumns.reasons')}</th>
                <th scope="col">{t('trustSeal.suspendedColumns.report')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <tr key={item.listingId}>
                  <td>
                    <Link to={'/listings/' + encodeURIComponent(item.listingId)} state={{ from: '/trust-seals' }}>
                      {[item.brand, item.model, item.modelYear].filter(Boolean).join(' ') || item.title || item.listingId}
                    </Link>
                    {item.publicCode ? <div className="m-field__hint">{item.publicCode}</div> : null}
                  </td>
                  <td>{item.suspendedSince ? format.date(item.suspendedSince) : '-'}</td>
                  <td>
                    <ul style={{ margin: 0, paddingLeft: 18 }}>
                      {trustSealSuspensionKeys(item).map((reason) => (
                        <li key={reason}>
                          <strong>{t('trustSeal.suspension.' + reason)}</strong>
                        </li>
                      ))}
                      {item.criticalReasons.map((code) => (
                        <li key={code} className="m-field__hint">
                          {codeLabel(code)}
                        </li>
                      ))}
                    </ul>
                  </td>
                  <td>{item.damageReportNote ?? '-'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {queue.data && queue.data.total > queue.data.size ? (
        <Pagination
          page={queue.data.page}
          size={queue.data.size}
          total={queue.data.total}
          onChange={(next) => setSearchParams({ page: String(next) })}
        />
      ) : null}
    </>
  );
}

/**
 * Acciones del backoffice sobre el sello de un anuncio: reportar un dano nuevo (suspende) y levantar la suspension
 * con una nota despues de la revision profesional.
 */
export function TrustSealActions({ listingId, suspended }: { listingId: Uuid; suspended: boolean }) {
  const { t } = useTranslation();
  const report = useReportTrustSealDamage();
  const lift = useLiftTrustSeal();
  const [note, setNote] = useState('');
  const text = note.trim();
  const busy = report.isPending || lift.isPending;
  return (
    <Card title={t('trustSeal.note')}>
      <TextAreaField
        label={t('trustSeal.note')}
        hint={suspended ? t('trustSeal.liftHint') : t('trustSeal.reportDamageHint')}
        maxLength={500}
        rows={3}
        value={note}
        onChange={(event) => setNote(event.target.value)}
      />
      <div className="m-actions">
        <Button
          variant="secondary"
          disabled={busy || !text}
          loading={report.isPending}
          onClick={() => report.mutate({ listingId, note: text }, { onSuccess: () => setNote('') })}
        >
          {t('trustSeal.reportDamage')}
        </Button>
        {suspended ? (
          <Button
            disabled={busy || !text}
            loading={lift.isPending}
            onClick={() => lift.mutate({ listingId, note: text }, { onSuccess: () => setNote('') })}
          >
            {t('trustSeal.lift')}
          </Button>
        ) : null}
      </div>
      {report.isSuccess ? <p role="status">{t('trustSeal.reportDamageDone')}</p> : null}
      {lift.isSuccess ? <p role="status">{t('trustSeal.liftDone')}</p> : null}
      <ErrorAlert error={report.error ?? lift.error} />
    </Card>
  );
}
