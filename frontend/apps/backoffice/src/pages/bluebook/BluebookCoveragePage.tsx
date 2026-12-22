import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useBluebookCoverage, useRunBluebookSnapshot, type BluebookCoverageSample } from '@motoria/api';
import { Alert, Badge, Button, Card, EmptyState, ErrorAlert, Loading, PageTitle, SelectField, TextField, useFormat } from '@motoria/ui';

/**
 * Cobertura de la «Guía de precios» (add-bluebook). BACKOFFICE y ADMIN: qué modelos y años alcanzan el mínimo de
 * anuncios en la última instantánea diaria y cuáles no. Solo agregados. El ADMIN puede volver a tomar la de hoy.
 */
export function BluebookCoveragePage({ canRun }: { canRun: boolean }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const [text, setText] = useState('');
  const [applied, setApplied] = useState('');
  const [sample, setSample] = useState<BluebookCoverageSample>('');
  const coverage = useBluebookCoverage(applied, sample);
  const run = useRunBluebookSnapshot();
  const data = coverage.data;

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setApplied(text);
  };

  return (
    <>
      <PageTitle subtitle={t('bluebook.admin.lead')}>{t('bluebook.admin.title')}</PageTitle>
      {coverage.isLoading ? <Loading /> : null}
      {coverage.error ? <ErrorAlert error={coverage.error} /> : null}
      {data ? (
        <>
          <Card>
            <p>
              <strong>{data.snapshotDate ? t('bluebook.admin.snapshot', { date: format.date(data.snapshotDate) }) : t('bluebook.admin.noSnapshot')}</strong>
            </p>
            {data.lastRun ? (
              <p>
                {t('bluebook.admin.lastRun', {
                  date: format.dateTime(data.lastRun.finishedAt),
                  trigger: t('bluebook.admin.trigger.' + data.lastRun.trigger),
                  listings: data.lastRun.listings,
                  groups: data.lastRun.groups,
                  sold: data.lastRun.sold,
                  priceChanges: data.lastRun.priceChanges,
                })}
              </p>
            ) : null}
            <p>{t('bluebook.admin.minSample', { count: data.minSample })}</p>
            <p>
              {t('bluebook.admin.summaryModels')}: <strong>{t('bluebook.admin.of', { value: data.modelsWithSample, total: data.models })}</strong> ·{' '}
              {t('bluebook.admin.summaryYears')}: <strong>{t('bluebook.admin.of', { value: data.yearGroupsWithSample, total: data.yearGroups })}</strong>
            </p>
            {canRun ? (
              <p>
                <Button variant="secondary" loading={run.isPending} onClick={() => run.mutate()}>
                  {t('bluebook.admin.run')}
                </Button>{' '}
                <span>{t('bluebook.admin.runHint')}</span>
              </p>
            ) : null}
            <div aria-live="polite">
              {run.data ? (
                <Alert tone="success">
                  {t('bluebook.admin.runDone', { date: format.date(run.data.day), groups: run.data.groups, listings: run.data.listings })}
                </Alert>
              ) : null}
              {run.error ? <Alert tone="error">{t('bluebook.admin.runError')}</Alert> : null}
            </div>
          </Card>
          <Card>
            <form onSubmit={submit} style={{ display: 'flex', flexWrap: 'wrap', gap: 12, alignItems: 'flex-end' }}>
              <TextField label={t('bluebook.admin.search')} value={text} maxLength={80} onChange={(event) => setText(event.target.value)} />
              <SelectField
                label={t('bluebook.admin.sample')}
                value={sample}
                placeholder={t('bluebook.admin.sampleAll')}
                options={[
                  { value: 'ENOUGH', label: t('bluebook.admin.sampleEnough') },
                  { value: 'INSUFFICIENT', label: t('bluebook.admin.sampleInsufficient') },
                ]}
                onChange={(event) => setSample(event.target.value as BluebookCoverageSample)}
              />
              <Button type="submit">{t('bluebook.admin.search')}</Button>
            </form>
            {data.truncated ? <Alert tone="info">{t('bluebook.admin.truncated')}</Alert> : null}
            {data.rows.length === 0 ? (
              <EmptyState>{t('bluebook.admin.empty')}</EmptyState>
            ) : (
              <div className="m-table-wrap">
                <table className="m-table">
                  <thead>
                    <tr>
                      <th scope="col">{t('bluebook.admin.colModel')}</th>
                      <th scope="col">{t('bluebook.admin.colCategory')}</th>
                      <th scope="col">{t('bluebook.admin.colListings')}</th>
                      <th scope="col">{t('bluebook.admin.colSample')}</th>
                      <th scope="col">{t('bluebook.admin.colSold')}</th>
                      <th scope="col">{t('bluebook.admin.colYears')}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.rows.map((row) => (
                      <tr key={row.model + row.category}>
                        <th scope="row">
                          {row.brand} {row.modelName} {row.demo ? <Badge tone="neutral">{t('bluebook.admin.demo')}</Badge> : null}
                        </th>
                        <td>{row.category}</td>
                        <td>{row.listings}</td>
                        <td>
                          <Badge tone={row.enough ? 'success' : 'warning'}>
                            {t(row.enough ? 'bluebook.admin.enough' : 'bluebook.admin.insufficient')}
                          </Badge>
                        </td>
                        <td>{row.sold}</td>
                        <td>
                          {row.years
                            .map((year) => t(year.enough ? 'bluebook.admin.yearEnough' : 'bluebook.admin.yearFew', { year: year.year, count: year.listings }))
                            .join(' · ')}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Card>
        </>
      ) : null}
    </>
  );
}
