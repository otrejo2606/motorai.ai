import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  BODY_TYPES,
  BUYER_PRIORITIES,
  BUYER_USAGES,
  CURRENCIES,
  FUELS,
  useRecommend,
  type BuyerPriority,
  type BuyerUsage,
  type RecommendRequest,
} from '@motoria/api';
import {
  Badge,
  Button,
  Card,
  CheckboxField,
  ComboboxField,
  EmptyState,
  ErrorAlert,
  PageTitle,
  SelectField,
  TextField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { CompareTray } from './CompareToggle';
import { PricingCard } from './ComparablesPanel';
import './pricing.css';

const YEAR_PATTERN = /^[0-9]{4}$/;

function toNumber(value: string): number | undefined {
  const clean = value.replace(/[^0-9]/g, '');
  return clean === '' ? undefined : Number(clean);
}

/**
 * Asistente de compra hibrido (add-comparador-precio, design D7): el usuario indica presupuesto, uso y prioridades;
 * las reglas de Motoria eligen, ordenan y dan las razones; la explicacion puede venir de la IA ya validada o de textos
 * fijos. Un anuncio patrocinado solo lleva su etiqueta: no sube en el orden.
 */
export function AssistantPage() {
  const { t, i18n } = useTranslation();
  const recommend = useRecommend();
  const [budgetMax, setBudgetMax] = useState('');
  const [budgetMin, setBudgetMin] = useState('');
  const [currency, setCurrency] = useState<string>(appConfig.currency);
  const [usage, setUsage] = useState<BuyerUsage>('MIXED');
  const [priorities, setPriorities] = useState<BuyerPriority[]>([]);
  const [bodyType, setBodyType] = useState('');
  const [fuel, setFuel] = useState('');
  const [minYear, setMinYear] = useState('');
  const [maxMileage, setMaxMileage] = useState('');
  const [budgetError, setBudgetError] = useState<string | undefined>(undefined);
  const format = useFormat(currency);

  const usageOptions = useEnumOptions(BUYER_USAGES, 'pricing.usage');
  const currencyOptions = useEnumOptions(CURRENCIES, 'currency');
  const bodyTypeOptions = useEnumOptions(BODY_TYPES, 'specs.bodyType');
  const fuelOptions = useEnumOptions(FUELS, 'fuel');

  const togglePriority = (priority: BuyerPriority) =>
    setPriorities((current) =>
      current.includes(priority) ? current.filter((item) => item !== priority) : [...current, priority],
    );

  const onSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const max = toNumber(budgetMax);
    if (max === undefined || max <= 0) {
      setBudgetError(t('validation.required'));
      return;
    }
    setBudgetError(undefined);
    const year = YEAR_PATTERN.test(minYear.trim()) ? Number(minYear.trim()) : undefined;
    const request: RecommendRequest = {
      budgetMax: max,
      budgetMin: toNumber(budgetMin),
      currency,
      usage,
      priorities,
      bodyTypes: bodyType ? [bodyType] : undefined,
      fuels: fuel ? [fuel] : undefined,
      minYear: year,
      maxMileage: toNumber(maxMileage),
      language: i18n.language === 'en' ? 'en' : 'es',
    };
    recommend.mutate(request);
  };

  const result = recommend.data;

  return (
    <>
      <PageTitle subtitle={t('pricing.assistant.subtitle')}>{t('pricing.assistant.title')}</PageTitle>
      <Card>
        <form onSubmit={onSubmit} noValidate>
          <div className="m-pricing-form">
            <TextField
              label={t('pricing.assistant.budgetMax')}
              inputMode="numeric"
              autoComplete="off"
              required
              value={budgetMax}
              error={budgetError}
              onChange={(event) => setBudgetMax(event.target.value)}
            />
            <TextField
              label={t('pricing.assistant.budgetMin')}
              inputMode="numeric"
              autoComplete="off"
              value={budgetMin}
              onChange={(event) => setBudgetMin(event.target.value)}
            />
            <SelectField
              label={t('pricing.assistant.currency')}
              options={currencyOptions}
              value={currency}
              onChange={(event) => setCurrency(event.target.value)}
            />
            <SelectField
              label={t('pricing.assistant.usage')}
              options={usageOptions}
              value={usage}
              onChange={(event) => setUsage(event.target.value as BuyerUsage)}
            />
            <ComboboxField
              label={t('pricing.assistant.bodyType')}
              options={bodyTypeOptions}
              placeholder={t('pricing.assistant.anyOption')}
              value={bodyType}
              onChange={(event) => setBodyType(event.target.value)}
            />
            <SelectField
              label={t('pricing.assistant.fuel')}
              options={fuelOptions}
              placeholder={t('pricing.assistant.anyOption')}
              value={fuel}
              onChange={(event) => setFuel(event.target.value)}
            />
            <TextField
              label={t('pricing.assistant.minYear')}
              inputMode="numeric"
              maxLength={4}
              autoComplete="off"
              value={minYear}
              onChange={(event) => setMinYear(event.target.value)}
            />
            <TextField
              label={t('pricing.assistant.maxMileage')}
              inputMode="numeric"
              autoComplete="off"
              value={maxMileage}
              onChange={(event) => setMaxMileage(event.target.value)}
            />
          </div>
          <fieldset className="m-pricing-priorities">
            <legend>{t('pricing.assistant.priorities')}</legend>
            {BUYER_PRIORITIES.map((priority) => (
              <CheckboxField
                key={priority}
                label={t('pricing.priority.' + priority)}
                checked={priorities.includes(priority)}
                onChange={() => togglePriority(priority)}
              />
            ))}
          </fieldset>
          <Button type="submit" loading={recommend.isPending}>
            {t('pricing.assistant.submit')}
          </Button>
        </form>
      </Card>

      <ErrorAlert error={recommend.error} />

      {result ? (
        <section aria-labelledby="assistant-results" aria-live="polite">
          <h2 id="assistant-results">{t('pricing.assistant.results')}</h2>
          <p>{result.summary}</p>
          <p className="m-text-muted">
            {t('pricing.assistant.considered', { count: result.candidatesConsidered })}{' '}
            {result.explanationSource === 'MODEL'
              ? t('pricing.assistant.sourceModel')
              : t('pricing.assistant.sourceTemplate')}
          </p>
          {result.items.length === 0 ? <EmptyState>{t('pricing.assistant.noResults')}</EmptyState> : null}
          <ol className="m-pricing-results">
            {result.items.map((item) => (
              <li key={item.listing.id}>
                <PricingCard listing={item.listing}>
                  <p>
                    <Badge tone="info">{t('pricing.assistant.rank', { rank: item.rank })}</Badge>{' '}
                    {item.pricePosition ? (
                      <Badge tone={item.pricePosition === 'ABOVE' ? 'warning' : 'success'}>
                        {t('pricing.position.' + item.pricePosition)}
                      </Badge>
                    ) : null}
                  </p>
                  {item.fairLow !== null && item.fairHigh !== null ? (
                    <p className="m-text-muted">
                      {t('pricing.assistant.fairRange', {
                        low: format.price(item.fairLow, item.listing.currency),
                        high: format.price(item.fairHigh, item.listing.currency),
                      })}
                      {item.confidenceLevel
                        ? ' · ' +
                          t('pricing.assistant.confidence', {
                            level: t('pricing.confidenceLevel.' + item.confidenceLevel),
                          })
                        : ''}
                    </p>
                  ) : null}
                  <p>{item.explanation}</p>
                  {item.pros.length > 0 ? (
                    <>
                      <h4 className="m-pricing-reasons__title">{t('pricing.assistant.pros')}</h4>
                      <ul className="m-pricing-reasons">
                        {item.pros.map((reason) => (
                          <li key={reason}>{t('pricing.reason.' + reason)}</li>
                        ))}
                      </ul>
                    </>
                  ) : null}
                  {item.cons.length > 0 ? (
                    <>
                      <h4 className="m-pricing-reasons__title">{t('pricing.assistant.cons')}</h4>
                      <ul className="m-pricing-reasons">
                        {item.cons.map((reason) => (
                          <li key={reason}>{t('pricing.reason.' + reason)}</li>
                        ))}
                      </ul>
                    </>
                  ) : null}
                </PricingCard>
              </li>
            ))}
          </ol>
        </section>
      ) : null}
      <CompareTray />
    </>
  );
}
