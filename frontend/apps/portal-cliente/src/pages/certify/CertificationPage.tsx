import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  PARTNER_SERVICES,
  PROVINCES,
  safeCheckoutUrl,
  useCancelInspection,
  useCancelPartnerAppointment,
  useCreateInspection,
  useInspection,
  useInspectionOptions,
  useMyInspections,
  type Fee,
  type InspectionMode,
  type PartnerService,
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
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { PartnerPicker } from './PartnerPicker';
import { IncludedWarrantyOption } from '../coverage/IncludedWarrantyOption';

/**
 * Pedir la certificacion de un anuncio (F2 design D1): opciones con tarifa, modalidad, agenda en un aliado y estado.
 */
export function CertificationPage() {
  const { listingId } = useParams();
  const { t, i18n } = useTranslation();
  const format = useFormat(appConfig.currency);
  const options = useInspectionOptions(listingId);
  const history = useMyInspections(listingId);
  const activeId = options.data?.activeInspectionId ?? null;
  const inspection = useInspection(activeId);
  const create = useCreateInspection();
  const cancel = useCancelInspection();
  const cancelAppointment = useCancelPartnerAppointment();
  const navigate = useNavigate();
  const [accepted, setAccepted] = useState<Record<InspectionMode, boolean>>({ REMOTE: false, PARTNER: false });
  const [province, setProvince] = useState('');
  const [service, setService] = useState<PartnerService | ''>('');
  const provinceOptions = useEnumOptions(PROVINCES, 'province');
  const serviceOptions = useEnumOptions(PARTNER_SERVICES, 'partnerService');

  if (options.isLoading) return <Loading />;
  if (!options.data) return <ErrorAlert error={options.error} />;
  const data = options.data;

  const feeText = (fee: Fee | null) => (fee ? t('certify.fee', { fee: format.price(fee.amount, fee.currency) }) : t('certify.free'));

  const request = (mode: InspectionMode, fee: Fee | null) => {
    create.mutate(
      { listingId: data.listingId, mode, acceptedFee: fee ? fee.amount : undefined },
      {
        // add-cobros-motoria: con tarifa, la inspeccion espera el pago; se lleva al vendedor a pagar.
        onSuccess: (created) => {
          if (created.status !== 'AWAITING_PAYMENT') return;
          const url = safeCheckoutUrl(created.checkoutUrl, window.location.origin);
          if (url && url.startsWith('/')) navigate(url);
          else if (url) window.location.assign(url);
          else if (created.chargeId) navigate('/payments/' + encodeURIComponent(created.chargeId));
        },
      },
    );
  };

  const current = inspection.data;

  return (
    <>
      <p>
        <Link to="/my-listings">{t('certify.back')}</Link>
      </p>
      <PageTitle subtitle={t('certify.subtitle')}>{t('certify.title')}</PageTitle>
      <p>{t('certify.validity', { days: data.validityDays })}</p>
      <ErrorAlert error={create.error ?? cancel.error ?? cancelAppointment.error} />

      {current ? (
        <Card title={t('certify.currentTitle')}>
          <p>
            <Badge tone="info">{t('inspectionMode.' + current.mode)}</Badge>{' '}
            {t('certify.statusLabel', { status: t('inspectionStatus.' + current.status) })}
          </p>
          {current.status === 'AWAITING_PAYMENT' && current.chargeId ? (
            <Alert tone="warning" title={t('payment.pendingPay')}>
              <Link className="m-btn m-btn--primary" to={'/payments/' + encodeURIComponent(current.chargeId)}>
                {t('payment.payNow')}
              </Link>
            </Alert>
          ) : null}
          {current.status === 'ANALYZING' ? <p>{t('certify.analyzing')}</p> : null}
          {current.status === 'IN_REVIEW' ? <p>{t('certify.inReview')}</p> : null}
          {current.appointment ? (
            <Alert tone="info" title={t('certify.appointmentTitle', { partner: current.appointment.partnerName ?? '' })}>
              <p>{t('certify.appointmentWhen', { date: format.dateTime(current.appointment.startsAt) })}</p>
            </Alert>
          ) : null}
          {current.status === 'AWAITING_APPOINTMENT' ? (
            <section aria-labelledby="choose-partner">
              <h3 id="choose-partner">{t('certify.chooseTitle')}</h3>
              <div className="m-form-grid">
                <SelectField
                  label={t('certify.province')}
                  placeholder={t('search.any')}
                  options={provinceOptions}
                  value={province}
                  onChange={(event) => setProvince(event.target.value)}
                />
                <SelectField
                  label={t('certify.service')}
                  placeholder={t('search.any')}
                  options={serviceOptions}
                  value={service}
                  onChange={(event) => setService(event.target.value as PartnerService | '')}
                />
              </div>
              <PartnerPicker inspectionId={current.id} province={province} service={service} />
            </section>
          ) : null}
          <div className="m-actions">
            {current.status === 'SCHEDULED' ? (
              <Button
                variant="secondary"
                loading={cancelAppointment.isPending}
                onClick={() => cancelAppointment.mutate(current.id)}
              >
                {t('certify.cancelAppointment')}
              </Button>
            ) : null}
            {current.status === 'AWAITING_PAYMENT' ||
            current.status === 'AWAITING_APPOINTMENT' ||
            current.status === 'SCHEDULED' ? (
              <Button variant="danger" loading={cancel.isPending} onClick={() => cancel.mutate(current.id)}>
                {t('certify.cancel')}
              </Button>
            ) : null}
          </div>
        </Card>
      ) : null}

      {!activeId && data.blockers.length > 0 ? (
        <Alert tone="warning" title={t('certify.blockersTitle')}>
          <ul>
            {data.blockers.map((code) => (
              <li key={code}>{i18n.exists('errors.' + code) ? t('errors.' + code) : t('errors.UNKNOWN')}</li>
            ))}
          </ul>
        </Alert>
      ) : null}

      {!activeId && data.eligible ? (
        <div className="m-grid">
          <Card title={t('certify.remoteTitle')}>
            <p>{t('certify.remoteBody')}</p>
            <p>{feeText(data.remoteFee)}</p>
            {data.missingSlots.length > 0 ? (
              <Alert tone="warning" title={t('certify.missingTitle')}>
                <ul>
                  {data.missingSlots.map((slot) => (
                    <li key={slot}>{t('photoProtocol.slots.' + slot + '.label')}</li>
                  ))}
                </ul>
              </Alert>
            ) : null}
            {data.remoteFee ? (
              <CheckboxField
                label={t('certify.acceptFee', { fee: format.price(data.remoteFee.amount, data.remoteFee.currency) })}
                checked={accepted.REMOTE}
                onChange={(event) => setAccepted({ ...accepted, REMOTE: event.target.checked })}
              />
            ) : null}
            <Button
              disabled={data.missingSlots.length > 0 || (Boolean(data.remoteFee) && !accepted.REMOTE)}
              loading={create.isPending && create.variables?.mode === 'REMOTE'}
              onClick={() => request('REMOTE', data.remoteFee)}
            >
              {t('certify.request')}
            </Button>
          </Card>
          <Card title={t('certify.partnerTitle')}>
            <p>{t('certify.partnerBody')}</p>
            <p>{feeText(data.partnerFee)}</p>
            {data.partnerFee ? (
              <CheckboxField
                label={t('certify.acceptFee', { fee: format.price(data.partnerFee.amount, data.partnerFee.currency) })}
                checked={accepted.PARTNER}
                onChange={(event) => setAccepted({ ...accepted, PARTNER: event.target.checked })}
              />
            ) : null}
            <Button
              disabled={Boolean(data.partnerFee) && !accepted.PARTNER}
              loading={create.isPending && create.variables?.mode === 'PARTNER'}
              onClick={() => request('PARTNER', data.partnerFee)}
            >
              {t('certify.request')}
            </Button>
          </Card>
        </div>
      ) : null}

      <IncludedWarrantyOption listingId={data.listingId} />

      {history.data && history.data.items.length > 0 ? (
        <Card title={t('certify.history')}>
          <ul>
            {history.data.items.map((item) => (
              <li key={item.id}>
                {format.date(item.createdAt)} · {t('inspectionMode.' + item.mode)} ·{' '}
                {t('inspectionStatus.' + item.status)}
                {item.status === 'COMPLETED' && item.finalLevel ? (
                  <p>{t('certify.completed', { level: t('inspectionLevel.' + item.finalLevel) })}</p>
                ) : null}
                {item.status === 'REJECTED' ? (
                  <>
                    <p>{t('certify.rejected')}</p>
                    {item.rejectionReason ? <p>{t('certify.rejectionReason', { reason: item.rejectionReason })}</p> : null}
                  </>
                ) : null}
                {item.status === 'COMPLETED' ? (
                  <>
                    {' '}
                    <Link to={'/inspections/' + encodeURIComponent(item.id) + '/report'}>{t('certify.viewReport')}</Link>
                  </>
                ) : null}
              </li>
            ))}
          </ul>
        </Card>
      ) : null}
    </>
  );
}
