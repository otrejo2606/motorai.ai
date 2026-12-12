import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  useCatalogMakes,
  useCatalogModels,
  useCatalogVersions,
  useSaveListingCatalog,
  useVinSuggestion,
  type ListingCatalogRequest,
  type ListingDetail,
} from '@motoria/api';
import { Alert, Button, Card, ErrorAlert, SelectField, TextField } from '@motoria/ui';

// Marca, modelo y version del catalogo en el portal de venta (add-catalogo-vehiculos, design D4). Listas dependientes:
// la version es opcional y se filtra por el anio del vehiculo. Si el registro (Credid) ya coincidio, llegan elegidas;
// cuando el registro se consulte despues y coincida, sus codigos reemplazan esta eleccion. Lo que no este en las listas
// se escribe como texto y queda pendiente para el ADMIN: nunca impide publicar.

/** Valor de la opcion «No esta en la lista». */
const OTHER = '__other__';

interface Choice {
  make: string;
  model: string;
  version: string;
  makeText: string;
  modelText: string;
  versionText: string;
}

function initialChoice(listing: ListingDetail): Choice {
  return {
    make: listing.catalog?.makeCode ?? '',
    model: listing.catalog?.modelCode ?? '',
    version: listing.catalog?.versionCode ?? '',
    makeText: '',
    modelText: '',
    versionText: '',
  };
}

function code(value: string): string | undefined {
  return value === '' || value === OTHER ? undefined : value;
}

function text(selected: string, value: string): string | undefined {
  return selected === OTHER && value.trim() !== '' ? value.trim() : undefined;
}

export function CatalogChoiceCard({ listing, editable }: { listing: ListingDetail; editable: boolean }) {
  const { t } = useTranslation();
  const [choice, setChoice] = useState<Choice>(() => initialChoice(listing));
  const [saved, setSaved] = useState(false);
  const save = useSaveListingCatalog();

  useEffect(() => {
    setChoice(initialChoice(listing));
  }, [listing.id, listing.catalog?.makeCode, listing.catalog?.modelCode, listing.catalog?.versionCode]);

  const makes = useCatalogMakes();
  const makeCode = code(choice.make);
  const modelCode = code(choice.model);
  const models = useCatalogModels(makeCode);
  const versions = useCatalogVersions(modelCode, listing.modelYear);
  const vin = listing.vehicle?.attributes.find((attribute) => attribute.key === 'VIN')?.value ?? null;
  const vinSuggestion = useVinSuggestion(vin, makeCode);

  const other = { value: OTHER, label: t('catalog.sell.notInList') };
  const makeOptions = [...(makes.data ?? []).map((make) => ({ value: make.code, label: make.name })), other];
  const modelOptions = [...(models.data ?? []).map((model) => ({ value: model.code, label: model.name })), other];
  const versionOptions = [
    ...(versions.data ?? []).map((version) => ({
      value: version.code,
      label:
        version.name +
        ' (' +
        (version.yearTo !== null && version.yearTo !== version.yearFrom
          ? version.yearFrom + '-' + version.yearTo
          : String(version.yearFrom)) +
        ')',
    })),
    other,
  ];

  const change = (patch: Partial<Choice>) => {
    setSaved(false);
    setChoice((current) => ({ ...current, ...patch }));
  };

  const suggestedMakes = vinSuggestion.data?.makes ?? [];
  const vinMismatch = Boolean(makeCode) && vinSuggestion.data?.makeConsistent === false;

  const persist = () => {
    const body: ListingCatalogRequest = {
      makeCode: makeCode,
      modelCode: makeCode ? modelCode : undefined,
      versionCode: makeCode && modelCode ? code(choice.version) : undefined,
      makeText: text(choice.make, choice.makeText),
      modelText: text(choice.model, choice.modelText),
      versionText: text(choice.version, choice.versionText),
    };
    save.mutate({ listingId: listing.id, body }, { onSuccess: () => setSaved(true) });
  };

  const registryText = [listing.brand, listing.model].filter(Boolean).join(' ');

  return (
    <Card title={t('catalog.sell.title')}>
      <p>{t('catalog.sell.body')}</p>
      {registryText !== '' ? (
        <p className="m-field__hint">
          {listing.catalog?.modelCode
            ? t('catalog.sell.registryMatched', { text: registryText })
            : t('catalog.sell.registryText', { text: registryText })}
        </p>
      ) : null}
      <ErrorAlert error={makes.error} />
      <div className="m-form-grid">
        <SelectField
          label={t('catalog.fields.make')}
          placeholder={t('common.select')}
          options={makeOptions}
          value={choice.make}
          disabled={!editable}
          onChange={(event) =>
            change({ make: event.target.value, model: '', version: '', modelText: '', versionText: '' })
          }
        />
        {choice.make === OTHER ? (
          <TextField
            label={t('catalog.sell.makeText')}
            hint={t('catalog.sell.pendingHint')}
            maxLength={80}
            value={choice.makeText}
            disabled={!editable}
            onChange={(event) => change({ makeText: event.target.value })}
          />
        ) : null}
        {choice.make !== '' ? (
          <SelectField
            label={t('catalog.fields.model')}
            placeholder={t('common.select')}
            options={choice.make === OTHER ? [other] : modelOptions}
            value={choice.model}
            disabled={!editable}
            onChange={(event) => change({ model: event.target.value, version: '', versionText: '' })}
          />
        ) : null}
        {choice.model === OTHER ? (
          <TextField
            label={t('catalog.sell.modelText')}
            hint={t('catalog.sell.pendingHint')}
            maxLength={120}
            value={choice.modelText}
            disabled={!editable}
            onChange={(event) => change({ modelText: event.target.value })}
          />
        ) : null}
        {choice.model !== '' ? (
          <SelectField
            label={t('catalog.fields.versionOptional')}
            placeholder={t('catalog.sell.noVersion')}
            hint={listing.modelYear ? t('catalog.sell.versionYearHint', { year: listing.modelYear }) : undefined}
            options={choice.model === OTHER ? [other] : versionOptions}
            value={choice.version}
            disabled={!editable}
            onChange={(event) => change({ version: event.target.value })}
          />
        ) : null}
        {choice.version === OTHER ? (
          <TextField
            label={t('catalog.sell.versionText')}
            hint={t('catalog.sell.pendingHint')}
            maxLength={120}
            value={choice.versionText}
            disabled={!editable}
            onChange={(event) => change({ versionText: event.target.value })}
          />
        ) : null}
      </div>
      {!makeCode && suggestedMakes.length > 0 ? (
        <Alert tone="info" title={t('catalog.sell.vinSuggests')}>
          <div className="m-actions">
            {suggestedMakes.map((make) => (
              <Button
                key={make.code}
                variant="secondary"
                disabled={!editable}
                onClick={() => change({ make: make.code, model: '', version: '', makeText: '' })}
              >
                {make.name}
              </Button>
            ))}
          </div>
        </Alert>
      ) : null}
      {vinMismatch ? (
        <Alert tone="warning" title={t('catalog.sell.vinMismatch')}>
          <p>{t('catalog.sell.vinMismatchBody')}</p>
        </Alert>
      ) : null}
      <ErrorAlert error={save.error} />
      {saved ? <Alert tone="success" title={t('catalog.sell.saved')} /> : null}
      <div className="m-actions">
        <Button variant="secondary" onClick={persist} loading={save.isPending} disabled={!editable}>
          {t('catalog.sell.save')}
        </Button>
      </div>
    </Card>
  );
}
