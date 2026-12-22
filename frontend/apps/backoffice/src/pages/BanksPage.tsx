import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  useAddBankOperator,
  useAdminBanks,
  useRemoveBankOperator,
  useSaveAdminLoanProduct,
  useSaveBank,
  type Bank,
  type LoanProduct,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  CheckboxField,
  EmptyState,
  ErrorAlert,
  LoanProductForm,
  LoanProductTable,
  Loading,
  PageTitle,
  TextField,
  useFormat,
} from '@motoria/ui';
import { BankAgreementSection } from './BankAgreementSection';
import { ComparisonSettingsSection } from './ComparisonSettingsSection';

/** Alta o edicion de un banco (solo ADMIN). */
function BankForm({ bank, onDone }: { bank: Bank | null; onDone: () => void }) {
  const { t } = useTranslation();
  const save = useSaveBank();
  const [name, setName] = useState(bank?.name ?? '');
  const [contactEmail, setContactEmail] = useState(bank?.contactEmail ?? '');
  const [website, setWebsite] = useState(bank?.website ?? '');
  const [active, setActive] = useState(bank?.active ?? true);
  const websiteInvalid = website.trim() !== '' && !/^https:\/\/\S+$/.test(website.trim());

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (name.trim() === '' || websiteInvalid) return;
    save.mutate(
      {
        id: bank?.id,
        body: {
          name: name.trim(),
          contactEmail: contactEmail.trim() === '' ? null : contactEmail.trim(),
          website: website.trim() === '' ? null : website.trim(),
          active,
        },
      },
      { onSuccess: onDone },
    );
  };

  return (
    <Card title={bank ? t('backoffice.banks.editTitle', { name: bank.name }) : t('backoffice.banks.newTitle')}>
      <form className="m-form" noValidate onSubmit={submit}>
        <div className="m-form-grid">
          <TextField
            label={t('backoffice.banks.name')}
            required
            maxLength={120}
            value={name}
            onChange={(event) => setName(event.target.value)}
          />
          <TextField
            label={t('backoffice.banks.contactEmail')}
            type="email"
            maxLength={254}
            value={contactEmail}
            onChange={(event) => setContactEmail(event.target.value)}
          />
          <TextField
            label={t('backoffice.banks.website')}
            hint={t('backoffice.banks.websiteHint')}
            type="url"
            maxLength={300}
            error={websiteInvalid ? t('backoffice.banks.websiteHint') : undefined}
            value={website}
            onChange={(event) => setWebsite(event.target.value)}
          />
        </div>
        <CheckboxField
          label={t('backoffice.banks.active')}
          checked={active}
          onChange={(event) => setActive(event.target.checked)}
        />
        <ErrorAlert error={save.error} />
        <div className="m-actions">
          <Button type="submit" loading={save.isPending} disabled={name.trim() === ''}>
            {t('backoffice.banks.save')}
          </Button>
          <Button variant="secondary" onClick={onDone}>
            {t('common.cancel')}
          </Button>
        </div>
      </form>
    </Card>
  );
}

function OperatorsSection({ bank, canEdit }: { bank: Bank; canEdit: boolean }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const add = useAddBankOperator();
  const remove = useRemoveBankOperator();
  const [email, setEmail] = useState('');

  return (
    <section>
      <h3>{t('backoffice.banks.operatorsTitle')}</h3>
      <p className="m-text-muted">{t('backoffice.banks.operatorsHint')}</p>
      {bank.operators.length === 0 ? <p className="m-empty">{t('backoffice.banks.noOperators')}</p> : null}
      {bank.operators.length > 0 ? (
        <ul>
          {bank.operators.map((operator) => {
            const label = operator.email ?? t('backoffice.banks.unknownEmail');
            return (
              <li key={operator.userId}>
                <strong>{label}</strong>{' '}
                <span className="m-text-muted">
                  {t('backoffice.banks.operatorAddedAt', { date: format.date(operator.addedAt) })}
                </span>{' '}
                {canEdit ? (
                  <Button
                    variant="link"
                    aria-label={t('backoffice.banks.removeOperatorLabel', { email: label })}
                    loading={remove.isPending && remove.variables?.userId === operator.userId}
                    onClick={() => remove.mutate({ bankId: bank.id, userId: operator.userId })}
                  >
                    {t('backoffice.banks.removeOperator')}
                  </Button>
                ) : null}
              </li>
            );
          })}
        </ul>
      ) : null}
      <ErrorAlert error={remove.error} />
      {canEdit ? (
        <form
          className="m-form"
          noValidate
          onSubmit={(event) => {
            event.preventDefault();
            if (email.trim() === '') return;
            add.mutate({ bankId: bank.id, email: email.trim() }, { onSuccess: () => setEmail('') });
          }}
        >
          <TextField
            label={t('backoffice.banks.operatorEmail')}
            hint={t('backoffice.banks.operatorEmailHint')}
            type="email"
            maxLength={254}
            value={email}
            onChange={(event) => setEmail(event.target.value)}
          />
          <ErrorAlert error={add.error} />
          <div className="m-actions">
            <Button type="submit" variant="secondary" loading={add.isPending} disabled={email.trim() === ''}>
              {t('backoffice.banks.addOperator')}
            </Button>
          </div>
        </form>
      ) : null}
    </section>
  );
}

function ProductsSection({ bank, canEdit }: { bank: Bank; canEdit: boolean }) {
  const { t } = useTranslation();
  const save = useSaveAdminLoanProduct();
  // undefined: sin formulario; null: condicion nueva; un producto: edicion.
  const [editing, setEditing] = useState<LoanProduct | null | undefined>(undefined);
  const open = (product: LoanProduct | null | undefined) => {
    save.reset();
    setEditing(product);
  };

  return (
    <section>
      <h3>{t('backoffice.banks.productsTitle')}</h3>
      <LoanProductTable products={bank.products} onEdit={canEdit ? (product) => open(product) : undefined} />
      {save.isSuccess && editing === undefined ? <Alert tone="success" title={t('credit.product.saved')} /> : null}
      {canEdit && editing !== undefined ? (
        <Card title={editing ? t('credit.product.editTitle', { name: editing.name }) : t('credit.product.newTitle')}>
          <LoanProductForm
            key={editing?.id ?? 'new'}
            product={editing}
            saving={save.isPending}
            error={save.error}
            onSubmit={(body) =>
              save.mutate({ bankId: bank.id, id: editing?.id, body }, { onSuccess: () => setEditing(undefined) })
            }
            onCancel={() => open(undefined)}
          />
        </Card>
      ) : null}
      {canEdit && editing === undefined ? (
        <div className="m-actions">
          <Button variant="secondary" onClick={() => open(null)}>
            {t('credit.product.add')}
          </Button>
        </div>
      ) : null}
    </section>
  );
}

function BankCard({ bank, canEdit }: { bank: Bank; canEdit: boolean }) {
  const { t } = useTranslation();
  const [editing, setEditing] = useState(false);
  if (editing) return <BankForm bank={bank} onDone={() => setEditing(false)} />;
  return (
    <Card
      title={bank.name}
      actions={
        canEdit ? (
          <Button variant="secondary" onClick={() => setEditing(true)}>
            {t('backoffice.banks.edit')}
          </Button>
        ) : undefined
      }
    >
      <p>
        <Badge tone={bank.active ? 'success' : 'neutral'}>
          {bank.active ? t('backoffice.banks.activeBadge') : t('backoffice.banks.inactiveBadge')}
        </Badge>{' '}
        {bank.contactEmail ? (
          <a href={'mailto:' + bank.contactEmail}>{bank.contactEmail}</a>
        ) : (
          <span className="m-text-muted">{t('backoffice.banks.noContact')}</span>
        )}
        {bank.website ? (
          <>
            {' · '}
            <a href={bank.website} target="_blank" rel="noopener noreferrer">
              {bank.website}
            </a>
          </>
        ) : null}
      </p>
      <ProductsSection bank={bank} canEdit={canEdit} />
      <BankAgreementSection bank={bank} canEdit={canEdit} />
      <OperatorsSection bank={bank} canEdit={canEdit} />
    </Card>
  );
}

/** Bancos y credito (add-estudio-crediticio): el ADMIN administra bancos, condiciones y operadores; BACKOFFICE lee. */
export function BanksPage({ canEdit }: { canEdit: boolean }) {
  const { t } = useTranslation();
  const banks = useAdminBanks();
  const [creating, setCreating] = useState(false);
  const items = banks.data ?? [];

  return (
    <>
      <PageTitle subtitle={t('backoffice.banks.subtitle')}>{t('backoffice.banks.title')}</PageTitle>
      {!canEdit ? <Alert tone="info">{t('backoffice.banks.readOnly')}</Alert> : null}
      {canEdit && !creating ? (
        <p>
          <Button onClick={() => setCreating(true)}>{t('backoffice.banks.add')}</Button>
        </p>
      ) : null}
      {creating ? <BankForm bank={null} onDone={() => setCreating(false)} /> : null}
      {banks.isLoading ? <Loading /> : null}
      <ErrorAlert error={banks.error} />
      {banks.data && items.length === 0 ? <EmptyState>{t('backoffice.banks.empty')}</EmptyState> : null}
      {items.map((bank) => (
        <BankCard key={bank.id} bank={bank} canEdit={canEdit} />
      ))}
      <ComparisonSettingsSection canEdit={canEdit} />
    </>
  );
}
