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
import { Alert, Button, Card, ComboboxField, ErrorAlert, TextField } from '@motoria/ui';

// Marca, modelo y version del catalogo en el portal de venta (add-catalogo-vehiculos, design D4). Listas dependientes:
// la version es opcional y se filtra por el anio del vehiculo. Si el registro (Credid) ya coincidio, llegan elegidas;
// cuando el registro se consulte despues y coincida, sus codigos reemplazan esta eleccion. Lo que no este en las listas
// se escribe como texto y queda pendiente para el ADMIN: nunca impide publicar.

/** Valor de la opcion «No esta en la lista». */
export const OTHER = '__other__';

export interface Choice {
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

export const EMPTY_CHOICE: Choice = { make: '', model: '', version: '', makeText: '', modelText: '', versionText: '' };

/** Cuerpo de PUT /listings/{id}/catalog para una eleccion. */
export function catalogBody(choice: Choice): ListingCatalogRequest {
  const makeCode = code(choice.make);
  const modelCode = code(choice.model);
  return {
    makeCode: makeCode,
    modelCode: makeCode ? modelCode : undefined,
    versionCode: makeCode && modelCode ? code(choice.version) : undefined,
    makeText: text(choice.make, choice.makeText),
    modelText: text(choice.model, choice.modelText),
    versionText: text(choice.version, choice.versionText),
  };
}

/** Compara nombres de marca o modelo sin tildes, mayusculas, espacios ni guiones. */
export function sameName(a: string, b: string): boolean {
  const normalize = (value: string) =>
    value
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replace(/[^a-zA-Z0-9]/g, '')
      .toUpperCase();
  return normalize(a) !== '' && normalize(a) === normalize(b);
}

/**
 * Marca, modelo y version en un solo lugar para el borrador que todavia no tiene datos del registro: el vendedor los
 * elige una vez del catalogo (o «No esta en la lista» y lo escribe) y de ahi salen tanto el texto declarado como los
 * codigos del catalogo. `brand` y `model` son el texto ya guardado o importado, para proponer la opcion que coincide.
 */
export function CatalogIdentityFields({
  choice,
  onChange,
  brand,
  model,
  year,
  disabled,
  brandError,
  modelError,
}: {
  choice: Choice;
  /**
   * Recibe la eleccion nueva y los nombres de marca y modelo que le corresponden (texto declarado). `auto` indica que
   * no la hizo el vendedor: es la propuesta a partir del texto ya guardado, y no cuenta como cambio sin guardar.
   */
  onChange: (choice: Choice, names: { brand: string; model: string }, auto?: boolean) => void;
  brand: string;
  model: string;
  year: number | null;
  disabled?: boolean;
  brandError?: string;
  modelError?: string;
}) {
  const { t } = useTranslation();
  const makes = useCatalogMakes();
  const makeCode = code(choice.make);
  const modelCode = code(choice.model);
  const models = useCatalogModels(makeCode);
  const versions = useCatalogVersions(modelCode, year);
  // «No está en la lista» queda siempre al final, aunque lo escrito no coincida con ninguna marca.
  const other = { value: OTHER, label: t('catalog.sell.notInList'), pinned: true };
  const makeOptions = [...(makes.data ?? []).map((make) => ({ value: make.code, label: make.name })), other];
  const modelOptions = [...(models.data ?? []).map((item) => ({ value: item.code, label: item.name })), other];
  const versionOptions = [...(versions.data ?? []).map((version) => ({ value: version.code, label: version.name })), other];

  const names = (next: Choice) => ({
    brand: next.make === OTHER ? next.makeText.trim() : ((makes.data ?? []).find((make) => make.code === next.make)?.name ?? ''),
    model: next.model === OTHER ? next.modelText.trim() : ((models.data ?? []).find((item) => item.code === next.model)?.name ?? ''),
  });
  const change = (patch: Partial<Choice>) => {
    const next = { ...choice, ...patch };
    onChange(next, names(next));
  };

  // Texto ya guardado o importado sin codigo del catalogo: se propone la marca (y luego el modelo) que coincide; si no
  // hay coincidencia queda como «No esta en la lista» con ese texto. No pisa una eleccion ya hecha.
  const makesData = makes.data;
  const modelsData = models.data;
  useEffect(() => {
    if (choice.make !== '' || brand === '' || !makesData) return;
    const match = makesData.find((make) => sameName(make.name, brand));
    const next: Choice = match
      ? { ...choice, make: match.code }
      : { ...choice, make: OTHER, makeText: brand, model: model ? OTHER : '', modelText: model };
    onChange(next, { brand: match?.name ?? brand, model }, true);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [makesData, brand, choice.make]);
  useEffect(() => {
    if (choice.model !== '' || model === '' || !makeCode || !modelsData) return;
    const match = modelsData.find((item) => sameName(item.name, model));
    const next: Choice = match ? { ...choice, model: match.code } : { ...choice, model: OTHER, modelText: model };
    onChange(next, { brand, model: match?.name ?? model }, true);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [modelsData, model, choice.model, makeCode]);

  return (
    <>
      <ErrorAlert error={makes.error} />
      <ComboboxField
        label={t('catalog.fields.make')}
        placeholder={t('combobox.placeholder')}
        options={makeOptions}
        value={choice.make}
        required
        disabled={disabled}
        error={choice.make === OTHER ? undefined : brandError}
        onChange={(event) =>
          change({ make: event.target.value, makeText: '', model: '', version: '', modelText: '', versionText: '' })
        }
      />
      {choice.make === OTHER ? (
        <TextField
          label={t('catalog.sell.makeText')}
          hint={t('catalog.sell.pendingHint')}
          maxLength={80}
          required
          value={choice.makeText}
          disabled={disabled}
          error={brandError}
          onChange={(event) => change({ makeText: event.target.value })}
        />
      ) : null}
      <ComboboxField
        label={t('catalog.fields.model')}
        placeholder={t('combobox.placeholder')}
        options={choice.make === OTHER ? [other] : modelOptions}
        value={choice.model}
        required
        disabled={disabled || choice.make === ''}
        disabledHint={choice.make === '' ? t('catalog.sell.makeFirst') : undefined}
        error={choice.model === OTHER ? undefined : modelError}
        onChange={(event) => change({ model: event.target.value, modelText: '', version: '', versionText: '' })}
      />
      {choice.model === OTHER ? (
        <TextField
          label={t('catalog.sell.modelText')}
          hint={t('catalog.sell.pendingHint')}
          maxLength={80}
          required
          value={choice.modelText}
          disabled={disabled}
          error={modelError}
          onChange={(event) => change({ modelText: event.target.value })}
        />
      ) : null}
      <ComboboxField
        label={t('catalog.fields.versionOptional')}
        placeholder={t('catalog.sell.noVersion')}
        hint={year && choice.model !== '' ? t('catalog.sell.versionYearHint', { year }) : undefined}
        options={choice.model === OTHER ? [other] : versionOptions}
        value={choice.version}
        disabled={disabled || choice.model === ''}
        disabledHint={choice.model === '' ? t('combobox.modelFirst') : undefined}
        onChange={(event) => change({ version: event.target.value, versionText: '' })}
      />
      {choice.version === OTHER ? (
        <TextField
          label={t('catalog.sell.versionText')}
          hint={t('catalog.sell.pendingHint')}
          maxLength={120}
          value={choice.versionText}
          disabled={disabled}
          onChange={(event) => change({ versionText: event.target.value })}
        />
      ) : null}
    </>
  );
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

  // «No está en la lista» queda siempre al final, aunque lo escrito no coincida con ninguna marca.
  const other = { value: OTHER, label: t('catalog.sell.notInList'), pinned: true };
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
        <ComboboxField
          label={t('catalog.fields.make')}
          placeholder={t('combobox.placeholder')}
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
        <ComboboxField
          label={t('catalog.fields.model')}
          placeholder={t('combobox.placeholder')}
          options={choice.make === OTHER ? [other] : modelOptions}
          value={choice.model}
          disabled={!editable || choice.make === ''}
          disabledHint={choice.make === '' ? t('combobox.makeFirst') : undefined}
          onChange={(event) => change({ model: event.target.value, version: '', versionText: '' })}
        />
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
        <ComboboxField
          label={t('catalog.fields.versionOptional')}
          placeholder={t('catalog.sell.noVersion')}
          hint={listing.modelYear && choice.model !== '' ? t('catalog.sell.versionYearHint', { year: listing.modelYear }) : undefined}
          options={choice.model === OTHER ? [other] : versionOptions}
          value={choice.version}
          disabled={!editable || choice.model === ''}
          disabledHint={choice.model === '' ? t('combobox.modelFirst') : undefined}
          onChange={(event) => change({ version: event.target.value })}
        />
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
