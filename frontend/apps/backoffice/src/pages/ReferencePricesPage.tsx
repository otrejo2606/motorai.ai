import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  CURRENCIES,
  useCatalogMakes,
  useCatalogModels,
  useCatalogVersions,
  useCreateReferencePrice,
  useDeactivateReferencePrice,
  useReferencePrices,
  type CreateReferencePriceRequest,
} from '@motoria/api';
import {
  Badge,
  Button,
  Card,
  CheckboxField,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TextAreaField,
  TextField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';

/**
 * Precios de referencia cargados a mano por un ADMIN para el arranque en frio del precio justo (add-comparador-precio,
 * design D3). Marca, modelo, ano, version o rango de kilometraje, fuente declarada, fecha y vigencia; cada carga y cada
 * retiro quedan auditados. Un precio no se edita: se retira y se carga otro.
 */

const DATE_PATTERN = /^[0-9]{4}-[0-9]{2}-[0-9]{2}$/;

interface FormValues {
  brand: string;
  model: string;
  modelYear: string;
  versionLabel: string;
  mileageMin: string;
  mileageMax: string;
  price: string;
  currency: string;
  sourceName: string;
  sourceDate: string;
  validFrom: string;
  validUntil: string;
  notes: string;
  catalogMake: string;
  catalogModel: string;
  catalogVersion: string;
}

const EMPTY_FORM: FormValues = {
  brand: '',
  model: '',
  modelYear: '',
  versionLabel: '',
  mileageMin: '',
  mileageMax: '',
  price: '',
  currency: appConfig.currency,
  sourceName: '',
  sourceDate: '',
  validFrom: '',
  validUntil: '',
  notes: '',
  catalogMake: '',
  catalogModel: '',
  catalogVersion: '',
};

function digits(value: string): number | undefined {
  const clean = value.replace(/[^0-9]/g, '');
  return clean === '' ? undefined : Number(clean);
}

export function ReferencePricesPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [activeOnly, setActiveOnly] = useState(true);
  const [page, setPage] = useState(0);
  const [adding, setAdding] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const prices = useReferencePrices(activeOnly, page);
  const deactivate = useDeactivateReferencePrice();
  const items = prices.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('pricing.admin.referencePrices.subtitle')}>{t('pricing.admin.referencePrices.title')}</PageTitle>
      {notice ? (
        <p role="status" className="m-text-muted">
          {notice}
        </p>
      ) : null}
      {adding ? (
        <ReferencePriceForm
          onDone={(created) => {
            setAdding(false);
            if (created) setNotice(t('pricing.admin.referencePrices.created'));
          }}
        />
      ) : (
        <p>
          <Button onClick={() => setAdding(true)}>{t('pricing.admin.referencePrices.add')}</Button>
        </p>
      )}
      <CheckboxField
        label={t('pricing.admin.referencePrices.activeOnly')}
        checked={activeOnly}
        onChange={(event) => {
          setActiveOnly(event.target.checked);
          setPage(0);
        }}
      />
      {prices.isLoading ? <Loading /> : null}
      <ErrorAlert error={prices.error ?? deactivate.error} />
      {prices.data && items.length === 0 ? <EmptyState>{t('pricing.admin.referencePrices.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('pricing.admin.referencePrices.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('fields.brand')}</th>
                <th scope="col">{t('fields.model')}</th>
                <th scope="col">{t('fields.year')}</th>
                <th scope="col">{t('fields.mileage')}</th>
                <th scope="col">{t('fields.price')}</th>
                <th scope="col">{t('pricing.admin.referencePrices.sourceName')}</th>
                <th scope="col">{t('pricing.admin.referencePrices.validity')}</th>
                <th scope="col">{t('pricing.admin.referencePrices.loadedBy')}</th>
                <th scope="col">{t('backoffice.columns.status')}</th>
                <th scope="col">{t('backoffice.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <tr key={item.id}>
                  <td>{item.brand}</td>
                  <td>
                    {item.model}
                    {item.versionLabel ? ' ' + item.versionLabel : ''}
                    {item.catalogModelCode ? (
                      <div className="m-text-muted">{item.catalogVersionCode ?? item.catalogModelCode}</div>
                    ) : null}
                  </td>
                  <td>{item.modelYear}</td>
                  <td>
                    {item.mileageMin !== null && item.mileageMax !== null
                      ? format.number(item.mileageMin) + ' – ' + format.number(item.mileageMax)
                      : '—'}
                  </td>
                  <td>{format.price(item.price, item.currency)}</td>
                  <td>
                    {item.sourceName} ({format.date(item.sourceDate)})
                  </td>
                  <td>
                    {format.date(item.validFrom)} – {format.date(item.validUntil)}
                  </td>
                  <td>
                    {item.createdBy} ({format.date(item.createdAt)})
                  </td>
                  <td>
                    <Badge tone={item.active ? 'success' : 'neutral'}>
                      {item.active
                        ? t('pricing.admin.referencePrices.activeYes')
                        : t('pricing.admin.referencePrices.activeNo')}
                    </Badge>
                    {!item.active && item.deactivatedBy ? (
                      <div className="m-text-muted">
                        {t('pricing.admin.referencePrices.retiredBy', {
                          by: item.deactivatedBy,
                          date: format.date(item.deactivatedAt),
                        })}
                      </div>
                    ) : null}
                  </td>
                  <td>
                    {item.active ? (
                      <Button
                        variant="secondary"
                        loading={deactivate.isPending && deactivate.variables === item.id}
                        onClick={() =>
                          deactivate.mutate(item.id, {
                            onSuccess: () => setNotice(t('pricing.admin.referencePrices.deactivated')),
                          })
                        }
                      >
                        {t('pricing.admin.referencePrices.deactivate')}
                      </Button>
                    ) : null}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {prices.data && items.length > 0 ? (
        <Pagination page={prices.data.page} size={prices.data.size} total={prices.data.total} onChange={setPage} />
      ) : null}
    </>
  );
}

function ReferencePriceForm({ onDone }: { onDone: (created: boolean) => void }) {
  const { t } = useTranslation();
  const create = useCreateReferencePrice();
  const currencyOptions = useEnumOptions(CURRENCIES, 'currency');
  const [values, setValues] = useState<FormValues>(EMPTY_FORM);
  const [showErrors, setShowErrors] = useState(false);

  const set = (patch: Partial<FormValues>) => setValues((current) => ({ ...current, ...patch }));
  const missing = (value: string) => (showErrors && value.trim() === '' ? t('validation.required') : undefined);
  const badDate = (value: string) =>
    showErrors && !DATE_PATTERN.test(value) ? t('validation.required') : undefined;

  const year = digits(values.modelYear);
  const price = digits(values.price);
  // Marca, modelo y version del catalogo (add-catalogo-vehiculos, design D7): opcionales; llenan el texto.
  const makes = useCatalogMakes();
  const models = useCatalogModels(values.catalogMake || null);
  const versions = useCatalogVersions(values.catalogModel || null, year ?? null);
  const valid =
    values.brand.trim() !== '' &&
    values.model.trim() !== '' &&
    year !== undefined &&
    price !== undefined &&
    price > 0 &&
    values.sourceName.trim() !== '' &&
    DATE_PATTERN.test(values.sourceDate) &&
    DATE_PATTERN.test(values.validFrom) &&
    DATE_PATTERN.test(values.validUntil);

  return (
    <Card title={t('pricing.admin.referencePrices.add')}>
      <form
        className="m-form"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          setShowErrors(true);
          if (!valid || year === undefined || price === undefined) return;
          const body: CreateReferencePriceRequest = {
            brand: values.brand.trim(),
            model: values.model.trim(),
            modelYear: year,
            versionLabel: values.versionLabel.trim() || undefined,
            mileageMin: digits(values.mileageMin),
            mileageMax: digits(values.mileageMax),
            price,
            currency: values.currency,
            sourceName: values.sourceName.trim(),
            sourceDate: values.sourceDate,
            validFrom: values.validFrom,
            validUntil: values.validUntil,
            notes: values.notes.trim() || undefined,
            catalogModelCode: values.catalogModel || undefined,
            catalogVersionCode: values.catalogModel ? values.catalogVersion || undefined : undefined,
          };
          create.mutate(body, { onSuccess: () => onDone(true) });
        }}
      >
        <p className="m-field__hint">{t('catalog.referencePrice.hint')}</p>
        <SelectField
          label={t('catalog.fields.make')}
          placeholder={t('catalog.referencePrice.noCatalog')}
          options={(makes.data ?? []).map((make) => ({ value: make.code, label: make.name }))}
          value={values.catalogMake}
          onChange={(event) => {
            const make = makes.data?.find((item) => item.code === event.target.value);
            set({ catalogMake: event.target.value, catalogModel: '', catalogVersion: '', brand: make ? make.name : values.brand });
          }}
        />
        {values.catalogMake !== '' ? (
          <SelectField
            label={t('catalog.fields.model')}
            placeholder={t('catalog.referencePrice.noCatalog')}
            options={(models.data ?? []).map((model) => ({ value: model.code, label: model.name }))}
            value={values.catalogModel}
            onChange={(event) => {
              const model = models.data?.find((item) => item.code === event.target.value);
              set({ catalogModel: event.target.value, catalogVersion: '', model: model ? model.name : values.model });
            }}
          />
        ) : null}
        {values.catalogModel !== '' ? (
          <SelectField
            label={t('catalog.fields.versionOptional')}
            placeholder={t('catalog.sell.noVersion')}
            hint={year === undefined ? t('catalog.referencePrice.yearFirst') : undefined}
            options={(versions.data ?? []).map((version) => ({ value: version.code, label: version.name }))}
            value={values.catalogVersion}
            onChange={(event) => {
              const version = versions.data?.find((item) => item.code === event.target.value);
              set({
                catalogVersion: event.target.value,
                versionLabel: version && values.versionLabel.trim() === '' ? version.name : values.versionLabel,
              });
            }}
          />
        ) : null}
        <TextField label={t('fields.brand')} required maxLength={80} value={values.brand} error={missing(values.brand)} onChange={(event) => set({ brand: event.target.value })} />
        <TextField label={t('fields.model')} required maxLength={80} value={values.model} error={missing(values.model)} onChange={(event) => set({ model: event.target.value })} />
        <TextField label={t('fields.year')} required inputMode="numeric" maxLength={4} value={values.modelYear} error={missing(values.modelYear)} onChange={(event) => set({ modelYear: event.target.value })} />
        <TextField label={t('pricing.admin.referencePrices.versionLabel')} maxLength={80} value={values.versionLabel} onChange={(event) => set({ versionLabel: event.target.value })} />
        <TextField label={t('pricing.admin.referencePrices.mileageMin')} inputMode="numeric" value={values.mileageMin} onChange={(event) => set({ mileageMin: event.target.value })} />
        <TextField label={t('pricing.admin.referencePrices.mileageMax')} inputMode="numeric" value={values.mileageMax} onChange={(event) => set({ mileageMax: event.target.value })} />
        <TextField label={t('fields.price')} required inputMode="numeric" value={values.price} error={missing(values.price)} onChange={(event) => set({ price: event.target.value })} />
        <SelectField label={t('fields.currency')} required options={currencyOptions} value={values.currency} onChange={(event) => set({ currency: event.target.value })} />
        <TextField label={t('pricing.admin.referencePrices.sourceName')} required maxLength={200} value={values.sourceName} error={missing(values.sourceName)} onChange={(event) => set({ sourceName: event.target.value })} />
        <TextField type="date" label={t('pricing.admin.referencePrices.sourceDate')} required value={values.sourceDate} error={badDate(values.sourceDate)} onChange={(event) => set({ sourceDate: event.target.value })} />
        <TextField type="date" label={t('pricing.admin.referencePrices.validFrom')} required value={values.validFrom} error={badDate(values.validFrom)} onChange={(event) => set({ validFrom: event.target.value })} />
        <TextField type="date" label={t('pricing.admin.referencePrices.validUntil')} required value={values.validUntil} error={badDate(values.validUntil)} onChange={(event) => set({ validUntil: event.target.value })} />
        <TextAreaField label={t('fields.notes')} maxLength={500} value={values.notes} onChange={(event) => set({ notes: event.target.value })} />
        <ErrorAlert error={create.error} />
        <div className="m-actions">
          <Button type="submit" loading={create.isPending}>
            {t('common.save')}
          </Button>
          <Button type="button" variant="secondary" onClick={() => onDone(false)}>
            {t('pricing.admin.cancel')}
          </Button>
        </div>
      </form>
    </Card>
  );
}
