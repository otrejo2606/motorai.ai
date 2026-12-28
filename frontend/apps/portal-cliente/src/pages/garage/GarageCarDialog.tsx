import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  isGaragePlate,
  normalizeGaragePlate,
  parseTireSize,
  tireSizeCode,
  tireSizeLabel,
  useCatalogMakes,
  useCatalogModels,
  useCreateGarageCar,
  useUpdateGarageCar,
  type GarageCar,
  type SaveGarageCarRequest,
} from '@motoria/api';
import { Button, ComboboxField, Dialog, ErrorAlert, TextField } from '@motoria/ui';

// Formulario de un carro de «Mi Garaje» (add-mi-garaje). Marca y modelo con las listas del catalogo, como en «Vender mi
// carro» (CatalogChoiceCard): lo que no este en la lista se escribe como texto.

/** Valor de la opcion «No esta en la lista». */
export const OTHER = '__other__';

export interface GarageCarDraft {
  plate: string;
  make: string;
  model: string;
  makeText: string;
  modelText: string;
  year: string;
  nickname: string;
  mileage: string;
  /** add-marketplace-accesorios: medida de la llanta, como en el costado (225/55 R18). */
  tireSize: string;
}

export type GarageCarField = 'plate' | 'make' | 'model' | 'year' | 'mileage' | 'tireSize';

export function draftOf(car: GarageCar | null): GarageCarDraft {
  if (!car) return { plate: '', make: '', model: '', makeText: '', modelText: '', year: '', nickname: '', mileage: '', tireSize: '' };
  const make = car.makeCode ?? (car.brand ? OTHER : '');
  const model = car.modelCode ?? (car.model ? OTHER : '');
  return {
    plate: car.plate,
    make,
    model,
    makeText: car.makeCode ? '' : car.brand ?? '',
    modelText: car.modelCode ? '' : car.model ?? '',
    year: car.modelYear === null ? '' : String(car.modelYear),
    nickname: car.nickname ?? '',
    mileage: car.mileage === null ? '' : String(car.mileage),
    tireSize: tireSizeLabel(car.tireSize ?? null),
  };
}

/** Campos con error; la marca y el modelo se eligen de la lista o se escriben. */
export function validateGarageCar(draft: GarageCarDraft, maxYear: number): GarageCarField[] {
  const errors: GarageCarField[] = [];
  if (!isGaragePlate(draft.plate)) errors.push('plate');
  if (draft.make === '' || (draft.make === OTHER && draft.makeText.trim() === '')) errors.push('make');
  if (draft.model === '' || (draft.model === OTHER && draft.modelText.trim() === '')) errors.push('model');
  const year = Number(draft.year);
  if (!/^\d{4}$/.test(draft.year.trim()) || year < 1950 || year > maxYear) errors.push('year');
  if (draft.mileage.trim() !== '') {
    const mileage = Number(draft.mileage);
    if (!/^\d+$/.test(draft.mileage.trim()) || mileage > 2_000_000) errors.push('mileage');
  }
  if (draft.tireSize.trim() !== '' && !parseTireSize(draft.tireSize)) errors.push('tireSize');
  return errors;
}

/** Cuerpo de la solicitud: codigos del catalogo o texto cuando no esta en la lista. */
export function garageCarRequest(draft: GarageCarDraft): SaveGarageCarRequest {
  const makeCode = draft.make !== '' && draft.make !== OTHER ? draft.make : null;
  const modelCode = makeCode && draft.model !== '' && draft.model !== OTHER ? draft.model : null;
  return {
    plate: normalizeGaragePlate(draft.plate),
    makeCode,
    modelCode,
    brand: draft.make === OTHER ? draft.makeText.trim() : null,
    model: draft.model === OTHER ? draft.modelText.trim() : null,
    modelYear: Number(draft.year),
    nickname: draft.nickname.trim() || null,
    mileage: draft.mileage.trim() === '' ? null : Number(draft.mileage),
    tireSize: (() => {
      const size = parseTireSize(draft.tireSize);
      return size ? tireSizeCode(size) : null;
    })(),
  };
}

export function GarageCarDialog({
  car,
  initialPlate,
  onClose,
}: {
  car: GarageCar | null;
  initialPlate?: string;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const [draft, setDraft] = useState<GarageCarDraft>(() => ({
    ...draftOf(car),
    ...(car === null && initialPlate ? { plate: normalizeGaragePlate(initialPlate) } : {}),
  }));
  const [submitted, setSubmitted] = useState(false);
  const create = useCreateGarageCar();
  const update = useUpdateGarageCar();
  const makes = useCatalogMakes();
  const makeCode = draft.make !== '' && draft.make !== OTHER ? draft.make : undefined;
  const models = useCatalogModels(makeCode);
  const maxYear = new Date().getFullYear() + 1;
  const errors = validateGarageCar(draft, maxYear);
  const fieldError = (field: GarageCarField) =>
    submitted && errors.includes(field) ? t('garage.form.errors.' + field, { max: maxYear }) : undefined;
  const change = (patch: Partial<GarageCarDraft>) => setDraft((current) => ({ ...current, ...patch }));
  const other = { value: OTHER, label: t('garage.form.notInList') };
  const makeOptions = [...(makes.data ?? []).map((make) => ({ value: make.code, label: make.name })), other];
  const modelOptions =
    draft.make === OTHER ? [other] : [...(models.data ?? []).map((model) => ({ value: model.code, label: model.name })), other];
  const mutation = car ? update : create;

  const submit = () => {
    setSubmitted(true);
    if (errors.length > 0) return;
    const body = garageCarRequest(draft);
    if (car) update.mutate({ id: car.id, body }, { onSuccess: onClose });
    else create.mutate(body, { onSuccess: onClose });
  };

  return (
    <Dialog
      open
      title={car ? t('garage.form.titleEdit') : t('garage.form.titleNew')}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button onClick={submit} loading={mutation.isPending}>
            {t('garage.form.save')}
          </Button>
        </>
      }
    >
      <form
        className="m-form"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          submit();
        }}
      >
        <TextField
          label={t('garage.form.plate')}
          hint={t('garage.form.plateHint')}
          autoComplete="off"
          autoCapitalize="characters"
          maxLength={20}
          required
          value={draft.plate}
          error={fieldError('plate')}
          onChange={(event) => change({ plate: event.target.value })}
        />
        <ErrorAlert error={makes.error} />
        <ComboboxField
          label={t('garage.form.make')}
          placeholder={t('combobox.placeholder')}
          options={makeOptions}
          required
          value={draft.make}
          error={fieldError('make')}
          onChange={(event) => change({ make: event.target.value, model: '', modelText: '' })}
        />
        {draft.make === OTHER ? (
          <TextField
            label={t('garage.form.makeText')}
            maxLength={80}
            value={draft.makeText}
            onChange={(event) => change({ makeText: event.target.value })}
          />
        ) : null}
        <ComboboxField
          label={t('garage.form.model')}
          placeholder={t('combobox.placeholder')}
          options={modelOptions}
          required
          value={draft.model}
          disabled={draft.make === ''}
          disabledHint={t('combobox.makeFirst')}
          error={fieldError('model')}
          onChange={(event) => change({ model: event.target.value })}
        />
        {draft.model === OTHER ? (
          <TextField
            label={t('garage.form.modelText')}
            maxLength={120}
            value={draft.modelText}
            onChange={(event) => change({ modelText: event.target.value })}
          />
        ) : null}
        <TextField
          label={t('garage.form.year')}
          inputMode="numeric"
          maxLength={4}
          required
          value={draft.year}
          error={fieldError('year')}
          onChange={(event) => change({ year: event.target.value })}
        />
        <TextField
          label={t('garage.form.nickname')}
          hint={t('garage.form.nicknameHint')}
          maxLength={40}
          value={draft.nickname}
          onChange={(event) => change({ nickname: event.target.value })}
        />
        <TextField
          label={t('garage.form.mileage')}
          inputMode="numeric"
          maxLength={7}
          value={draft.mileage}
          error={fieldError('mileage')}
          onChange={(event) => change({ mileage: event.target.value })}
        />
        <TextField
          label={t('garage.form.tireSize')}
          hint={t('garage.form.tireSizeHint')}
          maxLength={14}
          placeholder="225/55 R18"
          value={draft.tireSize}
          error={fieldError('tireSize')}
          onChange={(event) => change({ tireSize: event.target.value })}
        />
        <ErrorAlert error={mutation.error} />
      </form>
    </Dialog>
  );
}
