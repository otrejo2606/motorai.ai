import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import {
  PARTNER_KINDS,
  PARTNER_SERVICES,
  PROVINCES,
  WEEK_DAYS,
  useMyPartners,
  useRegisterPartner,
  type PartnerProfileRequest,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  CheckboxField,
  ErrorAlert,
  PageTitle,
  SelectField,
  TextField,
  useEnumOptions,
  useFieldError,
  UnsavedChangesGuard,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { LOCATION_TIMEOUT_MS, locationErrorState, type LocationLookupState } from './locationLookup';

const time = z.string().regex(/^[0-2][0-9]:[0-5][0-9]$/, 'validation.time');
const integer = (min: number, max: number) =>
  z.string().trim().regex(/^[0-9]+$/, 'validation.integer').refine((value) => {
    const parsed = Number(value);
    return parsed >= min && parsed <= max;
  }, 'validation.outOfRange');
const coordinate = (limit: number) =>
  z.string().trim().regex(/^-?[0-9]{1,3}([.][0-9]{1,6})?$/, 'validation.number').refine(
    (value) => Math.abs(Number(value)) <= limit,
    'validation.outOfRange',
  );

const CAR_SERVICE_ONLY_KINDS: readonly string[] = ['DETAILING', 'BODY_PAINT', 'WRAP', 'TINT_PPF'];

const schema = z
  .object({
    legalName: z.string().trim().min(3, 'validation.tooShort3').max(200, 'validation.tooLong'),
    legalId: z.string().trim().regex(/^[0-9A-Za-z-]{6,40}$/, 'validation.legalId'),
    kind: z.enum(PARTNER_KINDS),
    province: z.enum(PROVINCES),
    address: z.string().trim().min(5, 'validation.tooShort5').max(300, 'validation.tooLong'),
    latitude: coordinate(90),
    longitude: coordinate(180),
    phone: z.string().trim().regex(/^[0-9+ ]{8,20}$/, 'validation.phone'),
    email: z.string().trim().email('validation.email').max(200, 'validation.tooLong'),
    services: z.array(z.enum(PARTNER_SERVICES)),
    dailyCapacity: integer(1, 200),
    bays: integer(1, 20),
    slotMinutes: integer(15, 480),
    openingTime: time,
    closingTime: time,
    workingDays: z.array(z.enum(WEEK_DAYS)).min(1, 'validation.required'),
  })
  .superRefine((values, ctx) => {
    // add-servicios-carro: los aliados solo de servicios (detailing, latonería, wrap, polarizado) no hacen inspecciones.
    if (values.services.length === 0 && !CAR_SERVICE_ONLY_KINDS.includes(values.kind)) {
      ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['services'], message: 'validation.required' });
    }
    if (values.openingTime >= values.closingTime) {
      ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['closingTime'], message: 'validation.closingAfterOpening' });
    }
  });

type Values = z.infer<typeof schema>;

/**
 * Registro de un aliado (red-aliados "Registro y habilitacion"): queda PENDING hasta que un ADMIN lo apruebe.
 */
export function PartnerApplyPage() {
  const { t } = useTranslation();
  const fieldError = useFieldError();
  const mine = useMyPartners();
  const register = useRegisterPartner();
  const kindOptions = useEnumOptions(PARTNER_KINDS, 'partnerKind');
  const provinceOptions = useEnumOptions(PROVINCES, 'province');
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: {
      legalName: '',
      legalId: '',
      kind: 'CAR_WASH',
      province: 'SAN_JOSE',
      address: '',
      latitude: '',
      longitude: '',
      phone: '',
      email: '',
      services: ['PHOTO_SESSION'],
      dailyCapacity: '8',
      bays: '1',
      slotMinutes: '60',
      openingTime: '08:00',
      closingTime: '17:00',
      workingDays: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'],
    },
  });
  const { formState, handleSubmit, setValue } = form;

  const [location, setLocation] = useState<LocationLookupState>('idle');

  const fillMyLocation = () => {
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      setLocation('unsupported');
      return;
    }
    setLocation('locating');
    navigator.geolocation.getCurrentPosition(
      (position) => {
        setValue('latitude', position.coords.latitude.toFixed(6), { shouldValidate: true });
        setValue('longitude', position.coords.longitude.toFixed(6), { shouldValidate: true });
        setLocation('located');
      },
      (error) => setLocation(locationErrorState(error.code)),
      { enableHighAccuracy: true, timeout: LOCATION_TIMEOUT_MS, maximumAge: 60000 },
    );
  };

  const onSubmit = (values: Values) => {
    const body: PartnerProfileRequest = {
      legalName: values.legalName,
      legalId: values.legalId,
      kind: values.kind,
      countryCode: appConfig.country,
      province: values.province,
      address: values.address,
      latitude: Number(values.latitude),
      longitude: Number(values.longitude),
      phone: values.phone,
      email: values.email,
      services: values.services,
      dailyCapacity: Number(values.dailyCapacity),
      bays: Number(values.bays),
      slotMinutes: Number(values.slotMinutes),
      openingTime: values.openingTime,
      closingTime: values.closingTime,
      workingDays: values.workingDays,
    };
    register.mutate(body, { onSuccess: () => form.reset() });
  };

  return (
    <>
      <PageTitle subtitle={t('partnerApply.subtitle')}>{t('partnerApply.title')}</PageTitle>
      {mine.data && mine.data.length > 0 ? (
        <Card title={t('partnerApply.mineTitle')}>
          <ul>
            {mine.data.map((partner) => (
              <li key={partner.id}>
                {partner.legalName} <Badge tone={partner.status === 'ACTIVE' ? 'success' : 'neutral'}>
                  {t('partnerStatus.' + partner.status)}
                </Badge>
              </li>
            ))}
          </ul>
        </Card>
      ) : null}
      {register.isSuccess ? <Alert tone="success" title={t('partnerApply.submitted')} /> : null}
      <ErrorAlert error={register.error} />
      <form className="m-card m-form" noValidate onSubmit={handleSubmit(onSubmit)}>
        {/* La solicitud se envia entera (no hay borrador): al salir con datos escritos solo se puede descartar o seguir. */}
        <UnsavedChangesGuard when={formState.isDirty && !register.isPending} />
        <div className="m-form-grid">
          <TextField label={t('fields.legalName')} required error={fieldError(formState.errors.legalName)} {...form.register('legalName')} />
          <TextField label={t('fields.legalId')} required error={fieldError(formState.errors.legalId)} {...form.register('legalId')} />
          <SelectField label={t('backoffice.partners.kind')} options={kindOptions} {...form.register('kind')} />
          <SelectField label={t('fields.province')} options={provinceOptions} {...form.register('province')} />
          <TextField label={t('fields.address')} required error={fieldError(formState.errors.address)} {...form.register('address')} />
          <TextField
            label={t('fields.latitude')}
            hint={t('partnerApply.locationHint')}
            inputMode="decimal"
            required
            error={fieldError(formState.errors.latitude)}
            {...form.register('latitude')}
          />
          <TextField
            label={t('fields.longitude')}
            inputMode="decimal"
            required
            error={fieldError(formState.errors.longitude)}
            {...form.register('longitude')}
          />
          <TextField label={t('fields.phone')} inputMode="tel" required error={fieldError(formState.errors.phone)} {...form.register('phone')} />
          <TextField label={t('fields.email')} type="email" required error={fieldError(formState.errors.email)} {...form.register('email')} />
          <TextField label={t('fields.dailyCapacity')} inputMode="numeric" error={fieldError(formState.errors.dailyCapacity)} {...form.register('dailyCapacity')} />
          <TextField label={t('fields.bays')} inputMode="numeric" error={fieldError(formState.errors.bays)} {...form.register('bays')} />
          <TextField label={t('fields.slotMinutes')} inputMode="numeric" error={fieldError(formState.errors.slotMinutes)} {...form.register('slotMinutes')} />
          <TextField
            label={t('fields.openingTime')}
            hint={t('partnerApply.timesHint')}
            error={fieldError(formState.errors.openingTime)}
            {...form.register('openingTime')}
          />
          <TextField label={t('fields.closingTime')} error={fieldError(formState.errors.closingTime)} {...form.register('closingTime')} />
        </div>
        <div className="m-actions">
          <Button variant="secondary" loading={location === 'locating'} onClick={fillMyLocation}>
            {location === 'locating' ? t('partnerApply.location.locating') : t('partnerApply.useMyLocation')}
          </Button>
        </div>
        {location === 'located' ? <Alert tone="success" title={t('partnerApply.location.located')} /> : null}
        {location !== 'idle' && location !== 'locating' && location !== 'located' ? (
          <Alert tone="warning" title={t('partnerApply.location.' + location)}>
            {t('partnerApply.location.manual')}
          </Alert>
        ) : null}
        <fieldset>
          <legend>{t('fields.services')}</legend>
          {PARTNER_SERVICES.map((service) => (
            <CheckboxField key={service} label={t('partnerService.' + service)} value={service} {...form.register('services')} />
          ))}
          {formState.errors.services ? <p className="m-field__error">{fieldError(formState.errors.services)}</p> : null}
        </fieldset>
        <fieldset>
          <legend>{t('fields.workingDays')}</legend>
          {WEEK_DAYS.map((day) => (
            <CheckboxField key={day} label={t('weekDay.' + day)} value={day} {...form.register('workingDays')} />
          ))}
          {formState.errors.workingDays ? <p className="m-field__error">{fieldError(formState.errors.workingDays)}</p> : null}
        </fieldset>
        <div className="m-actions">
          <Button type="submit" loading={register.isPending}>
            {t('partnerApply.submit')}
          </Button>
        </div>
      </form>
    </>
  );
}
