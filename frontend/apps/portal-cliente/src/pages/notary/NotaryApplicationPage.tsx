import { useEffect, useId, useRef, useState } from 'react';
import { useFieldArray, useForm, type FieldErrors } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  NOTARY_ID_TYPES,
  POLICY_CURRENCIES,
  PROVINCES,
  SERVICE_MODALITIES,
  WEEK_DAYS,
  useMyNotaryApplication,
  useSaveNotaryApplication,
  useSubmitNotaryApplication,
  type ExpiryAlert,
  type NotaryApplication,
  type NotaryStatus,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  CheckboxField,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  Stepper,
  TextAreaField,
  TextField,
  useEnumOptions,
  useFieldError,
  useFormat,
  type Tone,
  UnsavedChangesGuard,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { NotaryConsentPanel } from './NotaryConsentPanel';
import { NotaryDocumentsStep } from './NotaryDocumentsStep';
import { NotaryErrorAlert } from './NotaryErrorAlert';
import { INSURER_SUGGESTIONS } from './insurers';
import { EMPTY_SLOT, emptyValues, notarySchema, toRequest, valuesFrom, type NotaryFormValues } from './notaryForm';
import { NOTARY_STEPS, collectStepIssues, type NotaryStepKey, type StepIssue } from './notarySteps';
import './notary.css';

const STEPS = NOTARY_STEPS;
type StepKey = NotaryStepKey;

const STATUS_TONES: Record<NotaryStatus, Tone> = {
  DRAFT: 'info',
  PENDING: 'info',
  CHANGES_REQUESTED: 'warning',
  ACTIVE: 'success',
  REJECTED: 'error',
  SUSPENDED: 'error',
};

const ALERT_TONES: Record<ExpiryAlert, Tone | 'neutral'> = {
  NONE: 'success',
  EXPIRING_SOON: 'warning',
  EXPIRED: 'error',
};

/** Estado de la solicitud, comentario de Motoria y, si esta aprobada, las vigencias de cada certificacion. */
function StatusPanel({ application }: { application: NotaryApplication }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const status = application.status;
  return (
    <>
      <Alert tone={STATUS_TONES[status]} title={t('notary.portal.statusTitle.' + status)}>
        <p>{t('notary.portal.statusBody.' + status)}</p>
        {application.decisionReason ? (
          <p className="m-pre">{t('notary.portal.decisionReason', { reason: application.decisionReason })}</p>
        ) : null}
        {application.submittedAt ? (
          <p className="m-field__hint">{t('notary.portal.submittedAt', { date: format.dateTime(application.submittedAt) })}</p>
        ) : null}
      </Alert>
      {status === 'ACTIVE' || status === 'SUSPENDED' ? (
        <Card title={t('notary.portal.credentialsTitle')}>
          <p className="m-notary-status">
            <Badge tone={application.assignable ? 'success' : 'warning'}>
              {application.assignable ? t('notary.portal.assignable') : t('notary.portal.notAssignable')}
            </Badge>
            <Badge tone={ALERT_TONES[application.expiryAlert]}>{t('notary.alert.' + application.expiryAlert)}</Badge>
          </p>
          <ul>
            {application.credentials
              .filter((credential) => credential.required)
              .map((credential) => (
                <li key={credential.credential}>
                  {t('notary.credential.' + credential.credential)}:{' '}
                  {credential.expiresOn ? t('notary.portal.expiresOn', { date: format.date(credential.expiresOn) }) : ''}{' '}
                  <Badge tone={ALERT_TONES[credential.alert]}>{t('notary.alert.' + credential.alert)}</Badge>{' '}
                  <Badge tone={credential.verified ? 'success' : 'warning'}>
                    {credential.verified ? t('notary.portal.verified') : t('notary.portal.notVerified')}
                  </Badge>
                </li>
              ))}
          </ul>
          <p className="m-field__hint">{t('notary.portal.renewalHint', { count: application.expiryWarningDays })}</p>
          <p>
            <Link className="m-appt-link" to="/notary/transfers">
              {t('transfers.notary.link')}
            </Link>
          </p>
        </Card>
      ) : null}
      <NotaryConsentPanel application={application} />
    </>
  );
}

function NotaryWizard({ application }: { application: NotaryApplication | null }) {
  const { t, i18n } = useTranslation();
  const fieldError = useFieldError();
  const insurerListId = useId();
  const save = useSaveNotaryApplication();
  const submit = useSubmitNotaryApplication();
  const [step, setStep] = useState(0);
  const [savedNotice, setSavedNotice] = useState(false);
  // Tras un intento fallido se muestra el resumen de errores de todos los pasos (se actualiza al corregir).
  const [showIssues, setShowIssues] = useState(false);
  const [pendingFocus, setPendingFocus] = useState<string | null>(null);
  const summaryRef = useRef<HTMLDivElement>(null);
  const idTypeOptions = useEnumOptions(NOTARY_ID_TYPES, 'notary.idType');
  const provinceOptions = useEnumOptions(PROVINCES, 'province');
  const dayOptions = useEnumOptions(WEEK_DAYS, 'notary.weekDay');
  const currencyOptions = useEnumOptions(POLICY_CURRENCIES, 'currency');

  const { register, control, handleSubmit, formState, reset, watch, setFocus } = useForm<NotaryFormValues>({
    resolver: zodResolver(notarySchema),
    defaultValues: application ? valuesFrom(application) : emptyValues(),
  });
  const hours = useFieldArray({ control, name: 'officeHours' });
  const errors = formState.errors;
  const hasSignature = watch('digitalSignature');

  const editable = !application || application.status !== 'PENDING';
  const canSubmit = application !== null && (['DRAFT', 'CHANGES_REQUESTED', 'REJECTED'] as NotaryStatus[]).includes(application.status);
  const stepKey: StepKey = STEPS[step] ?? 'person';
  const busy = save.isPending || submit.isPending;
  const dataConsentCurrent =
    application !== null && application.dataConsentVersion === application.currentDataConsentVersion;
  const termsCurrent = application !== null && application.termsVersion === application.currentTermsVersion;

  const issues = showIssues ? collectStepIssues(errors) : [];

  // El campo se enfoca despues de montar el paso que lo contiene.
  useEffect(() => {
    if (pendingFocus === null) return;
    setPendingFocus(null);
    const before = document.activeElement;
    setFocus(pendingFocus as keyof NotaryFormValues);
    // Campo deshabilitado o no montado: el foco va al resumen para que el lector de pantalla lo anuncie.
    if (document.activeElement === before) summaryRef.current?.focus();
  }, [pendingFocus, setFocus]);

  const openIssue = (issue: StepIssue) => {
    setStep(issue.stepIndex);
    setPendingFocus(issue.path);
  };

  const onInvalid = (invalid: FieldErrors<NotaryFormValues>) => {
    setSavedNotice(false);
    setShowIssues(true);
    const first = collectStepIssues(invalid)[0];
    if (first) openIssue(first);
  };

  const issueLabel = (issue: StepIssue) => {
    const key = 'notary.fields.' + issue.field;
    return i18n.exists(key) ? t(key) : t('notary.steps.' + issue.step);
  };

  const persist = (values: NotaryFormValues, then?: () => void) => {
    setSavedNotice(false);
    setShowIssues(false);
    save.mutate(toRequest(values), {
      onSuccess: (saved) => {
        reset(valuesFrom(saved));
        setSavedNotice(true);
        then?.();
      },
    });
  };
  const saveDraft = handleSubmit((values) => persist(values), onInvalid);
  // Salir con cambios sin guardar (UnsavedChangesGuard → «Guardar y salir»): valida y guarda el borrador.
  const saveBeforeExit = async (): Promise<boolean> => {
    let ok = false;
    await handleSubmit(async (values) => {
      setShowIssues(false);
      try {
        const saved = await save.mutateAsync(toRequest(values));
        reset(valuesFrom(saved));
        ok = true;
      } catch {
        // El error queda en save.error (NotaryErrorAlert).
      }
    }, onInvalid)();
    return ok;
  };
  const saveAndNext = handleSubmit(
    (values) => persist(values, () => setStep((current) => Math.min(current + 1, STEPS.length - 1))),
    onInvalid,
  );
  const sendApplication = handleSubmit((values) => persist(values, () => submit.mutate()), onInvalid);

  const stepperSteps = STEPS.map((key) => ({
    key,
    label: t('notary.steps.' + key),
    disabledReason: (key === 'documents' || key === 'review') && !application ? t('notary.portal.saveFirst') : null,
  }));

  return (
    <>
      {application ? <StatusPanel application={application} /> : null}
      <Stepper steps={stepperSteps} current={step} label={t('notary.steps.label')} busy={busy} onSelect={setStep} />
      {savedNotice && !save.isPending ? (
        <Alert tone="success">
          <p>{t('notary.portal.saved')}</p>
        </Alert>
      ) : null}
      {issues.length > 0 ? (
        <div ref={summaryRef} tabIndex={-1} className="m-notary-issues">
          <Alert tone="error" title={t('notary.portal.issuesTitle', { count: issues.length })}>
            <p>{t('notary.portal.issuesBody')}</p>
            <ul>
              {issues.map((issue) => (
                <li key={issue.path}>
                  <Button variant="link" onClick={() => openIssue(issue)}>
                    {t('notary.steps.' + issue.step)}: {issueLabel(issue)}
                  </Button>{' '}
                  — {t(issue.message)}
                </li>
              ))}
            </ul>
          </Alert>
        </div>
      ) : null}
      <NotaryErrorAlert error={save.error ?? submit.error} />

      <form className="m-form" noValidate onSubmit={(event) => event.preventDefault()}>
        <UnsavedChangesGuard when={editable && formState.isDirty} onSave={saveBeforeExit} />
        <fieldset className="m-notary-fieldset" disabled={!editable || busy}>
          {stepKey === 'person' ? (
            <Card title={t('notary.steps.person')}>
              <p>{t('notary.portal.personIntro')}</p>
              <div className="m-form-grid">
                <TextField label={t('notary.fields.fullName')} autoComplete="name" maxLength={200}
                  error={fieldError(errors.fullName)} {...register('fullName')} />
                <SelectField label={t('notary.fields.idType')} options={idTypeOptions} placeholder={t('common.select')}
                  error={fieldError(errors.idType)} {...register('idType')} />
                <TextField label={t('notary.fields.idNumber')} inputMode="numeric" autoComplete="off" maxLength={20}
                  hint={application?.idNumberLast4
                    ? t('notary.portal.idNumberKept', { last4: application.idNumberLast4 })
                    : t('notary.hints.idNumber')}
                  error={fieldError(errors.idNumber)} {...register('idNumber')} />
                <TextField label={t('notary.fields.professionalEmail')} type="email" autoComplete="email" maxLength={254}
                  error={fieldError(errors.professionalEmail)} {...register('professionalEmail')} />
                <TextField label={t('notary.fields.professionalPhone')} type="tel" autoComplete="tel" maxLength={30}
                  error={fieldError(errors.professionalPhone)} {...register('professionalPhone')} />
              </div>
            </Card>
          ) : null}

          {stepKey === 'bar' ? (
            <Card title={t('notary.steps.bar')}>
              <p>{t('notary.portal.barIntro')}</p>
              <div className="m-form-grid">
                <TextField label={t('notary.fields.barCardNumber')} inputMode="numeric" maxLength={10}
                  hint={t('notary.hints.barCardNumber')}
                  error={fieldError(errors.barCardNumber)} {...register('barCardNumber')} />
                <TextField label={t('notary.fields.barAdmissionDate')} type="date"
                  error={fieldError(errors.barAdmissionDate)} {...register('barAdmissionDate')} />
                <TextField label={t('notary.fields.barStandingCertificateDate')} type="date"
                  hint={t('notary.hints.barStandingCertificateDate')}
                  error={fieldError(errors.barStandingCertificateDate)} {...register('barStandingCertificateDate')} />
                <TextField label={t('notary.fields.barStandingValidUntil')} type="date"
                  hint={t('notary.hints.barStandingValidUntil')}
                  error={fieldError(errors.barStandingValidUntil)} {...register('barStandingValidUntil')} />
              </div>
              <CheckboxField label={t('notary.fields.barStandingDeclared')}
                error={fieldError(errors.barStandingDeclared)} {...register('barStandingDeclared')} />
            </Card>
          ) : null}

          {stepKey === 'dnn' ? (
            <Card title={t('notary.steps.dnn')}>
              <p>{t('notary.portal.dnnIntro')}</p>
              <div className="m-form-grid">
                <TextField label={t('notary.fields.dnnNotaryCode')} maxLength={20} autoCapitalize="characters"
                  hint={t('notary.hints.dnnNotaryCode')}
                  error={fieldError(errors.dnnNotaryCode)} {...register('dnnNotaryCode')} />
                <TextField label={t('notary.fields.dnnEnabledSince')} type="date"
                  error={fieldError(errors.dnnEnabledSince)} {...register('dnnEnabledSince')} />
                <TextField label={t('notary.fields.dnnCertificateExpiresOn')} type="date"
                  hint={t('notary.hints.dnnCertificateExpiresOn')}
                  error={fieldError(errors.dnnCertificateExpiresOn)} {...register('dnnCertificateExpiresOn')} />
              </div>
              <CheckboxField label={t('notary.fields.dnnNoSuspensionDeclared')}
                error={fieldError(errors.dnnNoSuspensionDeclared)} {...register('dnnNoSuspensionDeclared')} />
              <h3 className="m-card__title">{t('notary.portal.signatureTitle')}</h3>
              <CheckboxField label={t('notary.fields.digitalSignature')} {...register('digitalSignature')} />
              {hasSignature ? (
                <div className="m-form-grid">
                  <TextField label={t('notary.fields.digitalSignatureExpiresOn')} type="date"
                    hint={t('notary.hints.digitalSignatureExpiresOn')}
                    error={fieldError(errors.digitalSignatureExpiresOn)} {...register('digitalSignatureExpiresOn')} />
                </div>
              ) : null}
            </Card>
          ) : null}

          {stepKey === 'office' ? (
            <Card title={t('notary.steps.office')}>
              <div className="m-form-grid">
                <TextField label={t('notary.fields.officeName')} maxLength={150} hint={t('notary.hints.officeName')}
                  error={fieldError(errors.officeName)} {...register('officeName')} />
                <SelectField label={t('notary.fields.officeProvince')} options={provinceOptions} placeholder={t('common.select')}
                  error={fieldError(errors.officeProvince)} {...register('officeProvince')} />
                <TextField label={t('notary.fields.officeCanton')} maxLength={80}
                  error={fieldError(errors.officeCanton)} {...register('officeCanton')} />
                <TextField label={t('notary.fields.officeDistrict')} maxLength={80}
                  error={fieldError(errors.officeDistrict)} {...register('officeDistrict')} />
                <TextField label={t('notary.fields.officePhone')} type="tel" maxLength={30}
                  error={fieldError(errors.officePhone)} {...register('officePhone')} />
              </div>
              <TextAreaField label={t('notary.fields.officeAddress')} rows={2} maxLength={500}
                error={fieldError(errors.officeAddress)} {...register('officeAddress')} />

              <fieldset className="m-notary-fieldset">
                <legend className="m-field__label">{t('notary.fields.officeHours')}</legend>
                {hours.fields.map((slot, index) => (
                  <div className="m-notary-slot" key={slot.id}>
                    <SelectField label={t('notary.portal.day')} options={dayOptions}
                      {...register(`officeHours.${index}.day` as const)} />
                    <TextField label={t('notary.portal.opensAt')} type="time"
                      error={fieldError(errors.officeHours?.[index]?.opensAt)}
                      {...register(`officeHours.${index}.opensAt` as const)} />
                    <TextField label={t('notary.portal.closesAt')} type="time"
                      error={fieldError(errors.officeHours?.[index]?.closesAt)}
                      {...register(`officeHours.${index}.closesAt` as const)} />
                    <Button variant="secondary" onClick={() => hours.remove(index)}
                      aria-label={t('notary.portal.removeSlotAria', { number: index + 1 })}>
                      {t('notary.portal.removeSlot')}
                    </Button>
                  </div>
                ))}
                <Button variant="secondary" disabled={hours.fields.length >= 21} onClick={() => hours.append({ ...EMPTY_SLOT })}>
                  {t('notary.portal.addSlot')}
                </Button>
              </fieldset>

              <fieldset className="m-notary-choices">
                <legend>{t('notary.fields.serviceModalities')}</legend>
                {SERVICE_MODALITIES.map((modality) => (
                  <CheckboxField key={modality} label={t('notary.modality.' + modality)} value={modality}
                    {...register('serviceModalities')} />
                ))}
              </fieldset>

              <CheckboxField label={t('notary.fields.offersDigitalDeed')} disabled={!hasSignature}
                error={fieldError(errors.offersDigitalDeed)} {...register('offersDigitalDeed')} />
              <p className="m-field__hint">{t('notary.hints.offersDigitalDeed')}</p>

              <fieldset className="m-notary-choices m-notary-choices--wide">
                <legend>{t('notary.fields.coverageProvinces')}</legend>
                {PROVINCES.map((province) => (
                  <CheckboxField key={province} label={t('province.' + province)} value={province}
                    {...register('coverageProvinces')} />
                ))}
              </fieldset>
            </Card>
          ) : null}

          {stepKey === 'policy' ? (
            <Card title={t('notary.steps.policy')}>
              <p>{t('notary.portal.policyIntro')}</p>
              <div className="m-form-grid">
                <TextField label={t('notary.fields.policyInsurer')} maxLength={120} list={insurerListId}
                  hint={t('notary.hints.policyInsurer')}
                  error={fieldError(errors.policyInsurer)} {...register('policyInsurer')} />
                <TextField label={t('notary.fields.policyNumber')} maxLength={60}
                  error={fieldError(errors.policyNumber)} {...register('policyNumber')} />
                <TextField label={t('notary.fields.policyAmount')} inputMode="decimal" maxLength={17}
                  error={fieldError(errors.policyAmount)} {...register('policyAmount')} />
                <SelectField label={t('notary.fields.policyCurrency')} options={currencyOptions} placeholder={t('common.select')}
                  error={fieldError(errors.policyCurrency)} {...register('policyCurrency')} />
                <TextField label={t('notary.fields.policyValidFrom')} type="date"
                  error={fieldError(errors.policyValidFrom)} {...register('policyValidFrom')} />
                <TextField label={t('notary.fields.policyValidUntil')} type="date"
                  error={fieldError(errors.policyValidUntil)} {...register('policyValidUntil')} />
              </div>
              <datalist id={insurerListId}>
                {INSURER_SUGGESTIONS.map((insurer) => (
                  <option key={insurer} value={insurer} />
                ))}
              </datalist>
            </Card>
          ) : null}

          {stepKey === 'review' ? (
            <Card title={t('notary.steps.review')}>
              <p>{t('notary.portal.reviewIntro')}</p>
              {/* Solo se otorgan aqui; un consentimiento vigente se retira en el panel de consentimientos (design D13). */}
              {dataConsentCurrent ? (
                <p className="m-field__hint">{t('notary.portal.consentAlreadyGiven', { name: t('notary.consent.DATA_PROCESSING') })}</p>
              ) : (
                <CheckboxField
                  label={t('notary.portal.dataConsent', { version: application?.currentDataConsentVersion ?? '' })}
                  {...register('dataConsent')}
                />
              )}
              {termsCurrent ? (
                <p className="m-field__hint">{t('notary.portal.consentAlreadyGiven', { name: t('notary.consent.TERMS') })}</p>
              ) : (
                <CheckboxField
                  label={t('notary.portal.termsAccepted', { version: application?.currentTermsVersion ?? '' })}
                  {...register('termsAccepted')}
                />
              )}
              <p className="m-field__hint">{t('notary.portal.verificationNote')}</p>
            </Card>
          ) : null}
        </fieldset>
      </form>

      {stepKey === 'documents' && application ? (
        <NotaryDocumentsStep application={application} editable={editable} />
      ) : null}

      <div className="m-notary-nav">
        <Button variant="secondary" disabled={step === 0 || busy} onClick={() => setStep((current) => Math.max(current - 1, 0))}>
          {t('common.previous')}
        </Button>
        {editable ? (
          <div className="m-actions">
            <Button variant="secondary" loading={save.isPending} onClick={() => void saveDraft()}>
              {t('notary.portal.saveDraft')}
            </Button>
            {stepKey === 'review' ? (
              <Button loading={submit.isPending} disabled={!canSubmit} onClick={() => void sendApplication()}>
                {t('notary.portal.submit')}
              </Button>
            ) : (
              <Button loading={save.isPending} onClick={() => void saveAndNext()}>
                {t('notary.portal.saveAndContinue')}
              </Button>
            )}
          </div>
        ) : (
          <Button disabled={step >= STEPS.length - 1} onClick={() => setStep((current) => Math.min(current + 1, STEPS.length - 1))}>
            {t('common.next')}
          </Button>
        )}
      </div>
    </>
  );
}

/** «Trabaje con Motoria como notario»: autoinscripcion del notario o abogado (add-inscripcion-notarios). */
export function NotaryApplicationPage() {
  const { t } = useTranslation();
  const mine = useMyNotaryApplication();
  return (
    <>
      <PageTitle subtitle={t('notary.portal.subtitle')}>{t('notary.portal.title')}</PageTitle>
      {mine.isLoading ? <Loading /> : null}
      <ErrorAlert error={mine.error} />
      {/* Se monta una sola vez: al guardar por primera vez la solicitud llega por la cache y el formulario conserva el paso. */}
      {mine.isSuccess ? <NotaryWizard application={mine.data} /> : null}
    </>
  );
}
