import { useEffect, useRef, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import {
  BODY_TYPES,
  CAB_TYPES,
  CARGO_BODY_TYPES,
  DRIVETRAINS,
  EQUIPMENT_LIMITS,
  EXTERIOR_COLORS,
  FEATURES_EXTRA_MAX_LENGTH,
  INTERIOR_COLORS,
  VEHICLE_FEATURES,
  VEHICLE_FEATURE_CATEGORIES,
  VEHICLE_ORIGINS,
  VEHICLE_USAGES,
  commercialApplies,
  electricApplies,
  featureApplies,
  bodyTypesFor,
  vehicleFamily,
  type VehicleFamily,
  featureCategory,
  useListing,
  useSaveListing,
  type EquipmentNumberField,
  type ListingDetail,
  type ListingEquipmentRequest,
  type SheetLevel,
  type VehicleFeature,
  type VehicleFeatureCategory,
} from '@motoria/api';
import {
  Alert,
  AnimatedCount,
  BodyTypeIcon,
  Button,
  CabTypeIcon,
  CargoBodyIcon,
  CategoryTabs,
  ChoiceChips,
  ColorSwatches,
  DeclaredStatusIcon,
  DrivetrainIcon,
  ErrorAlert,
  EXTERIOR_COLOR_SWATCHES,
  FeatureCategoryIcon,
  FeatureSwitch,
  FeatureTile,
  INTERIOR_COLOR_SWATCHES,
  Loading,
  Meter,
  NumberStepper,
  Reveal,
  SaveStatus,
  SpecFieldIcon,
  StatusToggleCard,
  TextAreaField,
  TileGrid,
  UnsavedChangesGuard,
  UsageIcon,
  categoryTabIds,
  saveStateOf,
  useFieldError,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../../config';
import type { LeaveGuard, SellStep, WizardProps } from './wizard';
import { QUICK_PICKS, bodyTypeFromRegistry, featureMatches, foldText } from './equipmentPresets';
import { TiveUploadPanel } from '../../components/TiveUploadPanel';

// Paso «Equipamiento» del asistente de venta (add-caracteristicas-vehiculo, design D11 a D13 y D17 a D23): estado
// declarado (marchamo y RTV), ficha tecnica y catalogo de caracteristicas con iconos en pestanas por categoria. Se
// sale con la barra «Guardar y continuar / Volver» del pie o por el indicador de pasos; ambos llaman antes a la guarda
// de este paso (guarda lo pendiente con el PUT del bloque equipment). El layout de movil, tableta y escritorio lo pone styles.css (m-equip*).

/** Caracteristicas que se muestran como interruptor y no como baldosa (design D21). */
const SWITCH_FEATURES: readonly VehicleFeature[] = ['REFRIGERATION_UNIT_WORKING'];

/** Texto seguro para el campo de extras: cualquier valor que no sea texto queda vacio (design D22). */
function asText(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

const FEATURE_TUPLE = VEHICLE_FEATURES as [VehicleFeature, ...VehicleFeature[]];

function optionalInt(field: EquipmentNumberField) {
  const { min, max } = EQUIPMENT_LIMITS[field];
  return z.number().int('validation.integer').min(min, 'validation.outOfRange').max(max, 'validation.outOfRange').nullable();
}

const equipmentSchema = z.object({
  features: z.array(z.enum(FEATURE_TUPLE)),
  featuresExtra: z.string().max(FEATURES_EXTRA_MAX_LENGTH, 'validation.tooLong'),
  taxPaid: z.boolean().nullable(),
  inspectionCurrent: z.boolean().nullable(),
  bodyType: z.enum(BODY_TYPES).nullable(),
  drivetrain: z.enum(DRIVETRAINS).nullable(),
  usage: z.enum(VEHICLE_USAGES).nullable(),
  cargoBodyType: z.enum(CARGO_BODY_TYPES).nullable(),
  cargoCapacityKg: optionalInt('cargoCapacityKg'),
  axles: optionalInt('axles'),
  cabType: z.enum(CAB_TYPES).nullable(),
  doors: optionalInt('doors'),
  seats: optionalInt('seats'),
  exteriorColor: z.enum(EXTERIOR_COLORS).nullable(),
  interiorColor: z.enum(INTERIOR_COLORS).nullable(),
  engineDisplacementCc: optionalInt('engineDisplacementCc'),
  cylinders: optionalInt('cylinders'),
  origin: z.enum(VEHICLE_ORIGINS).nullable(),
  electricRangeKm: optionalInt('electricRangeKm'),
});

type EquipmentValues = z.infer<typeof equipmentSchema>;

const EMPTY_VALUES: EquipmentValues = {
  features: [],
  featuresExtra: '',
  taxPaid: null,
  inspectionCurrent: null,
  bodyType: null,
  drivetrain: null,
  usage: null,
  cargoBodyType: null,
  cargoCapacityKg: null,
  axles: null,
  cabType: null,
  doors: null,
  seats: null,
  exteriorColor: null,
  interiorColor: null,
  engineDisplacementCc: null,
  cylinders: null,
  origin: null,
  electricRangeKm: null,
};

function toFormValues(listing: ListingDetail): EquipmentValues {
  const equipment = listing.equipment;
  if (!equipment) return EMPTY_VALUES;
  return {
    features: equipment.features ?? [],
    featuresExtra: asText(equipment.featuresExtra),
    taxPaid: equipment.taxPaid,
    inspectionCurrent: equipment.inspectionCurrent,
    bodyType: equipment.bodyType,
    drivetrain: equipment.drivetrain,
    usage: equipment.usage,
    cargoBodyType: equipment.cargoBodyType,
    cargoCapacityKg: equipment.cargoCapacityKg,
    axles: equipment.axles,
    cabType: equipment.cabType,
    doors: equipment.doors,
    seats: equipment.seats,
    exteriorColor: equipment.exteriorColor,
    interiorColor: equipment.interiorColor,
    engineDisplacementCc: equipment.engineDisplacementCc,
    cylinders: equipment.cylinders,
    origin: equipment.origin,
    electricRangeKm: equipment.electricRangeKm,
  };
}

/** Lo que no aplica se limpia antes de enviar: el backend respondería 400 (design D10). */
function toRequest(values: EquipmentValues, electric: boolean, family: VehicleFamily): ListingEquipmentRequest {
  const car = family === 'CAR';
  const commercial = car && commercialApplies(values.bodyType, values.usage);
  const extra = asText(values.featuresExtra).trim();
  return {
    features: values.features.filter((feature) =>
      featureApplies(feature, { commercial, electric, cargoBodyType: values.cargoBodyType, family }),
    ),
    featuresExtra: extra === '' ? null : extra,
    taxPaid: values.taxPaid,
    inspectionCurrent: values.inspectionCurrent,
    bodyType: values.bodyType,
    drivetrain: family === 'MOTORCYCLE' ? null : values.drivetrain,
    usage: values.usage,
    cargoBodyType: commercial ? values.cargoBodyType : null,
    cargoCapacityKg: commercial ? values.cargoCapacityKg : null,
    axles: commercial ? values.axles : null,
    cabType: commercial ? values.cabType : null,
    doors: car ? values.doors : null,
    seats: values.seats,
    exteriorColor: values.exteriorColor,
    interiorColor: car ? values.interiorColor : null,
    engineDisplacementCc: values.engineDisplacementCc,
    cylinders: values.cylinders,
    origin: values.origin,
    electricRangeKm: electric ? values.electricRangeKm : null,
  };
}

const SPEC_KEYS = [
  'bodyType',
  'drivetrain',
  'usage',
  'doors',
  'seats',
  'exteriorColor',
  'interiorColor',
  'engineDisplacementCc',
  'cylinders',
  'origin',
] as const;

/** Puntaje de la ficha para el nivel y la barra: caracteristicas, datos de la ficha y estado declarado. */
function sheetScore(values: EquipmentValues): number {
  const specs = SPEC_KEYS.filter((key) => values[key] !== null).length;
  const status = (values.taxPaid !== null ? 1 : 0) + (values.inspectionCurrent !== null ? 1 : 0);
  return values.features.length + specs + status;
}

const SCORE_MAX = 40;

function sheetLevel(score: number): SheetLevel {
  if (score === 0) return 'EMPTY';
  if (score < 10) return 'BASIC';
  if (score < 20) return 'GOOD';
  if (score < 32) return 'GREAT';
  return 'TOP';
}

export function EquipmentStep({ listingId, go, registerLeaveGuard }: WizardProps) {
  const { t, i18n } = useTranslation();
  const fieldError = useFieldError();
  const format = useFormat(appConfig.currency);
  const listing = useListing(listingId);
  const save = useSaveListing();
  const [query, setQuery] = useState('');
  const [category, setCategory] = useState<VehicleFeatureCategory>('COMFORT');
  const [suggested, setSuggested] = useState<VehicleFeature[]>([]);
  const [invalidOnLeave, setInvalidOnLeave] = useState(false);
  // La guarda se rearma en cada render con los valores del momento; el indicador de pasos llama a la del ref.
  const leaveRef = useRef<LeaveGuard>(() => Promise.resolve(true));

  const { handleSubmit, formState, setValue, reset, watch } = useForm<EquipmentValues>({
    resolver: zodResolver(equipmentSchema),
    defaultValues: EMPTY_VALUES,
  });

  const loaded = listing.data;
  useEffect(() => {
    if (loaded) reset(toFormValues(loaded));
  }, [loaded, reset]);

  useEffect(() => {
    if (!registerLeaveGuard) return undefined;
    registerLeaveGuard(() => leaveRef.current());
    return () => registerLeaveGuard(null);
  }, [registerLeaveGuard]);

  const values = watch();
  const electric = electricApplies(loaded?.fuel);
  // Carro, moto, cuadraciclo o casa rodante: cambia los tipos de carroceria, el equipamiento y los datos que aplican
  // (add-motos-cuadraciclos, add-casas-rodantes).
  const family = vehicleFamily(loaded?.category);
  const car = family === 'CAR';
  const commercial = car && commercialApplies(values.bodyType, values.usage);
  const context = { commercial, electric, cargoBodyType: values.cargoBodyType, family };
  const applicable = VEHICLE_FEATURES.filter((feature) => featureApplies(feature, context));
  const selected = new Set(values.features);
  const declaredCount = applicable.filter((feature) => selected.has(feature)).length;
  const score = sheetScore(values);
  const level = sheetLevel(score);

  if (!listingId) return null;
  if (listing.isLoading) return <Loading />;
  if (!loaded) return <ErrorAlert error={listing.error} />;

  const editable = loaded.status === 'DRAFT' || loaded.status === 'REJECTED';
  const missingData = loaded.mileage === null || !loaded.province || !loaded.transmission || !loaded.vehicleId;
  const disabled = !editable;

  // La firma generica ya ata el valor a su campo; el cast evita que TypeScript tenga que reducir PathValue<..., K>.
  const set = <K extends keyof EquipmentValues>(key: K, value: EquipmentValues[K]) => {
    setValue(key, value as never, { shouldDirty: true, shouldValidate: formState.isSubmitted });
  };

  const toggleFeature = (feature: VehicleFeature) => {
    const next = selected.has(feature) ? values.features.filter((code) => code !== feature) : [...values.features, feature];
    set('features', next);
    if (suggested.includes(feature)) setSuggested(suggested.filter((code) => code !== feature));
  };

  const quickType = values.bodyType ?? bodyTypeFromRegistry(loaded.vehicle?.attributes);
  const quickList = quickType ? QUICK_PICKS[quickType] : undefined;
  const quickLabel = quickType ? t('specs.bodyType.' + quickType) : '';

  const applyQuickPicks = () => {
    if (!quickList) return;
    // Los accesorios nunca se sugieren (design D25).
    const added = quickList.filter(
      (feature) => featureCategory(feature) !== 'ACCESSORIES' && featureApplies(feature, context) && !selected.has(feature),
    );
    set('features', [...values.features, ...added]);
    setSuggested([...suggested, ...added]);
  };

  const undoQuickPicks = () => {
    set(
      'features',
      values.features.filter((feature) => !suggested.includes(feature)),
    );
    setSuggested([]);
  };

  // Busqueda global (design D19): con texto se buscan todas las categorias que aplican, agrupadas, sin mirar la
  // pestana activa; sin texto se vuelve a la pestana. Sin tildes ni mayusculas (foldText). Tambien encuentra los
  // sinonimos de featureKeywords (add-busqueda-dinamica): «halogenos» encuentra los faros antiniebla.
  const folded = foldText(query.trim());
  const searching = folded !== '';
  const matches = (feature: VehicleFeature) => featureMatches(feature, folded, t('features.' + feature), i18n.language);
  const visibleCategories = VEHICLE_FEATURE_CATEGORIES.filter((item) => applicable.some((feature) => featureCategory(feature) === item));
  const activeCategory = visibleCategories.includes(category) ? category : visibleCategories[0];
  const inCategory = (item: VehicleFeatureCategory) => applicable.filter((feature) => featureCategory(feature) === item);
  const searchGroups = searching
    ? visibleCategories
        .map((item) => ({ category: item, features: inCategory(item).filter(matches) }))
        .filter((group) => group.features.length > 0)
    : [];
  const countIn = (item: VehicleFeatureCategory) => inCategory(item).filter((feature) => selected.has(feature)).length;

  /** PUT con el bloque equipment completo, como el antiguo «Guardar y continuar». true si se guardo. */
  const persist = async (formValues: EquipmentValues): Promise<boolean> => {
    if (!loaded.vehicleId || !loaded.province || !loaded.transmission || loaded.mileage === null) return false;
    try {
      await save.mutateAsync({
        id: loaded.id,
        body: {
          vehicleId: loaded.vehicleId,
          price: loaded.price,
          currency: loaded.currency === 'USD' ? 'USD' : 'CRC',
          mileage: loaded.mileage,
          province: loaded.province,
          transmission: loaded.transmission,
          maintenanceHistory: loaded.maintenanceHistory ?? '',
          negotiable: loaded.negotiable,
          title: loaded.title ?? '',
          description: loaded.description ?? '',
          equipment: toRequest(formValues, electric, family),
          // El PUT reemplaza las condiciones de venta (add-busqueda-dinamica): se reenvian las guardadas.
          acceptsTradeIn: loaded.acceptsTradeIn ?? null,
          condition: loaded.condition ?? null,
        },
      });
      setSuggested([]);
      return true;
    } catch {
      // El error queda en save.error y se muestra arriba del paso; el asistente no cambia de paso.
      return false;
    }
  };

  // Guarda de salida (design D17): si el anuncio no se puede editar o faltan sus datos, no hay nada que guardar y se
  // sale sin mas; si no, se valida con zod y se guarda. Con error de validacion o de guardado, el asistente se queda.
  leaveRef.current = () => {
    if (!editable || missingData) return Promise.resolve(true);
    return new Promise<boolean>((resolve) => {
      void handleSubmit(
        async (formValues) => {
          setInvalidOnLeave(false);
          resolve(await persist(formValues));
        },
        () => {
          setInvalidOnLeave(true);
          resolve(false);
        },
      )();
    });
  };

  // Hay algo que se perderia al salir: cambios locales en un anuncio que se puede guardar.
  const pendingChanges = editable && !missingData && formState.isDirty;

  const leaveTo = async (step: SellStep) => {
    if (await leaveRef.current()) go(step);
  };

  const renderFeatures = (item: VehicleFeatureCategory, features: VehicleFeature[]) => {
    const switches = features.filter((feature) => SWITCH_FEATURES.includes(feature));
    const tiles = features.filter((feature) => !SWITCH_FEATURES.includes(feature));
    return (
      <>
        {switches.map((feature) => (
          <FeatureSwitch
            key={feature}
            feature={feature}
            label={t('features.' + feature)}
            checked={selected.has(feature)}
            stateLabels={{ on: t('common.yes'), off: t('common.no') }}
            disabled={disabled}
            onToggle={toggleFeature}
          />
        ))}
        {tiles.length > 0 ? (
          <TileGrid label={t('sell.equipment.tilesLabel', { category: t('featureCategories.' + item) })}>
            {tiles.map((feature) => (
              <FeatureTile
                key={feature}
                feature={feature}
                label={t('features.' + feature)}
                pressed={selected.has(feature)}
                suggested={suggested.includes(feature)}
                suggestedLabel={t('sell.equipment.suggested')}
                disabled={disabled}
                onToggle={toggleFeature}
              />
            ))}
          </TileGrid>
        ) : null}
      </>
    );
  };

  const counterText = t('sell.equipment.counter', { count: declaredCount });
  const counterParts = counterText.split(String(declaredCount));
  const stepperLabels = (field: string) => ({
    decrementLabel: t('sell.equipment.decrement', { field: t('fields.' + field) }),
    incrementLabel: t('sell.equipment.increment', { field: t('fields.' + field) }),
  });
  const rangeHint = (field: EquipmentNumberField) =>
    t('sell.equipment.range', {
      min: format.number(EQUIPMENT_LIMITS[field].min),
      max: format.number(EQUIPMENT_LIMITS[field].max),
    });
  const extraText = asText(values.featuresExtra);
  const extraLength = extraText.length;

  return (
    // Enter en un campo no envia el formulario: se guarda con la barra del pie o al salir por el indicador de pasos.
    <form className="m-form" noValidate onSubmit={(event) => event.preventDefault()}>
      {/* Salir de la pagina con cambios (enlaces, Atras/Adelante, cerrar): «Guardar y salir» usa la misma guarda. */}
      <UnsavedChangesGuard when={pendingChanges} onSave={() => leaveRef.current()} />
      <ErrorAlert error={listing.error} />
      <ErrorAlert error={save.error} />
      {invalidOnLeave && Object.keys(formState.errors).length > 0 ? (
        <Alert tone="error" title={t('sell.equipment.invalidBeforeLeave')} />
      ) : null}
      {!editable ? <Alert tone="info" title={t('sell.equipment.notEditable', { status: t('listingStatus.' + loaded.status) })} /> : null}
      {missingData ? (
        <Alert tone="warning" title={t('sell.equipment.missingData')}>
          <p>
            <Button variant="link" onClick={() => go('data')}>
              {t('sell.equipment.goToData')}
            </Button>
          </p>
        </Alert>
      ) : null}
      <header>
        <h2 className="m-card__title">{t('sell.equipment.title')}</h2>
        <p className="m-equip__section-intro">{t('sell.equipment.intro')}</p>
      </header>

      <div className="m-equip">
        <aside className="m-equip__aside">
          <div className="m-equip__summary">
            <p className="m-equip__counter" aria-hidden="true">
              {counterParts.length === 2 ? (
                <>
                  {counterParts[0]}
                  <AnimatedCount value={declaredCount} />
                  {counterParts[1]}
                </>
              ) : (
                counterText
              )}
            </p>
            <p className="m-visually-hidden" aria-live="polite">
              {counterText}
            </p>
            <Meter value={Math.min(score, SCORE_MAX)} max={SCORE_MAX} label={t('sell.equipment.meterLabel')} />
            <p className="m-equip__level">{t('sell.equipment.level.' + level)}</p>
          </div>

          <section className="m-equip__status" aria-label={t('sell.equipment.statusTitle')}>
            <StatusToggleCard
              icon={<DeclaredStatusIcon kind="TAX" size={36} />}
              title={t('declaredStatus.TAX')}
              value={values.taxPaid}
              onChange={(value) => set('taxPaid', value)}
              stateLabels={{ yes: t('declaredStatus.yes'), no: t('declaredStatus.no'), unset: t('declaredStatus.unset') }}
              disabled={disabled}
            />
            <StatusToggleCard
              icon={<DeclaredStatusIcon kind="INSPECTION" size={36} />}
              title={t('declaredStatus.INSPECTION')}
              value={values.inspectionCurrent}
              onChange={(value) => set('inspectionCurrent', value)}
              stateLabels={{ yes: t('declaredStatus.yes'), no: t('declaredStatus.no'), unset: t('declaredStatus.unset') }}
              disabled={disabled}
            />
          </section>

          <TiveUploadPanel listingId={listingId} />

          <p className="m-equip__legal">{t('sell.equipment.legalNote')}</p>
        </aside>

        <div className="m-equip__main">
          <section className="m-equip__section" aria-labelledby="equip-specs-title">
            <h3 className="m-equip__section-title" id="equip-specs-title">
              <SpecFieldIcon field="bodyType" />
              {t('sell.equipment.specsTitle')}
            </h3>
            <p className="m-equip__section-intro">{t('sell.equipment.specsIntro')}</p>

            <dl className="m-equip__fixed-specs">
              <div className="m-spec">
                <SpecFieldIcon field="fuel" />
                <dt>{t('fields.fuel')}</dt>
                <dd>
                  {loaded.fuel ? t('fuel.' + loaded.fuel) : t('sell.equipment.noValue')}
                  <span className="m-field__hint"> · {t('sell.equipment.fuelFromRegistry')}</span>
                </dd>
              </div>
              <div className="m-spec">
                <SpecFieldIcon field="transmission" />
                <dt>{t('fields.transmission')}</dt>
                <dd>
                  {loaded.transmission ? t('transmission.' + loaded.transmission) : t('sell.equipment.notDeclared')}
                  <span className="m-field__hint">
                    {' · '}
                    <Button variant="link" loading={save.isPending} onClick={() => void leaveTo('data')}>
                      {t('sell.equipment.changeInData')}
                    </Button>
                  </span>
                </dd>
              </div>
              <div className="m-spec">
                <SpecFieldIcon field="mileage" />
                <dt>{t('fields.mileage')}</dt>
                <dd>
                  {loaded.mileage !== null
                    ? t('specs.value.km', { value: format.number(loaded.mileage) })
                    : t('sell.equipment.notDeclared')}
                  <span className="m-field__hint">
                    {' · '}
                    <Button variant="link" loading={save.isPending} onClick={() => void leaveTo('data')}>
                      {t('sell.equipment.changeInData')}
                    </Button>
                  </span>
                </dd>
              </div>
            </dl>

            <ChoiceChips
              legend={t('fields.bodyType')}
              options={bodyTypesFor(family).map((value) => ({
                value,
                label: t('specs.bodyType.' + value),
                icon: <BodyTypeIcon value={value} size={32} />,
              }))}
              value={values.bodyType}
              onChange={(value) => set('bodyType', value)}
              disabled={disabled}
            />
            {family === 'MOTORCYCLE' ? null : (
              <ChoiceChips
                legend={t('fields.drivetrain')}
                options={DRIVETRAINS.map((value) => ({
                  value,
                  label: t('specs.drivetrain.' + value),
                  icon: <DrivetrainIcon value={value} size={32} />,
                }))}
                value={values.drivetrain}
                onChange={(value) => set('drivetrain', value)}
                disabled={disabled}
              />
            )}
            <ChoiceChips
              legend={t('fields.usage')}
              options={VEHICLE_USAGES.map((value) => ({
                value,
                label: t('specs.usage.' + value),
                icon: <UsageIcon value={value} size={32} />,
              }))}
              value={values.usage}
              hint={values.usage === 'PASSENGER_TRANSPORT' ? t('specs.usageHint.PASSENGER_TRANSPORT') : undefined}
              onChange={(value) => set('usage', value)}
              disabled={disabled}
            />

            <Reveal open={commercial}>
              <div className="m-equip__section">
                <h4 className="m-equip__section-title">
                  <SpecFieldIcon field="cargoBodyType" />
                  {t('sell.equipment.commercialTitle')}
                </h4>
                <p className="m-equip__section-intro">{t('sell.equipment.commercialIntro')}</p>
                <ChoiceChips
                  legend={t('fields.cargoBodyType')}
                  options={CARGO_BODY_TYPES.map((value) => ({
                    value,
                    label: t('specs.cargoBodyType.' + value),
                    icon: <CargoBodyIcon value={value} size={32} />,
                  }))}
                  value={values.cargoBodyType}
                  onChange={(value) => set('cargoBodyType', value)}
                  disabled={disabled}
                />
                <ChoiceChips
                  legend={t('fields.cabType')}
                  options={CAB_TYPES.map((value) => ({
                    value,
                    label: t('specs.cabType.' + value),
                    icon: <CabTypeIcon value={value} size={32} />,
                  }))}
                  value={values.cabType}
                  onChange={(value) => set('cabType', value)}
                  disabled={disabled}
                />
                <div className="m-equip__numbers">
                  <NumberStepper
                    label={t('fields.cargoCapacityKg')}
                    value={values.cargoCapacityKg}
                    min={EQUIPMENT_LIMITS.cargoCapacityKg.min}
                    max={EQUIPMENT_LIMITS.cargoCapacityKg.max}
                    unit={t('specs.unit.kg')}
                    stepper={false}
                    hint={rangeHint('cargoCapacityKg')}
                    error={fieldError(formState.errors.cargoCapacityKg)}
                    onChange={(value) => set('cargoCapacityKg', value)}
                    disabled={disabled}
                    {...stepperLabels('cargoCapacityKg')}
                  />
                  <NumberStepper
                    label={t('fields.axles')}
                    value={values.axles}
                    min={EQUIPMENT_LIMITS.axles.min}
                    max={EQUIPMENT_LIMITS.axles.max}
                    error={fieldError(formState.errors.axles)}
                    onChange={(value) => set('axles', value)}
                    disabled={disabled}
                    {...stepperLabels('axles')}
                  />
                </div>
              </div>
            </Reveal>

            <div className="m-equip__numbers">
              {car ? (
                <NumberStepper
                  label={t('fields.doors')}
                  value={values.doors}
                  min={EQUIPMENT_LIMITS.doors.min}
                  max={EQUIPMENT_LIMITS.doors.max}
                  error={fieldError(formState.errors.doors)}
                  onChange={(value) => set('doors', value)}
                  disabled={disabled}
                  {...stepperLabels('doors')}
                />
              ) : null}
              <NumberStepper
                label={t('fields.seats')}
                value={values.seats}
                min={EQUIPMENT_LIMITS.seats.min}
                max={EQUIPMENT_LIMITS.seats.max}
                error={fieldError(formState.errors.seats)}
                onChange={(value) => set('seats', value)}
                disabled={disabled}
                {...stepperLabels('seats')}
              />
              <NumberStepper
                label={t('fields.engineDisplacementCc')}
                value={values.engineDisplacementCc}
                min={EQUIPMENT_LIMITS.engineDisplacementCc.min}
                max={EQUIPMENT_LIMITS.engineDisplacementCc.max}
                unit={t('specs.unit.cc')}
                stepper={false}
                hint={rangeHint('engineDisplacementCc')}
                error={fieldError(formState.errors.engineDisplacementCc)}
                onChange={(value) => set('engineDisplacementCc', value)}
                disabled={disabled}
                {...stepperLabels('engineDisplacementCc')}
              />
              <NumberStepper
                label={t('fields.cylinders')}
                value={values.cylinders}
                min={EQUIPMENT_LIMITS.cylinders.min}
                max={EQUIPMENT_LIMITS.cylinders.max}
                error={fieldError(formState.errors.cylinders)}
                onChange={(value) => set('cylinders', value)}
                disabled={disabled}
                {...stepperLabels('cylinders')}
              />
            </div>

            <Reveal open={electric}>
              <div className="m-equip__section">
                <h4 className="m-equip__section-title">
                  <FeatureCategoryIcon category="ELECTRIC" />
                  {t('sell.equipment.electricTitle')}
                </h4>
                <p className="m-equip__section-intro">{t('sell.equipment.electricIntro')}</p>
                <div className="m-equip__numbers">
                  <NumberStepper
                    label={t('fields.electricRangeKm')}
                    value={values.electricRangeKm}
                    min={EQUIPMENT_LIMITS.electricRangeKm.min}
                    max={EQUIPMENT_LIMITS.electricRangeKm.max}
                    unit={t('specs.unit.km')}
                    stepper={false}
                    hint={rangeHint('electricRangeKm')}
                    error={fieldError(formState.errors.electricRangeKm)}
                    onChange={(value) => set('electricRangeKm', value)}
                    disabled={disabled}
                    {...stepperLabels('electricRangeKm')}
                  />
                </div>
              </div>
            </Reveal>

            <ChoiceChips
              legend={t('fields.origin')}
              compact
              options={VEHICLE_ORIGINS.map((value) => ({
                value,
                label: t('specs.origin.' + value),
                icon: <SpecFieldIcon field="origin" size={20} />,
              }))}
              value={values.origin}
              hint={values.origin ? t('specs.originHint.' + values.origin) : undefined}
              onChange={(value) => set('origin', value)}
              disabled={disabled}
            />
            <ColorSwatches
              legend={t('fields.exteriorColor')}
              options={EXTERIOR_COLORS.map((value) => ({
                value,
                label: t('specs.exteriorColor.' + value),
                swatch: EXTERIOR_COLOR_SWATCHES[value],
              }))}
              value={values.exteriorColor}
              onChange={(value) => set('exteriorColor', value)}
              disabled={disabled}
            />
            {car ? (
              <ColorSwatches
                legend={t('fields.interiorColor')}
                options={INTERIOR_COLORS.map((value) => ({
                  value,
                  label: t('specs.interiorColor.' + value),
                  swatch: INTERIOR_COLOR_SWATCHES[value],
                }))}
                value={values.interiorColor}
                onChange={(value) => set('interiorColor', value)}
                disabled={disabled}
              />
            ) : null}
          </section>

          <section className="m-equip__section" aria-labelledby="equip-catalog-title">
            <h3 className="m-equip__section-title" id="equip-catalog-title">
              <FeatureCategoryIcon category="COMFORT" />
              {t('sell.equipment.catalogTitle')}
            </h3>

            {quickList ? (
              <div className="m-quick">
                <p className="m-quick__text">
                  <strong>{t('sell.equipment.quickTitle')}</strong>{' '}
                  {suggested.length > 0
                    ? t('sell.equipment.quickPending', { count: suggested.length })
                    : t('sell.equipment.quickBody', { type: quickLabel })}
                </p>
                {suggested.length > 0 ? (
                  <>
                    <Button variant="secondary" onClick={() => setSuggested([])} disabled={disabled}>
                      {t('sell.equipment.quickConfirm')}
                    </Button>
                    <Button variant="link" onClick={undoQuickPicks} disabled={disabled}>
                      {t('sell.equipment.quickUndo')}
                    </Button>
                  </>
                ) : (
                  <Button variant="secondary" onClick={applyQuickPicks} disabled={disabled}>
                    {t('sell.equipment.quickApply', { type: quickLabel })}
                  </Button>
                )}
              </div>
            ) : null}

            <div className="m-equip__search">
              <label className="m-visually-hidden" htmlFor="equip-search">
                {t('sell.equipment.searchLabel')}
              </label>
              <span className="m-equip__search-icon" aria-hidden="true">
                <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth={2} strokeLinecap="round">
                  <circle cx="11" cy="11" r="7" />
                  <path d="M20 20l-4-4" />
                </svg>
              </span>
              <input
                id="equip-search"
                className="m-input"
                type="search"
                autoComplete="off"
                placeholder={t('sell.equipment.searchPlaceholder')}
                value={query}
                onChange={(event) => setQuery(event.target.value)}
              />
            </div>

            {searching ? (
              <div className="m-equip__results" aria-labelledby="equip-results-title">
                <p className="m-equip__results-title" id="equip-results-title" aria-live="polite">
                  {searchGroups.length > 0
                    ? t('sell.equipment.searchResults', {
                        count: searchGroups.reduce((total, group) => total + group.features.length, 0),
                      })
                    : t('sell.equipment.noResults', { query: query.trim() })}{' '}
                  <Button variant="link" onClick={() => setQuery('')}>
                    {t('sell.equipment.clearSearch')}
                  </Button>
                </p>
                {searchGroups.map((group) => (
                  <div key={group.category} className="m-equip__group">
                    <h4 className="m-equip__group-title">
                      <FeatureCategoryIcon category={group.category} size={20} />
                      {t('featureCategories.' + group.category)}
                      <span className="m-equip__group-count">· {countIn(group.category)}</span>
                    </h4>
                    {renderFeatures(group.category, group.features)}
                  </div>
                ))}
              </div>
            ) : (
              <>
                <CategoryTabs
                  label={t('sell.equipment.tabsLabel')}
                  idPrefix="equip-cat"
                  value={activeCategory}
                  onChange={setCategory}
                  tabs={visibleCategories.map((item) => ({
                    value: item,
                    label: t('featureCategories.' + item),
                    count: countIn(item),
                    countLabel: t('sell.equipment.tabCount', { count: countIn(item) }),
                    icon: <FeatureCategoryIcon category={item} size={20} />,
                  }))}
                />
                <div
                  className="m-equip__group m-equip__tabpanel"
                  role="tabpanel"
                  id={categoryTabIds('equip-cat', activeCategory).panel}
                  aria-labelledby={categoryTabIds('equip-cat', activeCategory).tab}
                >
                  {renderFeatures(activeCategory, inCategory(activeCategory))}
                </div>
              </>
            )}

            {/* Campo controlado como el resto de la ficha (design D22): el valor siempre es texto, nunca un objeto. */}
            <TextAreaField
              name="featuresExtra"
              label={t('sell.equipment.extraLabel')}
              hint={t('sell.equipment.extraHint')}
              placeholder={t('sell.equipment.extraPlaceholder')}
              maxLength={FEATURES_EXTRA_MAX_LENGTH}
              rows={3}
              disabled={disabled}
              error={fieldError(formState.errors.featuresExtra)}
              value={extraText}
              onChange={(event) => set('featuresExtra', event.target.value)}
            />
            <p className={extraLength > FEATURES_EXTRA_MAX_LENGTH * 0.9 ? 'm-char-count m-char-count--near' : 'm-char-count'} aria-live="polite">
              {t('sell.equipment.extraCount', { count: extraLength, max: FEATURES_EXTRA_MAX_LENGTH })}
            </p>
          </section>
        </div>
      </div>

      {/* Misma barra que los demás pasos: guarda lo declarado (PUT del bloque equipment) y sigue, o vuelve. */}
      <SaveStatus state={saveStateOf({ dirty: pendingChanges, saving: save.isPending, saved: save.isSuccess })} />
      <div className="m-actions">
        <Button type="button" loading={save.isPending} disabled={save.isPending} onClick={() => void leaveTo('sale')}>
          {editable && !missingData ? t('sell.sale.saveAndContinue') : t('common.continue')}
        </Button>
        <Button type="button" variant="secondary" disabled={save.isPending} onClick={() => void leaveTo('photos')}>
          {t('common.back')}
        </Button>
      </div>
    </form>
  );
}
