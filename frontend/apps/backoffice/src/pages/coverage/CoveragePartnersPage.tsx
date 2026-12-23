import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  COVERAGE_PARTNER_TYPES,
  COVERAGE_PRODUCTS,
  RULE_EVENTS,
  RULE_MODES,
  useCoverageAdminPartners,
  useCoverageAgreements,
  useSaveCoverageAgreement,
  useSaveCoveragePartner,
  type CoverageAgreement,
  type CoveragePartner,
  type CoveragePartnerType,
  type CoverageProduct,
  type RemunerationRule,
  type RuleEvent,
  type RuleMode,
} from '@motoria/api';
import {
  Badge,
  Button,
  Card,
  CheckboxField,
  ComboboxField,
  Dialog,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  TextAreaField,
  TextField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { localToIso, optionalNumber, optionalText } from './shared';
import './coverage.css';

/** Aliados (aseguradoras, garantias, bancos) y sus convenios con reglas de remuneracion. Solo el ADMIN edita. */
export function CoveragePartnersPage({ canEdit }: { canEdit: boolean }) {
  const { t } = useTranslation();
  const format = useFormat('USD');
  const partners = useCoverageAdminPartners();
  const agreements = useCoverageAgreements();
  const [editingPartner, setEditingPartner] = useState<CoveragePartner | 'new' | null>(null);
  const [editingAgreement, setEditingAgreement] = useState<CoverageAgreement | 'new' | null>(null);

  return (
    <>
      <PageTitle subtitle={t('coverage.bo.partnersIntro')}>{t('coverage.bo.partnersTitle')}</PageTitle>
      <ErrorAlert error={partners.error ?? agreements.error} />
      {partners.isLoading ? <Loading /> : null}
      <Card
        title={t('coverage.nav.partners')}
        actions={canEdit ? <Button onClick={() => setEditingPartner('new')}>{t('coverage.bo.newPartner')}</Button> : undefined}
      >
        {partners.data && partners.data.length === 0 ? <EmptyState>{t('coverage.bo.empty')}</EmptyState> : null}
        {partners.data && partners.data.length > 0 ? (
          <table className="m-table">
            <thead>
              <tr>
                <th>{t('coverage.bo.name')}</th>
                <th>{t('coverage.bo.type')}</th>
                <th>{t('coverage.bo.whatsapp')}</th>
                <th>{t('coverage.bo.status')}</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {partners.data.map((partner) => (
                <tr key={partner.id}>
                  <td>
                    {partner.name}
                    {partner.demo ? (
                      <>
                        {' '}
                        <Badge tone="neutral">{t('coverage.dialog.demo')}</Badge>
                      </>
                    ) : null}
                  </td>
                  <td>
                    {t('coverage.partnerType.' + partner.type)}
                    {partner.license ? <span className="m-field__hint"> · {partner.license}</span> : null}
                  </td>
                  <td>{partner.whatsapp ?? '—'}</td>
                  <td>
                    <Badge tone={partner.active ? 'success' : 'neutral'}>{partner.active ? t('coverage.bo.active') : '—'}</Badge>
                  </td>
                  <td>
                    {canEdit ? (
                      <Button variant="secondary" onClick={() => setEditingPartner(partner)}>
                        {t('coverage.bo.editPartner')}
                      </Button>
                    ) : null}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : null}
      </Card>
      <Card
        title={t('coverage.bo.agreements')}
        actions={
          canEdit && (partners.data?.length ?? 0) > 0 ? (
            <Button onClick={() => setEditingAgreement('new')}>{t('coverage.bo.newAgreement')}</Button>
          ) : undefined
        }
      >
        {agreements.data && agreements.data.length === 0 ? <EmptyState>{t('coverage.bo.empty')}</EmptyState> : null}
        {agreements.data && agreements.data.length > 0 ? (
          <table className="m-table">
            <thead>
              <tr>
                <th>{t('coverage.bo.reference')}</th>
                <th>{t('coverage.bo.product')}</th>
                <th>{t('coverage.bo.validFrom')}</th>
                <th>{t('coverage.bo.status')}</th>
                <th>{t('coverage.bo.rules')}</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {agreements.data.map((agreement) => (
                <tr key={agreement.id}>
                  <td>
                    {agreement.partnerName}
                    <br />
                    <span className="m-field__hint">{agreement.reference ?? ''}</span>
                  </td>
                  <td>{t('coverage.product.' + agreement.product)}</td>
                  <td>
                    {format.date(agreement.validFrom)}
                    {agreement.validUntil ? ' – ' + format.date(agreement.validUntil) : ''}
                  </td>
                  <td>
                    <Badge tone={agreement.inForce ? 'success' : 'neutral'}>
                      {agreement.inForce ? t('coverage.bo.inForce') : t('coverage.bo.notInForce')}
                    </Badge>{' '}
                    <Badge tone={agreement.payable ? 'success' : 'warning'}>
                      {agreement.payable ? t('coverage.bo.payable') : t('coverage.bo.notPayable')}
                    </Badge>
                  </td>
                  <td>
                    {agreement.rules.map((rule) => (
                      <div key={rule.event}>
                        {t('coverage.ruleEvent.' + rule.event)}:{' '}
                        {rule.mode === 'FIXED' ? format.price(rule.amount, agreement.currency) : (rule.percent ?? 0) + ' %'}
                      </div>
                    ))}
                  </td>
                  <td>
                    {canEdit ? (
                      <Button variant="secondary" onClick={() => setEditingAgreement(agreement)}>
                        {t('coverage.bo.editAgreement')}
                      </Button>
                    ) : null}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : null}
      </Card>
      {editingPartner ? (
        <PartnerDialog partner={editingPartner === 'new' ? null : editingPartner} onClose={() => setEditingPartner(null)} />
      ) : null}
      {editingAgreement && partners.data ? (
        <AgreementDialog
          agreement={editingAgreement === 'new' ? null : editingAgreement}
          partners={partners.data}
          onClose={() => setEditingAgreement(null)}
        />
      ) : null}
    </>
  );
}

function PartnerDialog({ partner, onClose }: { partner: CoveragePartner | null; onClose: () => void }) {
  const { t } = useTranslation();
  const save = useSaveCoveragePartner();
  const typeOptions = useEnumOptions(COVERAGE_PARTNER_TYPES, 'coverage.partnerType');
  const [name, setName] = useState(partner?.name ?? '');
  const [type, setType] = useState<CoveragePartnerType>(partner?.type ?? 'INSURER');
  const [email, setEmail] = useState(partner?.contactEmail ?? '');
  const [whatsapp, setWhatsapp] = useState(partner?.whatsapp ?? '');
  const [portalUrl, setPortalUrl] = useState(partner?.portalUrl ?? '');
  const [claimsChannel, setClaimsChannel] = useState(partner?.claimsChannel ?? '');
  const [bankId, setBankId] = useState(partner?.bankId ?? '');
  const [license, setLicense] = useState(partner?.license ?? '');
  const [demo, setDemo] = useState(partner?.demo ?? false);
  const [active, setActive] = useState(partner?.active ?? true);
  return (
    <Dialog
      open
      title={partner ? t('coverage.bo.editPartner') : t('coverage.bo.newPartner')}
      onClose={onClose}
      footer={
        <Button
          loading={save.isPending}
          disabled={!name.trim()}
          onClick={() =>
            save.mutate(
              {
                id: partner?.id,
                data: {
                  name: name.trim(),
                  type,
                  contactEmail: optionalText(email),
                  whatsapp: optionalText(whatsapp),
                  portalUrl: optionalText(portalUrl),
                  claimsChannel: optionalText(claimsChannel),
                  bankId: type === 'BANK' ? optionalText(bankId) : null,
                  license: type === 'INSURANCE_BROKER' ? optionalText(license) : null,
                  demo,
                  active,
                },
              },
              { onSuccess: onClose },
            )
          }
        >
          {t('coverage.bo.save')}
        </Button>
      }
    >
      <TextField label={t('coverage.bo.name')} value={name} maxLength={120} onChange={(event) => setName(event.target.value)} />
      <SelectField label={t('coverage.bo.type')} options={typeOptions} value={type} onChange={(event) => setType(event.target.value as CoveragePartnerType)} />
      <TextField label={t('coverage.bo.email')} type="email" value={email} onChange={(event) => setEmail(event.target.value)} />
      <TextField label={t('coverage.bo.whatsapp')} value={whatsapp} maxLength={30} onChange={(event) => setWhatsapp(event.target.value)} />
      <TextField label={t('coverage.bo.portalUrl')} type="url" value={portalUrl} onChange={(event) => setPortalUrl(event.target.value)} />
      <TextField label={t('coverage.bo.claimsChannel')} value={claimsChannel} maxLength={200} onChange={(event) => setClaimsChannel(event.target.value)} />
      {type === 'BANK' ? <TextField label={t('coverage.bo.bankId')} value={bankId} onChange={(event) => setBankId(event.target.value)} /> : null}
      {type === 'INSURANCE_BROKER' ? (
        <TextField label={t('coverage.bo.license')} value={license} maxLength={60} onChange={(event) => setLicense(event.target.value)} />
      ) : null}
      <CheckboxField label={t('coverage.bo.demo')} checked={demo} onChange={(event) => setDemo(event.target.checked)} />
      <CheckboxField label={t('coverage.bo.active')} checked={active} onChange={(event) => setActive(event.target.checked)} />
      <ErrorAlert error={save.error} />
    </Dialog>
  );
}

function isoToLocal(value: string | null): string {
  if (!value) return '';
  const date = new Date(Date.parse(value) - 6 * 3_600_000);
  return Number.isNaN(date.getTime()) ? '' : date.toISOString().slice(0, 16);
}

interface RuleDraft {
  event: RuleEvent;
  mode: RuleMode;
  amount: string;
  percent: string;
  minAmount: string;
  maxAmount: string;
  deductAdvance: boolean;
}

function toDraft(rule: RemunerationRule): RuleDraft {
  const text = (value: number | null) => (value === null ? '' : String(value));
  return {
    event: rule.event,
    mode: rule.mode,
    amount: text(rule.amount),
    percent: text(rule.percent),
    minAmount: text(rule.minAmount),
    maxAmount: text(rule.maxAmount),
    deductAdvance: rule.deductAdvance,
  };
}

function AgreementDialog({
  agreement,
  partners,
  onClose,
}: {
  agreement: CoverageAgreement | null;
  partners: CoveragePartner[];
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const save = useSaveCoverageAgreement();
  const productOptions = useEnumOptions(COVERAGE_PRODUCTS, 'coverage.product');
  const eventOptions = useEnumOptions(RULE_EVENTS, 'coverage.ruleEvent');
  const modeOptions = useEnumOptions(RULE_MODES, 'coverage.ruleMode');
  const [partnerId, setPartnerId] = useState(agreement?.partnerId ?? partners[0]?.id ?? '');
  const [product, setProduct] = useState<CoverageProduct>(agreement?.product ?? 'INSURANCE');
  const [reference, setReference] = useState(agreement?.reference ?? '');
  const [validFrom, setValidFrom] = useState(agreement?.validFrom ?? '');
  const [validUntil, setValidUntil] = useState(agreement?.validUntil ?? '');
  const [days, setDays] = useState(String(agreement?.attributionDays ?? 30));
  const [currency, setCurrency] = useState(agreement?.currency ?? 'USD');
  const [signedAt, setSignedAt] = useState(isoToLocal(agreement?.signedAt ?? null));
  const [complianceAt, setComplianceAt] = useState(isoToLocal(agreement?.complianceApprovedAt ?? null));
  const [notes, setNotes] = useState(agreement?.notes ?? '');
  const [active, setActive] = useState(agreement?.active ?? true);
  const [rules, setRules] = useState<RuleDraft[]>((agreement?.rules ?? []).map(toDraft));
  const setRule = (index: number, patch: Partial<RuleDraft>) =>
    setRules(rules.map((rule, position) => (position === index ? { ...rule, ...patch } : rule)));

  return (
    <Dialog
      open
      size="wide"
      title={agreement ? t('coverage.bo.editAgreement') : t('coverage.bo.newAgreement')}
      onClose={onClose}
      footer={
        <Button
          loading={save.isPending}
          disabled={!partnerId || !validFrom}
          onClick={() =>
            save.mutate(
              {
                id: agreement?.id,
                data: {
                  partnerId,
                  product,
                  reference: optionalText(reference),
                  validFrom,
                  validUntil: validUntil || null,
                  attributionDays: optionalNumber(days) ?? 30,
                  currency,
                  signedAt: localToIso(signedAt),
                  complianceApprovedAt: localToIso(complianceAt),
                  notes: optionalText(notes),
                  active,
                  rules: rules.map((rule) => ({
                    event: rule.event,
                    mode: rule.mode,
                    amount: optionalNumber(rule.amount),
                    percent: optionalNumber(rule.percent),
                    minAmount: optionalNumber(rule.minAmount),
                    maxAmount: optionalNumber(rule.maxAmount),
                    deductAdvance: rule.deductAdvance,
                  })),
                },
              },
              { onSuccess: onClose },
            )
          }
        >
          {t('coverage.bo.save')}
        </Button>
      }
    >
      <div className="m-grid">
        <ComboboxField
          label={t('coverage.mine.partner')}
          options={partners.map((partner) => ({ value: partner.id, label: partner.name }))}
          value={partnerId}
          onChange={(event) => setPartnerId(event.target.value)}
        />
        <SelectField label={t('coverage.bo.product')} options={productOptions} value={product} onChange={(event) => setProduct(event.target.value as CoverageProduct)} />
        <TextField label={t('coverage.bo.reference')} value={reference} maxLength={60} onChange={(event) => setReference(event.target.value)} />
        <TextField label={t('coverage.bo.validFrom')} type="date" value={validFrom} onChange={(event) => setValidFrom(event.target.value)} />
        <TextField label={t('coverage.bo.validTo')} type="date" value={validUntil} onChange={(event) => setValidUntil(event.target.value)} />
        <TextField label={t('coverage.bo.attributionDays')} inputMode="numeric" value={days} onChange={(event) => setDays(event.target.value)} />
        <SelectField
          label={t('coverage.bo.currency')}
          options={[
            { value: 'USD', label: 'USD' },
            { value: 'CRC', label: 'CRC' },
          ]}
          value={currency}
          onChange={(event) => setCurrency(event.target.value)}
        />
        <TextField label={t('coverage.bo.signedAt')} type="datetime-local" value={signedAt} onChange={(event) => setSignedAt(event.target.value)} />
        <TextField
          label={t('coverage.bo.complianceApprovedAt')}
          type="datetime-local"
          value={complianceAt}
          onChange={(event) => setComplianceAt(event.target.value)}
        />
      </div>
      <TextAreaField label={t('coverage.bo.notes')} value={notes} maxLength={1000} onChange={(event) => setNotes(event.target.value)} />
      <CheckboxField label={t('coverage.bo.active')} checked={active} onChange={(event) => setActive(event.target.checked)} />
      <h3>{t('coverage.bo.rules')}</h3>
      <div className="m-coverage-rules">
        {rules.map((rule, index) => (
          <fieldset key={index} className="m-coverage-partners">
            <div className="m-grid">
              <SelectField label={t('coverage.bo.event')} options={eventOptions} value={rule.event} onChange={(event) => setRule(index, { event: event.target.value as RuleEvent })} />
              <SelectField label={t('coverage.bo.mode')} options={modeOptions} value={rule.mode} onChange={(event) => setRule(index, { mode: event.target.value as RuleMode })} />
              {rule.mode === 'FIXED' ? (
                <TextField label={t('coverage.bo.amount')} inputMode="decimal" value={rule.amount} onChange={(event) => setRule(index, { amount: event.target.value })} />
              ) : (
                <>
                  <TextField label={t('coverage.bo.percent')} inputMode="decimal" value={rule.percent} onChange={(event) => setRule(index, { percent: event.target.value })} />
                  <TextField label={t('coverage.bo.min')} inputMode="decimal" value={rule.minAmount} onChange={(event) => setRule(index, { minAmount: event.target.value })} />
                  <TextField label={t('coverage.bo.max')} inputMode="decimal" value={rule.maxAmount} onChange={(event) => setRule(index, { maxAmount: event.target.value })} />
                </>
              )}
            </div>
            <CheckboxField label={t('coverage.bo.deductAdvance')} checked={rule.deductAdvance} onChange={(event) => setRule(index, { deductAdvance: event.target.checked })} />
            <Button variant="secondary" onClick={() => setRules(rules.filter((_, position) => position !== index))}>
              {t('coverage.bo.removeRule')}
            </Button>
          </fieldset>
        ))}
      </div>
      {rules.length < 6 ? (
        <Button
          variant="secondary"
          onClick={() =>
            setRules([
              ...rules,
              { event: 'CLOSING', mode: 'FIXED', amount: '', percent: '', minAmount: '', maxAmount: '', deductAdvance: false },
            ])
          }
        >
          {t('coverage.bo.addRule')}
        </Button>
      ) : null}
      <ErrorAlert error={save.error} />
    </Dialog>
  );
}
