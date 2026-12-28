import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  coveragePeriod,
  reconciliationNext,
  useAnswerReconciliationLine,
  useGenerateReconciliations,
  useMoveReconciliation,
  useCoverageRequestCounts,
  useInsuranceQuoteCounts,
  useReconciliations,
  type CoverageReconciliation,
} from '@motoria/api';
import { Badge, Button, Card, EmptyState, ErrorAlert, Loading, PageTitle, TextField, useFormat } from '@motoria/ui';
import { InsuranceFunnel } from './CoverageRequestsPage';
import { QuoteFunnel } from './InsuranceQuotesPage';
import './coverage.css';

/**
 * Conciliacion mensual por aliado (design D6): esperado, confirmado y respuesta del aliado por linea. Los seguros con la
 * corredora se miden aparte: solicitudes, cotizaciones, polizas y renovaciones, sin ingreso para Motoria (design D13).
 */
export function ReconciliationPage({ canEdit }: { canEdit: boolean }) {
  const { t } = useTranslation();
  const [period, setPeriod] = useState(coveragePeriod(new Date(), -1));
  const list = useReconciliations(period);
  const generate = useGenerateReconciliations();
  const insurance = useCoverageRequestCounts('INSURANCE');
  const quotes = useInsuranceQuoteCounts();
  return (
    <>
      <PageTitle subtitle={t('coverage.bo.reconciliationIntro')}>{t('coverage.bo.reconciliationTitle')}</PageTitle>
      <TextField label={t('coverage.bo.period')} type="month" value={period} onChange={(event) => setPeriod(event.target.value)} />
      {canEdit ? (
        <Button loading={generate.isPending} onClick={() => generate.mutate({ period })}>
          {t('coverage.bo.generate')}
        </Button>
      ) : null}
      {insurance.data?.insurance ? (
        <Card title={t('coverage.bo.funnelTitle')}>
          <InsuranceFunnel funnel={insurance.data.insurance} showTitle={false} />
        </Card>
      ) : null}
      {quotes.data ? (
        <Card title={t('coverage.quoteBo.funnelTitle')}>
          <QuoteFunnel funnel={quotes.data.funnel} showTitle={false} />
        </Card>
      ) : null}
      <ErrorAlert error={list.error ?? generate.error} />
      {list.isLoading ? <Loading /> : null}
      {list.data && list.data.length === 0 ? <EmptyState>{t('coverage.bo.empty')}</EmptyState> : null}
      {(list.data ?? []).map((item) => (
        <ReconciliationCard key={item.id} item={item} canEdit={canEdit} />
      ))}
    </>
  );
}

function ReconciliationCard({ item, canEdit }: { item: CoverageReconciliation; canEdit: boolean }) {
  const { t } = useTranslation();
  const format = useFormat(item.currency);
  const move = useMoveReconciliation();
  const answer = useAnswerReconciliationLine();
  const [note, setNote] = useState('');
  const next = reconciliationNext(item.status);
  return (
    <Card
      title={item.partnerName + ' · ' + item.period}
      actions={
        canEdit && next.length > 0 ? (
          <>
            {next.map((to) => (
              <Button key={to} variant="secondary" loading={move.isPending} onClick={() => move.mutate({ id: item.id, to, note: note.trim() || undefined })}>
                {t('coverage.reconciliationStatus.' + to)}
              </Button>
            ))}
          </>
        ) : undefined
      }
    >
      <p>
        <Badge tone={item.status === 'CLOSED' || item.status === 'CONFIRMED' ? 'success' : item.status === 'DISPUTED' ? 'error' : 'info'}>
          {t('coverage.reconciliationStatus.' + item.status)}
        </Badge>{' '}
        {t('coverage.bo.expectedTotal', { price: format.price(item.expectedTotal) })} ·{' '}
        {t('coverage.bo.confirmedTotal', { price: format.price(item.confirmedTotal) })}
      </p>
      <p className="m-field__hint">
        {t('coverage.bo.counts', {
          accepted: item.acceptedRequests,
          closings: item.closings,
          cancellations: item.cancellations,
          notAttributable: item.notAttributable,
        })}
      </p>
      {item.note ? <p>{item.note}</p> : null}
      {canEdit && next.length > 0 ? (
        <TextField label={t('coverage.bo.note')} value={note} maxLength={1000} onChange={(event) => setNote(event.target.value)} />
      ) : null}
      <ErrorAlert error={move.error ?? answer.error} />
      {item.lines.length > 0 ? (
        <table className="m-table">
          <thead>
            <tr>
              <th>{t('coverage.bo.code')}</th>
              <th>{t('coverage.bo.event')}</th>
              <th>{t('coverage.bo.expected')}</th>
              <th>{t('coverage.bo.status')}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {item.lines.map((line) => (
              <tr key={line.id}>
                <td>
                  {line.requestCode}
                  <br />
                  <span className="m-field__hint">{t('coverage.product.' + line.product)}</span>
                </td>
                <td>
                  {t('coverage.attributionKind.' + line.kind)}
                  {line.ruleEvent ? ' · ' + t('coverage.ruleEvent.' + line.ruleEvent) : ''}
                </td>
                <td>
                  {format.price(line.expectedAmount, line.currency)}
                  {!line.attributable && line.reason ? (
                    <>
                      <br />
                      <span className="m-field__hint">{t('coverage.reason.' + line.reason)}</span>
                    </>
                  ) : null}
                </td>
                <td>{t('coverage.lineStatus.' + line.lineStatus)}</td>
                <td>
                  {item.status === 'SENT' || item.status === 'DISPUTED' ? (
                    <>
                      <Button
                        variant="secondary"
                        loading={answer.isPending}
                        onClick={() => answer.mutate({ id: item.id, lineId: line.id, status: 'CONFIRMED' })}
                      >
                        {t('coverage.bo.confirmLine')}
                      </Button>{' '}
                      <Button
                        variant="secondary"
                        loading={answer.isPending}
                        onClick={() => answer.mutate({ id: item.id, lineId: line.id, status: 'DISPUTED' })}
                      >
                        {t('coverage.bo.disputeLine')}
                      </Button>
                    </>
                  ) : null}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : null}
    </Card>
  );
}
