import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  useExchangeRateAdmin,
  useLoadExchangeRateNow,
  useRegisterManualExchangeRate,
  type CurrentExchangeRate,
  type ExchangeRateLoadRun,
} from '@motoria/api';
import { Alert, Badge, Button, Card, EmptyState, ErrorAlert, Loading, PageTitle, TextField, useFormat } from '@motoria/ui';
import { appConfig } from '../config';

const OUTCOME_TONE = { OK: 'success', UP_TO_DATE: 'success', EMPTY: 'warning', SKIPPED: 'warning', FAILED: 'error' } as const;

/**
 * Tipo de cambio diario (add-tipo-cambio-bccr): tasa vigente, estado del servicio del BCCR, cargas recientes con
 * «Cargar ahora», historial de 90 días y registro manual (fuente MANUAL) si el BCCR falla. BACKOFFICE y ADMIN; las
 * escrituras quedan en el registro de auditoría.
 */
export function ExchangeRatesPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const status = useExchangeRateAdmin();
  const loadNow = useLoadExchangeRateNow();
  const colones = (value: number | null | undefined) => (value == null ? '' : '₡' + format.number(value));

  if (status.isLoading) return <Loading />;
  if (!status.data) return <ErrorAlert error={status.error} />;
  const data = status.data;

  return (
    <>
      <PageTitle subtitle={t('exchangeRate.bo.subtitle')}>{t('exchangeRate.bo.title')}</PageTitle>
      {data.configured ? null : <Alert tone="warning">{t('exchangeRate.bo.notConfigured')}</Alert>}
      {data.dailyRateEnabled ? null : <Alert tone="warning">{t('exchangeRate.bo.dailyDisabled')}</Alert>}
      <CurrentCard current={data.current} colones={colones} />
      <Card
        title={t('exchangeRate.bo.lastRun')}
        actions={
          <Button type="button" onClick={() => loadNow.mutate()} disabled={loadNow.isPending}>
            {loadNow.isPending ? t('exchangeRate.bo.loading') : t('exchangeRate.bo.loadNow')}
          </Button>
        }
      >
        <ErrorAlert error={loadNow.error} />
        {data.configured ? <p>{t('exchangeRate.bo.configured')}: {data.provider}</p> : null}
        {data.lastRun ? <RunSummary run={data.lastRun} /> : <p>{t('exchangeRate.bo.noRuns')}</p>}
      </Card>
      <ManualRateForm />
      {data.runs.length > 0 ? (
        <section>
          <h2>{t('exchangeRate.bo.runs')}</h2>
          <div className="m-table-wrap">
            <table className="m-table">
              <caption className="m-visually-hidden">{t('exchangeRate.bo.runs')}</caption>
              <thead>
                <tr>
                  <th scope="col">{t('exchangeRate.bo.when')}</th>
                  <th scope="col">{t('exchangeRate.bo.trigger')}</th>
                  <th scope="col">{t('exchangeRate.bo.outcome')}</th>
                  <th scope="col">{t('exchangeRate.bo.range')}</th>
                  <th scope="col">{t('exchangeRate.bo.days')}</th>
                  <th scope="col">{t('exchangeRate.bo.detail')}</th>
                </tr>
              </thead>
              <tbody>
                {data.runs.map((run) => (
                  <tr key={run.id}>
                    <td>{format.dateTime(run.startedAt)}</td>
                    <td>{t('exchangeRate.bo.triggers.' + run.trigger)}</td>
                    <td>
                      <Badge tone={OUTCOME_TONE[run.outcome]}>{t('exchangeRate.bo.outcomes.' + run.outcome)}</Badge>
                    </td>
                    <td>{run.dateFrom ? format.date(run.dateFrom) + ' – ' + format.date(run.dateTo) : ''}</td>
                    <td>{run.daysLoaded}</td>
                    <td>{run.detail ?? ''}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      ) : null}
      <section>
        <h2>{t('exchangeRate.bo.history')}</h2>
        {data.history.length === 0 ? (
          <EmptyState>{t('exchangeRate.bo.none')}</EmptyState>
        ) : (
          <div className="m-table-wrap">
            <table className="m-table">
              <caption className="m-visually-hidden">{t('exchangeRate.bo.history')}</caption>
              <thead>
                <tr>
                  <th scope="col">{t('exchangeRate.bo.date')}</th>
                  <th scope="col">{t('exchangeRate.bo.buy')}</th>
                  <th scope="col">{t('exchangeRate.bo.sell')}</th>
                  <th scope="col">{t('exchangeRate.bo.sourceLabel')}</th>
                  <th scope="col">{t('exchangeRate.bo.note')}</th>
                  <th scope="col">{t('exchangeRate.bo.by')}</th>
                </tr>
              </thead>
              <tbody>
                {data.history.map((day) => (
                  <tr key={day.date}>
                    <td>{format.date(day.date)}</td>
                    <td>{colones(day.buy)}</td>
                    <td>{colones(day.sell)}</td>
                    <td>
                      <Badge tone={day.source === 'BCCR' ? 'success' : day.source === 'DEMO' ? 'warning' : 'info'}>
                        {t('exchangeRate.source.' + day.source)}
                      </Badge>
                    </td>
                    <td>{day.note ?? ''}</td>
                    <td>{day.loadedBy ?? ''}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </>
  );
}

function CurrentCard({ current, colones }: { current: CurrentExchangeRate; colones: (value: number | null) => string }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  if (!current.available) {
    return (
      <Card title={t('exchangeRate.bo.current')}>
        <p>{t('exchangeRate.bo.none')}</p>
      </Card>
    );
  }
  return (
    <Card title={t('exchangeRate.bo.current')}>
      <p>
        <strong>
          {t('exchangeRate.bo.rateOf', {
            rate: colones(current.rate),
            side: t('exchangeRate.side.' + (current.side ?? 'SELL')),
            date: format.date(current.date),
          })}
        </strong>{' '}
        <Badge tone={current.source === 'BCCR' ? 'success' : current.source === 'DEMO' ? 'warning' : 'info'}>
          {t('exchangeRate.source.' + (current.source ?? 'BCCR'))}
        </Badge>
      </p>
      <p>{t('exchangeRate.bo.buySell', { buy: colones(current.buy), sell: colones(current.sell) })}</p>
      {current.stale ? <Alert tone="warning">{t('exchangeRate.bo.stale')}</Alert> : null}
      <p>
        {t('exchangeRate.bo.variations')}:{' '}
        {current.variations
          .filter((variation) => variation.change !== null)
          .map((variation) =>
            t('exchangeRate.bo.variation', {
              days: variation.days,
              change: (variation.change! > 0 ? '+' : variation.change! < 0 ? '−' : '') + colones(Math.abs(variation.change!)),
              percent: format.rate(variation.percent),
            }),
          )
          .join(' · ')}
      </p>
    </Card>
  );
}

function RunSummary({ run }: { run: ExchangeRateLoadRun }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  return (
    <p>
      <Badge tone={OUTCOME_TONE[run.outcome]}>{t('exchangeRate.bo.outcomes.' + run.outcome)}</Badge>{' '}
      {format.dateTime(run.startedAt)} · {t('exchangeRate.bo.triggers.' + run.trigger)}
      {run.detail ? ' · ' + run.detail : ''}
    </p>
  );
}

function ManualRateForm() {
  const { t } = useTranslation();
  const save = useRegisterManualExchangeRate();
  const [date, setDate] = useState('');
  const [buy, setBuy] = useState('');
  const [sell, setSell] = useState('');
  const [note, setNote] = useState('');
  const number = (text: string) => Number(text.trim().replace(',', '.'));
  const valid = date !== '' && number(buy) > 0 && number(sell) > 0;
  return (
    <Card title={t('exchangeRate.bo.manual.title')}>
      <p>{t('exchangeRate.bo.manual.help')}</p>
      <form
        className="m-form"
        onSubmit={(event) => {
          event.preventDefault();
          if (!valid) return;
          save.mutate(
            { date, buy: number(buy), sell: number(sell), note: note.trim() || undefined },
            {
              onSuccess: () => {
                setBuy('');
                setSell('');
                setNote('');
              },
            },
          );
        }}
      >
        <TextField label={t('exchangeRate.bo.manual.date')} type="date" required value={date} onChange={(event) => setDate(event.target.value)} />
        <TextField label={t('exchangeRate.bo.manual.buy')} inputMode="decimal" required value={buy} onChange={(event) => setBuy(event.target.value)} />
        <TextField label={t('exchangeRate.bo.manual.sell')} inputMode="decimal" required value={sell} onChange={(event) => setSell(event.target.value)} />
        <TextField label={t('exchangeRate.bo.manual.note')} maxLength={300} value={note} onChange={(event) => setNote(event.target.value)} />
        <ErrorAlert error={save.error} />
        {save.isSuccess ? <Alert tone="success">{t('exchangeRate.bo.manual.saved')}</Alert> : null}
        <Button type="submit" disabled={!valid || save.isPending}>
          {t('exchangeRate.bo.manual.submit')}
        </Button>
      </form>
    </Card>
  );
}
