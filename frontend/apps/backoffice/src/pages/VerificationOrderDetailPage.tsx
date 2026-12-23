import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  VERIFICATION_VERDICTS,
  backofficeVerificationActions,
  useBackofficeVerificationAction,
  useBackofficeVerificationOrder,
  usePartners,
  type BackofficeVerificationOrder,
  type VerificationVerdict,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  ComboboxField,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  TextAreaField,
  TextField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';

// Detalle de una orden de verificacion (add-orden-verificacion): tomarla, consultar el registro con el modulo de
// vehiculos, asignar el taller aliado, registrar los resultados y entregar. Solo el ADMIN devuelve el pago.

function Results({ order, onSave, saving }: { order: BackofficeVerificationOrder; onSave: (value: {
  aiSummary: string | null;
  mechanicalSummary: string | null;
  conclusion: string | null;
  verdict: VerificationVerdict | null;
}) => void; saving: boolean }) {
  const { t } = useTranslation();
  const verdictOptions = useEnumOptions(VERIFICATION_VERDICTS, 'verificationVerdict');
  const [aiSummary, setAiSummary] = useState(order.aiSummary ?? '');
  const [mechanicalSummary, setMechanicalSummary] = useState(order.mechanicalSummary ?? '');
  const [conclusion, setConclusion] = useState(order.conclusion ?? '');
  const [verdict, setVerdict] = useState<VerificationVerdict | ''>(order.verdict ?? '');
  useEffect(() => {
    setAiSummary(order.aiSummary ?? '');
    setMechanicalSummary(order.mechanicalSummary ?? '');
    setConclusion(order.conclusion ?? '');
    setVerdict(order.verdict ?? '');
  }, [order.aiSummary, order.mechanicalSummary, order.conclusion, order.verdict]);
  return (
    <form
      className="m-form"
      onSubmit={(event) => {
        event.preventDefault();
        onSave({
          aiSummary: aiSummary.trim() || null,
          mechanicalSummary: order.level === 'FULL' ? mechanicalSummary.trim() || null : null,
          conclusion: conclusion.trim() || null,
          verdict: verdict || null,
        });
      }}
    >
      <TextAreaField label={t('verificationTray.aiSummary')} maxLength={2000} rows={4} value={aiSummary} onChange={(event) => setAiSummary(event.target.value)} />
      {order.level === 'FULL' ? (
        <TextAreaField
          label={t('verificationTray.mechanicalSummary')}
          maxLength={2000}
          rows={4}
          value={mechanicalSummary}
          onChange={(event) => setMechanicalSummary(event.target.value)}
        />
      ) : null}
      <TextAreaField label={t('verificationTray.conclusion')} maxLength={2000} rows={3} value={conclusion} onChange={(event) => setConclusion(event.target.value)} />
      <SelectField
        label={t('verificationTray.verdict')}
        placeholder="—"
        options={verdictOptions}
        value={verdict}
        onChange={(event) => setVerdict(event.target.value as VerificationVerdict | '')}
      />
      <Button type="submit" variant="secondary" loading={saving}>
        {t('verificationTray.save')}
      </Button>
    </form>
  );
}

export function VerificationOrderDetailPage({ canRefund }: { canRefund: boolean }) {
  const { id } = useParams();
  const { t } = useTranslation();
  const format = useFormat('USD');
  const order = useBackofficeVerificationOrder(id);
  const action = useBackofficeVerificationAction(id ?? '');
  const partners = usePartners('', 'MECHANICAL_CHECK', 0);
  const [partnerId, setPartnerId] = useState('');
  const [inspectionId, setInspectionId] = useState('');
  const [refundReason, setRefundReason] = useState('');

  if (order.isLoading) return <Loading />;
  if (!order.data) return <ErrorAlert error={order.error} />;
  const data = order.data;
  const can = backofficeVerificationActions(data);
  const partnerOptions = (partners.data?.items ?? []).map((partner) => ({ value: partner.id, label: partner.name }));

  return (
    <article>
      <p>
        <Link to="/verifications">{t('verificationTray.title')}</Link>
      </p>
      <PageTitle subtitle={t('verificationLevel.' + data.level) + ' · ' + format.price(data.amount, data.currency)}>
        {data.code} · {data.plate}
      </PageTitle>
      <p>
        <Badge tone={data.status === 'DELIVERED' ? 'success' : 'info'}>{t('verificationStatus.' + data.status)}</Badge>
      </p>
      <ErrorAlert error={action.error} />
      {action.isSuccess ? <Alert tone="success">{t('verificationTray.saved')}</Alert> : null}
      {data.missingForDelivery && !['PENDING_PAYMENT', 'CANCELLED', 'REFUNDED', 'DELIVERED'].includes(data.status) ? (
        <Alert tone="info">
          {t('verificationTray.missing', { what: t('verificationTray.missingCode.' + data.missingForDelivery) })}
        </Alert>
      ) : null}

      <Card title={t('verificationTray.contact')}>
        <p>
          {data.contactName} · {data.contactPhone}
          {data.contactEmail ? ' · ' + data.contactEmail : ''}
        </p>
        <p>{data.level === 'FULL' ? t('verificationTray.consentYes', { version: data.consentVersion }) : t('verificationTray.consentNo')}</p>
        {data.listingUrl ? (
          <p>
            {t('verificationTray.listing')}:{' '}
            <a href={data.listingUrl} target="_blank" rel="noopener noreferrer nofollow">
              {data.listingUrl}
            </a>
          </p>
        ) : null}
        {can.start ? (
          <Button loading={action.isPending} onClick={() => action.mutate({ kind: 'start' })}>
            {t('verificationTray.start')}
          </Button>
        ) : null}
      </Card>

      <Card title={t('verifyOrder.reportRegistry')}>
        <p>
          {data.registryAnswer
            ? t('verificationTray.registryAnswer', { answer: data.registryAnswer, date: format.date(data.registryCheckedAt) })
            : t('verificationTray.registryNone')}
        </p>
        {data.vehicleId ? (
          <p>
            <Link to={'/registry-reviews/' + encodeURIComponent(data.vehicleId)}>{t('verificationTray.vehicle')}</Link>
          </p>
        ) : null}
        {can.registry ? (
          <Button variant="secondary" loading={action.isPending} onClick={() => action.mutate({ kind: 'registry' })}>
            {t('verificationTray.registry')}
          </Button>
        ) : null}
      </Card>

      {data.level === 'FULL' ? (
        <Card title={t('verificationTray.partner')}>
          {data.partnerName ? <p>{data.partnerName}</p> : null}
          {can.assignPartner ? (
            <form
              className="m-form"
              onSubmit={(event) => {
                event.preventDefault();
                if (partnerId) action.mutate({ kind: 'partner', partnerId });
              }}
            >
              <ComboboxField
                label={t('verificationTray.partner')}
                placeholder={t('combobox.placeholder')}
                options={partnerOptions}
                value={partnerId}
                onChange={(event) => setPartnerId(event.target.value)}
              />
              <Button type="submit" variant="secondary" disabled={!partnerId} loading={action.isPending}>
                {t('verificationTray.assignPartner')}
              </Button>
            </form>
          ) : null}
          {can.waitOwner ? (
            <Button variant="secondary" loading={action.isPending} onClick={() => action.mutate({ kind: 'waitOwner' })}>
              {t('verificationTray.waitOwner')}
            </Button>
          ) : null}
          {can.ownerReady ? (
            <Button loading={action.isPending} onClick={() => action.mutate({ kind: 'ownerReady' })}>
              {t('verificationTray.ownerReady')}
            </Button>
          ) : null}
        </Card>
      ) : null}

      {can.edit ? (
        <Card title={t('verifyOrder.reportConclusion')}>
          <form
            className="m-form"
            onSubmit={(event) => {
              event.preventDefault();
              action.mutate({ kind: 'inspection', inspectionId: inspectionId.trim() || null });
            }}
          >
            <TextField
              label={t('verificationTray.inspectionId')}
              hint={data.inspectionId ?? undefined}
              value={inspectionId}
              maxLength={36}
              onChange={(event) => setInspectionId(event.target.value)}
            />
            <Button type="submit" variant="secondary" loading={action.isPending}>
              {t('verificationTray.linkInspection')}
            </Button>
          </form>
          <Results order={data} saving={action.isPending} onSave={(results) => action.mutate({ kind: 'results', results })} />
        </Card>
      ) : null}

      {can.deliver ? (
        <p>
          <Button disabled={Boolean(data.missingForDelivery)} loading={action.isPending} onClick={() => action.mutate({ kind: 'deliver' })}>
            {t('verificationTray.deliver')}
          </Button>
        </p>
      ) : null}

      {canRefund && can.refund ? (
        <Card title={t('verificationTray.refund')}>
          <p className="m-field__hint">{t('verificationTray.refundHint')}</p>
          <form
            className="m-form"
            onSubmit={(event) => {
              event.preventDefault();
              if (refundReason.trim()) action.mutate({ kind: 'refund', reason: refundReason.trim() });
            }}
          >
            <TextField
              label={t('verificationTray.refundReason')}
              maxLength={300}
              required
              value={refundReason}
              onChange={(event) => setRefundReason(event.target.value)}
            />
            <Button type="submit" variant="danger" disabled={!refundReason.trim()} loading={action.isPending}>
              {t('verificationTray.refund')}
            </Button>
          </form>
        </Card>
      ) : null}
    </article>
  );
}
