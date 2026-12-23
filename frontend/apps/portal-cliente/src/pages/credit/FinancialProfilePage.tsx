import { useState, type FormEvent, type ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  EMPLOYMENT_TYPES,
  creditReadiness,
  parseAmount,
  useDeleteFinancialProfile,
  useMyFinancialProfile,
  useSaveFinancialProfile,
  type EmploymentType,
  type FinancialProfile,
  type LoanCurrency,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  Dialog,
  ErrorAlert,
  Loading,
  PageTitle,
  SaveStatus,
  SelectField,
  TextField,
  useEnumOptions,
  useFormat,
  UnsavedChangesGuard,
  saveStateOf,
} from '@motoria/ui';
import { appConfig } from '../../config';
import './credit.css';

const LOAN_CURRENCIES: readonly LoanCurrency[] = ['CRC', 'USD'];

interface Draft {
  currency: LoanCurrency;
  netMonthlyIncome: string;
  otherMonthlyIncome: string;
  monthlyExpenses: string;
  monthlyDebtPayments: string;
  employmentType: EmploymentType | '';
  employmentMonths: string;
}

function draftFrom(profile: FinancialProfile | null): Draft {
  const text = (value: number | null | undefined) => (value === null || value === undefined ? '' : String(value));
  return {
    currency: profile?.currency ?? (appConfig.currency === 'USD' ? 'USD' : 'CRC'),
    netMonthlyIncome: text(profile?.netMonthlyIncome),
    otherMonthlyIncome: profile ? text(profile.otherMonthlyIncome) : '0',
    monthlyExpenses: text(profile?.monthlyExpenses),
    monthlyDebtPayments: profile ? text(profile.monthlyDebtPayments) : '0',
    employmentType: profile?.employmentType ?? '',
    employmentMonths: text(profile?.employmentMonths),
  };
}

type DraftErrors = Partial<Record<keyof Draft, string>>;

function ProfileForm({
  profile,
  save,
}: {
  profile: FinancialProfile | null;
  save: ReturnType<typeof useSaveFinancialProfile>;
}) {
  const { t } = useTranslation();
  const [draft, setDraft] = useState<Draft>(() => draftFrom(profile));
  const [errors, setErrors] = useState<DraftErrors>({});
  // Lo ultimo que confirmo el servidor, tal como se escribio: lo demas son cambios sin guardar.
  const [baseline, setBaseline] = useState(() => JSON.stringify(draftFrom(profile)));
  const dirty = JSON.stringify(draft) !== baseline;
  const currencyOptions = useEnumOptions(LOAN_CURRENCIES, 'currency');
  const employmentOptions = useEnumOptions(EMPLOYMENT_TYPES, 'credit.employmentType');
  const set = <K extends keyof Draft>(key: K, value: Draft[K]) => setDraft((previous) => ({ ...previous, [key]: value }));

  /** Valida y guarda; true si el servidor confirmo. Lo usan el boton «Guardar» y la guarda de salida. */
  const persist = async (): Promise<boolean> => {
    const next: DraftErrors = {};
    const income = parseAmount(draft.netMonthlyIncome);
    const other = draft.otherMonthlyIncome.trim() === '' ? 0 : parseAmount(draft.otherMonthlyIncome);
    const expenses = parseAmount(draft.monthlyExpenses);
    const debts = draft.monthlyDebtPayments.trim() === '' ? 0 : parseAmount(draft.monthlyDebtPayments);
    const months = Number(draft.employmentMonths);
    if (income === null || income <= 0) next.netMonthlyIncome = t('credit.profile.incomeRequired');
    if (other === null) next.otherMonthlyIncome = t('credit.profile.required');
    if (expenses === null) next.monthlyExpenses = t('credit.profile.required');
    if (debts === null) next.monthlyDebtPayments = t('credit.profile.required');
    if (draft.employmentType === '') next.employmentType = t('validation.required');
    if (draft.employmentMonths.trim() === '' || !Number.isInteger(months) || months < 0 || months > 600) {
      next.employmentMonths = t('credit.profile.monthsInvalid');
    }
    setErrors(next);
    if (Object.keys(next).length > 0 || income === null || expenses === null || draft.employmentType === '') return false;
    const snapshot = JSON.stringify(draft);
    try {
      await save.mutateAsync({
        currency: draft.currency,
        netMonthlyIncome: income,
        otherMonthlyIncome: other ?? 0,
        monthlyExpenses: expenses,
        monthlyDebtPayments: debts ?? 0,
        employmentType: draft.employmentType,
        employmentMonths: months,
      });
      setBaseline(snapshot);
      return true;
    } catch {
      // El error queda en save.error, que la pagina muestra; lo escrito se conserva.
      return false;
    }
  };

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void persist();
  };

  const amount = (key: 'netMonthlyIncome' | 'otherMonthlyIncome' | 'monthlyExpenses' | 'monthlyDebtPayments', required: boolean) => (
    <TextField
      label={t('credit.profile.' + key)}
      hint={t('credit.profile.' + key + 'Hint')}
      inputMode="decimal"
      autoComplete="off"
      required={required}
      error={errors[key]}
      value={draft[key]}
      onChange={(event) => set(key, event.target.value)}
    />
  );

  return (
    <form className="m-form" noValidate onSubmit={submit}>
      <UnsavedChangesGuard when={dirty} onSave={persist} />
      <SelectField
        label={t('credit.profile.currency')}
        hint={t('credit.profile.currencyHint')}
        options={currencyOptions}
        required
        value={draft.currency}
        onChange={(event) => set('currency', event.target.value as LoanCurrency)}
      />
      <div className="m-form-grid">
        {amount('netMonthlyIncome', true)}
        {amount('otherMonthlyIncome', false)}
        {amount('monthlyExpenses', true)}
        {amount('monthlyDebtPayments', false)}
        <SelectField
          label={t('credit.profile.employmentType')}
          hint={t('credit.profile.employmentTypeHint')}
          options={employmentOptions}
          placeholder={t('common.select')}
          required
          error={errors.employmentType}
          value={draft.employmentType}
          onChange={(event) => set('employmentType', event.target.value as EmploymentType | '')}
        />
        <TextField
          label={t('credit.profile.employmentMonths')}
          hint={t('credit.profile.employmentMonthsHint')}
          type="number"
          inputMode="numeric"
          min={0}
          max={600}
          step={1}
          required
          error={errors.employmentMonths}
          value={draft.employmentMonths}
          onChange={(event) => set('employmentMonths', event.target.value)}
        />
      </div>
      <p className="m-text-muted">{t('credit.profile.privacy')}</p>
      <ErrorAlert error={save.error} />
      {save.isSuccess ? <Alert tone="success" title={t('credit.profile.saved')} /> : null}
      <SaveStatus state={saveStateOf({ dirty, saving: save.isPending, saved: save.isSuccess })} />
      <div className="m-actions">
        <Button type="submit" loading={save.isPending}>
          {t('credit.profile.save')}
        </Button>
      </div>
    </form>
  );
}

function ReadinessItem({ done, label, fix }: { done: boolean; label: string; fix: ReactNode }) {
  const { t } = useTranslation();
  return (
    <li className="m-credit-check">
      <Badge tone={done ? 'success' : 'warning'}>{done ? t('credit.profile.done') : t('credit.profile.pending')}</Badge>
      <span className="m-credit-check__label">{label}</span>
      {!done ? <span className="m-credit-check__fix">{fix}</span> : null}
    </li>
  );
}

/** Mi perfil financiero (add-estudio-crediticio): ingresos, gastos y deudas declarados, y lo que falta para solicitar. */
export function FinancialProfilePage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const query = useMyFinancialProfile();
  const remove = useDeleteFinancialProfile();
  const save = useSaveFinancialProfile();
  const [confirmDelete, setConfirmDelete] = useState(false);
  const data = query.data;
  const profile = data?.profile ?? null;
  const readiness = creditReadiness(data);

  return (
    <>
      <PageTitle subtitle={t('credit.profile.subtitle')}>{t('credit.profile.title')}</PageTitle>
      <p>
        <Link to="/credit/applications">{t('credit.profile.goApplications')}</Link>
      </p>
      {query.isLoading ? <Loading /> : null}
      <ErrorAlert error={query.error} />
      {data ? (
        <>
          <Card title={t('credit.profile.readinessTitle')}>
            <p>{t('credit.profile.readinessIntro')}</p>
            <ul className="m-credit-checklist">
              <ReadinessItem
                done={readiness.identity}
                label={t('credit.profile.identity')}
                fix={<Link to="/identity">{t('credit.profile.identityFix')}</Link>}
              />
              <ReadinessItem
                done={readiness.consent}
                label={t('credit.profile.consent')}
                fix={<Link to="/consents">{t('credit.profile.consentFix')}</Link>}
              />
              <ReadinessItem
                done={readiness.profile}
                label={t('credit.profile.profileDone')}
                fix={<a href="#credit-profile-form">{t('credit.profile.profileFix')}</a>}
              />
            </ul>
          </Card>

          {profile ? (
            <Card title={t('credit.profile.summaryTitle')}>
              <dl className="m-dl">
                <div className="m-dl__row">
                  <dt>{t('credit.profile.totalIncome')}</dt>
                  <dd>{format.price(profile.totalIncome, profile.currency)}</dd>
                </div>
                <div className="m-dl__row">
                  <dt>{t('credit.profile.commitments')}</dt>
                  <dd>{format.price(profile.monthlyExpenses + profile.monthlyDebtPayments, profile.currency)}</dd>
                </div>
                <div className="m-dl__row">
                  <dt>{t('credit.profile.freeMonthly')}</dt>
                  <dd>
                    <strong>{format.price(profile.freeMonthly, profile.currency)}</strong>
                  </dd>
                </div>
              </dl>
              <p className="m-text-muted">{t('credit.profile.updatedAt', { date: format.dateTime(profile.updatedAt) })}</p>
            </Card>
          ) : null}

          <section id="credit-profile-form">
            <Card title={t('credit.profile.formTitle')}>
              <ProfileForm key={profile?.updatedAt ?? 'new'} profile={profile} save={save} />
            </Card>
          </section>

          {remove.isSuccess && !profile ? <Alert tone="success" title={t('credit.profile.deleted')} /> : null}
          {profile ? (
            <p>
              <Button variant="danger" aria-haspopup="dialog" onClick={() => setConfirmDelete(true)}>
                {t('credit.profile.delete')}
              </Button>
            </p>
          ) : null}
        </>
      ) : null}

      <Dialog
        open={confirmDelete}
        title={t('credit.profile.deleteTitle')}
        onClose={() => setConfirmDelete(false)}
        footer={
          <>
            <Button variant="secondary" onClick={() => setConfirmDelete(false)}>
              {t('common.cancel')}
            </Button>
            <Button
              variant="danger"
              loading={remove.isPending}
              onClick={() =>
                remove.mutate(undefined, {
                  onSuccess: () => {
                    save.reset();
                    setConfirmDelete(false);
                  },
                })
              }
            >
              {t('credit.profile.deleteConfirm')}
            </Button>
          </>
        }
      >
        <p>{t('credit.profile.deleteBody')}</p>
        <ErrorAlert error={remove.error} />
      </Dialog>
    </>
  );
}
