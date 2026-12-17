import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  PRICING_USE_CASES,
  usePricingInference,
  usePricingInferences,
  usePricingParameters,
  type PricingUseCase,
} from '@motoria/api';
import {
  Button,
  Card,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TextField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';

/**
 * Auditoria de precios justos y recomendaciones (add-comparador-precio, design D9): cada registro de ai_inference con
 * sus entradas por referencia, la version de reglas o modelo, la salida, la explicacion entregada y la confianza.
 * BACKOFFICE y ADMIN. Debajo, los parametros vigentes en solo lectura.
 */

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

function pretty(json: string | null): string {
  if (!json) return '';
  try {
    return JSON.stringify(JSON.parse(json), null, 2);
  } catch {
    return json;
  }
}

export function PricingInferencesPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [useCase, setUseCase] = useState<PricingUseCase>('PRICE_ESTIMATE');
  const [subject, setSubject] = useState('');
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<string | null>(null);
  const useCaseOptions = useEnumOptions(PRICING_USE_CASES, 'pricing.useCase');
  const subjectText = subject.trim();
  // Un identificador incompleto o mal escrito no se ignora: se marca el campo y no se muestran resultados sin filtro.
  const subjectInvalid = subjectText !== '' && !UUID_PATTERN.test(subjectText);
  const subjectFilter = subjectInvalid ? '' : subjectText;
  const inferences = usePricingInferences(useCase, subjectFilter, page);
  const items = subjectInvalid ? [] : (inferences.data?.items ?? []);

  return (
    <>
      <PageTitle subtitle={t('pricing.admin.inferences.subtitle')}>{t('pricing.admin.inferences.title')}</PageTitle>
      <div className="m-grid">
        <SelectField
          label={t('pricing.admin.inferences.useCase')}
          options={useCaseOptions}
          value={useCase}
          onChange={(event) => {
            setUseCase(event.target.value as PricingUseCase);
            setPage(0);
            setSelected(null);
          }}
        />
        <TextField
          label={t('pricing.admin.inferences.subject')}
          maxLength={36}
          autoComplete="off"
          value={subject}
          error={subjectInvalid ? t('pricing.admin.inferences.subjectInvalid') : undefined}
          hint={t('pricing.admin.inferences.subjectHint')}
          onChange={(event) => {
            setSubject(event.target.value);
            setPage(0);
            setSelected(null);
          }}
        />
      </div>
      {inferences.isLoading && !subjectInvalid ? <Loading /> : null}
      <ErrorAlert error={subjectInvalid ? null : inferences.error} />
      {inferences.data && !subjectInvalid && items.length === 0 ? <EmptyState>{t('pricing.admin.inferences.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('pricing.admin.inferences.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('pricing.admin.inferences.created')}</th>
                <th scope="col">{t('pricing.admin.inferences.useCase')}</th>
                <th scope="col">{t('pricing.admin.inferences.provider')}</th>
                <th scope="col">{t('pricing.admin.inferences.model')}</th>
                <th scope="col">{t('pricing.admin.inferences.version')}</th>
                <th scope="col">{t('pricing.admin.inferences.confidence')}</th>
                <th scope="col">{t('backoffice.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <tr key={item.id}>
                  <td>{format.dateTime(item.createdAt)}</td>
                  <td>{t('pricing.useCase.' + item.useCase)}</td>
                  <td>{item.provider}</td>
                  <td>{item.model}</td>
                  <td>{item.promptVersion}</td>
                  <td>{item.confidence !== null ? format.percent(item.confidence) : '—'}</td>
                  <td>
                    <Button variant="secondary" aria-pressed={selected === item.id} onClick={() => setSelected(item.id)}>
                      {t('backoffice.open')}
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {inferences.data && items.length > 0 ? (
        <Pagination
          page={inferences.data.page}
          size={inferences.data.size}
          total={inferences.data.total}
          onChange={(next) => {
            setPage(next);
            setSelected(null);
          }}
        />
      ) : null}
      {selected ? <InferenceDetail id={selected} onClose={() => setSelected(null)} /> : null}
      <ParametersCard />
    </>
  );
}

function InferenceDetail({ id, onClose }: { id: string; onClose: () => void }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const detail = usePricingInference(id);
  const data = detail.data;
  return (
    <Card
      title={t('pricing.admin.inferences.detailTitle')}
      actions={
        <Button variant="secondary" onClick={onClose}>
          {t('pricing.admin.inferences.close')}
        </Button>
      }
    >
      {detail.isLoading ? <Loading /> : null}
      <ErrorAlert error={detail.error} />
      {data ? (
        <>
          <dl className="m-dl">
            <div className="m-dl__row">
              <dt>{t('pricing.admin.inferences.created')}</dt>
              <dd>
                {format.dateTime(data.createdAt)} · {data.createdBy}
              </dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('pricing.admin.inferences.useCase')}</dt>
              <dd>{t('pricing.useCase.' + data.useCase)}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('pricing.admin.inferences.model')}</dt>
              <dd>
                {data.provider} · {data.model} · {data.promptVersion}
              </dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('pricing.admin.inferences.confidence')}</dt>
              <dd>{data.confidence !== null ? format.percent(data.confidence) : '—'}</dd>
            </div>
            {data.errorCode ? (
              <div className="m-dl__row">
                <dt>{t('pricing.admin.inferences.error')}</dt>
                <dd>{data.errorCode}</dd>
              </div>
            ) : null}
            {data.latencyMs !== null ? (
              <div className="m-dl__row">
                <dt>{t('pricing.admin.inferences.metrics')}</dt>
                <dd>
                  {t('pricing.admin.inferences.latency', { value: format.number(data.latencyMs) })}
                  {data.inputTokens !== null && data.outputTokens !== null
                    ? ' · ' +
                      t('pricing.admin.inferences.tokens', {
                        input: format.number(data.inputTokens),
                        output: format.number(data.outputTokens),
                      })
                    : ''}
                </dd>
              </div>
            ) : null}
          </dl>
          <h3>{t('pricing.admin.inferences.explanation')}</h3>
          <p className="m-pre">{data.explanation ?? '—'}</p>
          <h3>{t('pricing.admin.inferences.inputs')}</h3>
          <pre className="m-pre">{pretty(data.inputRefs)}</pre>
          <h3>{t('pricing.admin.inferences.output')}</h3>
          <pre className="m-pre">{pretty(data.outputJson)}</pre>
        </>
      ) : null}
    </Card>
  );
}

function ParametersCard() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const parameters = usePricingParameters();
  const data = parameters.data;
  const show = (value: number | boolean) =>
    typeof value === 'boolean' ? (value ? t('common.yes') : t('common.no')) : format.number(value);
  const table = (title: string, values: Record<string, number | boolean>) => (
    <div className="m-table-wrap">
      <table className="m-table">
        <caption>{title}</caption>
        <thead>
          <tr>
            <th scope="col">{t('pricing.admin.parameters.parameter')}</th>
            <th scope="col">{t('backoffice.columns.value')}</th>
          </tr>
        </thead>
        <tbody>
          {Object.entries(values).map(([key, value]) => (
            <tr key={key}>
              <td>{key}</td>
              <td>{show(value)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
  return (
    <Card title={t('pricing.admin.parameters.title')}>
      <p className="m-text-muted">{t('pricing.admin.parameters.subtitle')}</p>
      {parameters.isLoading ? <Loading /> : null}
      <ErrorAlert error={parameters.error} />
      {data ? (
        <>
          <p>
            {t('pricing.admin.parameters.versions', {
              model: data.fairPriceModel,
              comparables: data.comparableRules,
              rules: data.recommendationRules,
            })}
          </p>
          {table(t('pricing.admin.parameters.pricing'), data.pricing)}
          {table(t('pricing.admin.parameters.recommendation'), data.recommendation)}
        </>
      ) : null}
    </Card>
  );
}
