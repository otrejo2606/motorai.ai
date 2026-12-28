import { useEffect, useRef, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import {
  useSaveListingCatalog,
  CURRENCIES,
  FUELS,
  PROVINCES,
  TRANSMISSIONS,
  VEHICLE_CONDITIONS,
  NEW_MAX_MILEAGE_KM,
  VEHICLE_STOCKS,
  useCopySuggestion,
  useDeclareListingVehicle,
  useListing,
  useSaveListing,
  type ListingCategory,
  type ListingDetail,
} from '@motoria/api';
import {
  Alert,
  Button,
  Card,
  CheckboxField,
  ErrorAlert,
  Loading,
  SaveStatus,
  SelectField,
  TextAreaField,
  TextField,
  UnsavedChangesGuard,
  saveStateOf,
  useEnumOptions,
  useFieldError,
  useRoles,
} from '@motoria/ui';
import { DEALER_ROLES, appConfig, oidcSettings } from '../../config';
import { CatalogChoiceCard, CatalogIdentityFields, EMPTY_CHOICE, catalogBody, type Choice } from './CatalogChoiceCard';
import type { LeaveGuard, WizardProps } from './wizard';
import { takeImportPrefill } from './importPrefill';
import { PlaceSelects } from '../../components/location/PlaceSelects';

// zod 4: un solo «error» que distingue el campo vacio (undefined) del valor que no es numero.
const requiredNumber = {
  error: (issue: { input?: unknown }) => (issue.input === undefined ? 'validation.required' : 'validation.number'),
};

// Titulo y descripcion pueden ir vacios mientras el anuncio es borrador (D9.1 punto 6);
// se exigen al enviarlo a revision (el backend responde LISTING_CONTENT_INCOMPLETE).
const dataSchema = z.object({
  price: z.number(requiredNumber).positive('validation.positive').max(10000000000, 'validation.tooLarge'),
  currency: z.enum(CURRENCIES, { error: () => 'validation.required' }),
  mileage: z.number(requiredNumber).int('validation.integer').min(0, 'validation.min0').max(2000000, 'validation.tooLarge'),
  province: z.enum(PROVINCES, { error: () => 'validation.required' }),
  transmission: z.enum(TRANSMISSIONS, { error: () => 'validation.required' }),
  maintenanceHistory: z.string().trim().max(2000, 'validation.tooLong'),
  negotiable: z.boolean(),
  // Condiciones de venta declaradas (add-busqueda-dinamica): vacio = no declarado.
  acceptsTradeIn: z.enum(['', 'YES', 'NO']),
  condition: z.union([z.enum(VEHICLE_CONDITIONS), z.literal('')]),
  stock: z.enum(VEHICLE_STOCKS),
  title: z.string().trim().max(120, 'validation.tooLong'),
  description: z.string().trim().max(1024, 'validation.tooLong'),
  // add-publicacion-pagada: datos del vehiculo declarados; el registro los confirma despues del pago.
  brand: z.string().trim().max(80, 'validation.tooLong'),
  model: z.string().trim().max(80, 'validation.tooLong'),
  modelYear: z.union([
    z.nan(),
    z.number().int('validation.integer').min(1950, 'validation.outOfRange').max(2100, 'validation.outOfRange'),
  ]),
  fuel: z.union([z.enum(FUELS), z.literal('')]),
  // add-ubicacion-cercania: canton y distrito de la provincia; vacio = no elegido.
  cantonCode: z.string(),
  districtCode: z.string(),
});

type DataValues = z.infer<typeof dataSchema>;

function tradeInValue(value: boolean | null | undefined): DataValues['acceptsTradeIn'] {
  if (value === true) return 'YES';
  if (value === false) return 'NO';
  return '';
}

function toFormValues(listing: ListingDetail): Partial<DataValues> {
  return {
    acceptsTradeIn: tradeInValue(listing.acceptsTradeIn),
    condition: listing.condition ?? '',
    stock: listing.stock ?? 'USED',
    price: listing.price,
    currency: listing.currency === 'USD' ? 'USD' : 'CRC',
    mileage: listing.mileage ?? undefined,
    province: listing.province ?? undefined,
    transmission: listing.transmission ?? undefined,
    maintenanceHistory: listing.maintenanceHistory ?? '',
    negotiable: listing.negotiable,
    title: listing.title ?? '',
    description: listing.description ?? '',
    brand: listing.brand ?? '',
    model: listing.model ?? '',
    modelYear: listing.modelYear ?? Number.NaN,
    fuel: listing.fuel ?? '',
    cantonCode: listing.place?.cantonCode ?? '',
    districtCode: listing.place?.districtCode ?? '',
  };
}

export function DeclaredDataStep({ vehicleId, listingId, category, go, registerLeaveGuard }: WizardProps) {
  const { t, i18n } = useTranslation();
  const fieldError = useFieldError();
  const listing = useListing(listingId);
  const save = useSaveListing();
  const copy = useCopySuggestion();
  const declare = useDeclareListingVehicle();
  const saveCatalog = useSaveListingCatalog();
  // Marca, modelo y version se eligen una sola vez (catalogo); de ahi salen el texto declarado y los codigos.
  const [choice, setChoice] = useState<Choice>(EMPTY_CHOICE);
  const [saved, setSaved] = useState(false);
  const [suggested, setSuggested] = useState(false);
  const [invalidOnLeave, setInvalidOnLeave] = useState(false);
  // La guarda de salida se rearma en cada render con los valores del momento; el indicador de pasos llama a la del ref.
  const leaveRef = useRef<LeaveGuard>(() => Promise.resolve(true));
  useEffect(() => {
    if (!registerLeaveGuard) return undefined;
    registerLeaveGuard(() => leaveRef.current());
    return () => registerLeaveGuard(null);
  }, [registerLeaveGuard]);

  const provinceOptions = useEnumOptions(PROVINCES, 'province');
  const transmissionOptions = useEnumOptions(TRANSMISSIONS, 'transmission');
  const currencyOptions = useEnumOptions(CURRENCIES, 'currency');
  const conditionOptions = useEnumOptions(VEHICLE_CONDITIONS, 'condition');
  const roles = useRoles(oidcSettings.rolesClaim);
  const isDealer = DEALER_ROLES.some((role) => roles.includes(role));
  const fuelOptions = useEnumOptions(FUELS, 'fuel');
  const tradeInOptions = [
    { value: 'YES', label: t('common.yes') },
    { value: 'NO', label: t('common.no') },
  ];

  // El cantón es obligatorio en un anuncio NUEVO y cuando cambia la provincia; en un anuncio existente sin cantón
  // (anterior a la regla) solo se avisa. El resolver lee la regla del render actual a través de este ref.
  const cantonRequiredRef = useRef(true);
  const { register, handleSubmit, formState, setValue, reset, watch } = useForm<DataValues>({
    resolver: async (values, context, options) => {
      const result = await zodResolver(dataSchema)(values, context, options);
      if (cantonRequiredRef.current && !values.cantonCode) {
        return {
          values: {},
          errors: {
            ...result.errors,
            cantonCode: { type: 'required', message: 'errors.LISTING_CANTON_REQUIRED' },
          },
        };
      }
      return result;
    },
    defaultValues: {
      currency: appConfig.currency,
      maintenanceHistory: '',
      negotiable: false,
      acceptsTradeIn: '',
      condition: '',
      stock: 'USED',
      title: '',
      description: '',
      brand: '',
      model: '',
      modelYear: Number.NaN,
      fuel: '',
      cantonCode: '',
      districtCode: '',
    },
  });

  // Borrador nuevo: lo que se detecto en el texto pegado en el primer paso (add-captacion-mercado, design D6).
  const [imported, setImported] = useState(false);
  useEffect(() => {
    if (listingId) return;
    const prefill = takeImportPrefill();
    const entries = Object.entries(prefill) as [keyof DataValues, DataValues[keyof DataValues]][];
    for (const [key, value] of entries) setValue(key, value, { shouldDirty: true });
    if (entries.length > 0) setImported(true);
  }, [listingId, setValue]);

  // Al retomar un borrador, el dueno obtiene su anuncio completo con GET /listings/{id} (D9.1 punto 2).
  const loaded = listing.data;
  useEffect(() => {
    if (loaded) reset(toFormValues(loaded));
  }, [loaded, reset]);
  const loadedId = loaded?.id;
  const loadedMake = loaded?.catalog?.makeCode ?? '';
  const loadedModel = loaded?.catalog?.modelCode ?? '';
  const loadedVersion = loaded?.catalog?.versionCode ?? '';
  useEffect(() => {
    setChoice({ ...EMPTY_CHOICE, make: loadedMake, model: loadedModel, version: loadedVersion });
  }, [loadedId, loadedMake, loadedModel, loadedVersion]);

  const dirty = formState.isDirty;
  // Salir con cambios sin guardar (enlaces, Atras/Adelante, cerrar o recargar): lo cubre UnsavedChangesGuard, abajo.

  if (!vehicleId) return null;
  if (listingId && listing.isLoading) return <Loading />;

  // Datos de la ficha que el backend copia del vehiculo; no se declaran.
  const editable = !loaded || loaded.status === 'DRAFT' || loaded.status === 'REJECTED';
  const provinceNow = watch('province');
  const cantonRequired = !loaded || (loaded.province ?? undefined) !== provinceNow;
  cantonRequiredRef.current = editable && cantonRequired;
  const missingCanton = editable && Boolean(loaded) && !cantonRequired && !watch('cantonCode');
  // Con la ficha registral verificada mandan los datos oficiales; si no, el vendedor los declara.
  // Sin datos registrales propios (registryDataVisible false) el vendedor declara marca, modelo y ano.
  const vehicleVerified =
    loaded?.vehicle?.status === 'REGISTRY_VERIFIED' && loaded.vehicle.registryDataVisible !== false;
  // Un solo lugar para marca y modelo mientras el borrador se puede editar y el registro aun no manda: el selector del
  // catalogo. Un anuncio rechazado conserva los campos de texto (su eleccion del catalogo ya no se puede cambiar).
  const unifiedIdentity = !vehicleVerified && (!loaded || loaded.status === 'DRAFT');

  // Sin el bloque equipment: el backend conserva el equipamiento declarado en el paso siguiente (add-caracteristicas-vehiculo).
  // acceptsTradeIn y condition viajan siempre: el PUT las reemplaza (null = no declarado).
  /** Guarda el anuncio y los datos declarados del vehiculo; devuelve el id del anuncio, o undefined si fallo. */
  const saveValues = async (values: DataValues): Promise<string | undefined> => {
    setSaved(false);
    const { acceptsTradeIn, condition, brand, model, modelYear, fuel, stock, cantonCode, districtCode, ...rest } = values;
    try {
      const detail = await save.mutateAsync({
        id: listingId,
        body: {
          ...rest,
          vehicleId,
          // Carro, moto, cuadraciclo o casa rodante: lo elige el vendedor en el primer paso (add-motos-cuadraciclos,
          // add-casas-rodantes).
          category: editable ? ((category as ListingCategory | undefined) ?? loaded?.category ?? 'CAR') : undefined,
          acceptsTradeIn: acceptsTradeIn === '' ? null : acceptsTradeIn === 'YES',
          condition: condition === '' ? null : condition,
          // add-atajos-agencia-premium: solo una agencia marca Nuevo; los particulares siempre publican usado.
          stock: isDealer ? stock : undefined,
          // add-ubicacion-cercania: solo el canton (y distrito); vacio conserva el guardado si la provincia no cambia.
          cantonCode: cantonCode || null,
          districtCode: cantonCode && districtCode ? districtCode : null,
        },
      });
      const id = detail?.id ?? listingId;
      if (id && !vehicleVerified) {
        await declare.mutateAsync({
          listingId: id,
          body: {
            brand: brand || null,
            model: model || null,
            modelYear: Number.isNaN(modelYear) ? null : modelYear,
            fuel: fuel === '' ? null : fuel,
          },
        });
        // La misma eleccion guarda los codigos del catalogo (o el texto pendiente si no estaba en la lista).
        if (unifiedIdentity && choice.make !== '') {
          await saveCatalog.mutateAsync({ listingId: id, body: catalogBody(choice) });
        }
      }
      // Lo guardado pasa a ser el estado limpio del formulario: la guarda ya no vuelve a guardar.
      reset(values);
      setSaved(true);
      setSuggested(false);
      setInvalidOnLeave(false);
      return id ?? undefined;
    } catch {
      return undefined;
    }
  };

  const persist = async (values: DataValues, next: boolean) => {
    const id = await saveValues(values);
    if (id) go(next ? 'photos' : 'data', { listingId: id });
  };

  // Guarda de salida (igual que equipamiento y condiciones de venta): sin cambios, o si el anuncio no se puede editar,
  // se sale sin mas. Con cambios se validan y se guardan; con un error de validacion o de guardado el asistente se queda.
  // Un borrador que todavia no existe no se crea al salir: se pide confirmar que se descarta lo escrito.
  leaveRef.current = async () => {
    if (!editable || !dirty) return true;
    if (!listingId) return window.confirm(t('sell.data.discardNew'));
    let ok = false;
    await handleSubmit(
      async (values) => {
        ok = Boolean(await saveValues(values));
      },
      () => setInvalidOnLeave(true),
    )();
    return ok;
  };

  // Salir de la pagina con cambios (UnsavedChangesGuard → «Guardar y salir»): valida y guarda; un borrador que aun no
  // existe se crea, asi lo escrito queda en «Mis anuncios».
  const saveBeforeExit = async (): Promise<boolean> => {
    let ok = false;
    await handleSubmit(
      async (values) => {
        ok = Boolean(await saveValues(values));
      },
      () => setInvalidOnLeave(true),
    )();
    return ok;
  };

  const suggest = () => {
    if (!listingId) return;
    copy.mutate(
      { listingId, language: i18n.language },
      {
        onSuccess: (suggestion) => {
          setValue('title', suggestion.title, { shouldDirty: true, shouldValidate: true });
          setValue('description', suggestion.description, { shouldDirty: true, shouldValidate: true });
          setSuggested(true);
        },
      },
    );
  };

  return (
    <form className="m-form" noValidate onSubmit={handleSubmit((values) => void persist(values, true))}>
      <UnsavedChangesGuard when={dirty && editable} onSave={saveBeforeExit} />
      <ErrorAlert error={listing.error} />
      {!editable && loaded ? (
        <Alert tone="info" title={t('sell.data.notEditable', { status: t('listingStatus.' + loaded.status) })} />
      ) : null}
      {imported ? <Alert tone="info" title={t('market.import.applied')} /> : null}
      {!vehicleVerified ? (
        <Card title={t('sell.data.vehicleTitle')}>
          <p>{t('sell.data.vehicleBody')}</p>
          <div className="m-form-grid">
            {unifiedIdentity ? (
              <CatalogIdentityFields
                choice={choice}
                brand={watch('brand')}
                model={watch('model')}
                year={Number.isNaN(watch('modelYear')) ? null : watch('modelYear')}
                brandError={fieldError(formState.errors.brand)}
                modelError={fieldError(formState.errors.model)}
                onChange={(next, names, auto) => {
                  setChoice(next);
                  if (!auto) setSaved(false);
                  setValue('brand', names.brand, { shouldDirty: !auto });
                  setValue('model', names.model, { shouldDirty: !auto });
                }}
              />
            ) : (
              <>
                <TextField
                  label={t('fields.brand')}
                  required
                  error={fieldError(formState.errors.brand)}
                  {...register('brand')}
                />
                <TextField
                  label={t('fields.model')}
                  required
                  error={fieldError(formState.errors.model)}
                  {...register('model')}
                />
              </>
            )}
            <TextField
              label={t('fields.year')}
              type="number"
              inputMode="numeric"
              min={1950}
              required
              error={fieldError(formState.errors.modelYear)}
              {...register('modelYear', { valueAsNumber: true })}
            />
            <SelectField
              label={t('fields.fuel')}
              placeholder={t('common.select')}
              options={fuelOptions}
              error={fieldError(formState.errors.fuel)}
              {...register('fuel')}
            />
          </div>
        </Card>
      ) : null}
      <Card title={t('sell.data.title')}>
        <p>{t('sell.data.body')}</p>
        <div className="m-form-grid">
          <TextField
            label={t('sell.data.price')}
            type="number"
            inputMode="numeric"
            min={0}
            required
            error={fieldError(formState.errors.price)}
            {...register('price', { valueAsNumber: true })}
          />
          <SelectField
            label={t('sell.data.currency')}
            options={currencyOptions}
            required
            error={fieldError(formState.errors.currency)}
            {...register('currency')}
          />
          <TextField
            label={t('sell.data.mileage')}
            type="number"
            inputMode="numeric"
            min={0}
            required
            error={fieldError(formState.errors.mileage)}
            {...register('mileage', { valueAsNumber: true })}
          />
          <SelectField
            label={t('sell.data.province')}
            placeholder={t('common.select')}
            options={provinceOptions}
            required
            error={fieldError(formState.errors.province)}
            {...register('province', {
              // add-ubicacion-cercania: otra provincia limpia el canton y el distrito.
              onChange: () => {
                setValue('cantonCode', '', { shouldDirty: true });
                setValue('districtCode', '', { shouldDirty: true });
              },
            })}
          />
          <PlaceSelects
            hideProvince
            cantonRequired={editable && cantonRequired}
            cantonError={fieldError(formState.errors.cantonCode)}
            cantonHint={t('location.sellHint')}
            value={{ province: watch('province') ?? '', cantonCode: watch('cantonCode'), districtCode: watch('districtCode') }}
            onChange={(next) => {
              setValue('cantonCode', next.cantonCode, { shouldDirty: true, shouldValidate: formState.isSubmitted });
              setValue('districtCode', next.districtCode, { shouldDirty: true });
            }}
          />
          <SelectField
            label={t('sell.data.transmission')}
            placeholder={t('common.select')}
            options={transmissionOptions}
            required
            error={fieldError(formState.errors.transmission)}
            {...register('transmission')}
          />
        </div>
        {missingCanton ? <Alert tone="warning" title={t('location.cantonMissingNotice')} /> : null}
        <CheckboxField label={t('sell.data.negotiable')} {...register('negotiable')} />
        <div className="m-form-grid">
          <SelectField
            label={t('fields.acceptsTradeIn')}
            placeholder={t('declaredStatus.notDeclared')}
            hint={t('sell.data.tradeInHint')}
            options={tradeInOptions}
            error={fieldError(formState.errors.acceptsTradeIn)}
            {...register('acceptsTradeIn')}
          />
          <SelectField
            label={t('fields.condition')}
            placeholder={t('declaredStatus.notDeclared')}
            hint={t('sell.data.conditionHint')}
            options={conditionOptions}
            error={fieldError(formState.errors.condition)}
            {...register('condition')}
          />
        </div>
        {isDealer ? (
          <SelectField
            label={t('sell.stock.legend')}
            hint={t('sell.stock.hint', { max: NEW_MAX_MILEAGE_KM.toLocaleString(i18n.language) })}
            options={VEHICLE_STOCKS.map((value) => ({ value, label: t('vehicleStock.' + value) }))}
            disabled={!editable}
            error={fieldError(formState.errors.stock)}
            {...register('stock')}
          />
        ) : null}
      </Card>

      {/* Con el selector unico arriba no se repite la tarjeta del catalogo; queda para cuando mandan los datos del
          registro (afinar la version) y para el anuncio rechazado (solo lectura). */}
      {loaded && !unifiedIdentity ? (
        <CatalogChoiceCard listing={loaded} editable={editable && loaded.status === 'DRAFT'} />
      ) : null}

      <Card title={t('sell.data.maintenanceTitle')}>
        <p className="m-field__hint">{t('sell.data.equipmentNext')}</p>
        <TextAreaField
          label={t('sell.data.maintenanceHistory')}
          hint={t('sell.data.maintenanceHint')}
          maxLength={2000}
          error={fieldError(formState.errors.maintenanceHistory)}
          {...register('maintenanceHistory')}
        />
      </Card>

      <Card title={t('sell.data.copyTitle')}>
        <p>{t('sell.data.copyBody')}</p>
        <div className="m-actions">
          <Button variant="secondary" onClick={suggest} disabled={!listingId || !editable} loading={copy.isPending}>
            {t('sell.data.suggest')}
          </Button>
        </div>
        {!listingId ? <p className="m-field__hint">{t('sell.data.saveBeforeSuggest')}</p> : null}
        {suggested ? (
          <Alert tone="warning" title={t('sell.data.suggestedTitle')}>
            <p>{t('sell.data.suggestedBody')}</p>
          </Alert>
        ) : null}
        <ErrorAlert error={copy.error} />
        <TextField
          label={t('sell.data.listingTitle')}
          hint={t('sell.data.titleHint')}
          maxLength={120}
          error={fieldError(formState.errors.title)}
          {...register('title')}
        />
        <TextAreaField
          label={t('sell.data.description')}
          maxLength={1024}
          rows={8}
          error={fieldError(formState.errors.description)}
          {...register('description')}
        />
      </Card>

      {invalidOnLeave && Object.keys(formState.errors).length > 0 ? (
        <Alert tone="error" title={t('sell.equipment.invalidBeforeLeave')} />
      ) : null}
      <ErrorAlert error={save.error ?? declare.error ?? saveCatalog.error} />
      {saved ? <Alert tone="success" title={t('sell.data.saved')} /> : null}
      <SaveStatus
        state={saveStateOf({
          dirty: dirty && editable,
          saving: save.isPending || declare.isPending || saveCatalog.isPending,
          saved,
        })}
      />
      <div className="m-actions">
        <Button
          variant="secondary"
          loading={save.isPending}
          disabled={!editable}
          onClick={handleSubmit((values) => void persist(values, false))}
        >
          {t('sell.data.saveDraft')}
        </Button>
        <Button type="submit" loading={save.isPending} disabled={!editable}>
          {t('sell.data.saveAndContinue')}
        </Button>
        <Button
          variant="secondary"
          onClick={() => {
            void leaveRef.current().then((ok) => {
              if (ok) go('plate');
            });
          }}
        >
          {t('common.back')}
        </Button>
      </div>
    </form>
  );
}
