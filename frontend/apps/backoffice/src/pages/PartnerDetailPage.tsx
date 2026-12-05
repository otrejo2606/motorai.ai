import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  useAddOperator,
  useAdminPartner,
  useApprovePartner,
  useReactivatePartner,
  useRemoveOperator,
  useSuspendPartner,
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
  TextAreaField,
  TextField,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';

/** LocalTime del backend (HH:mm o HH:mm:ss) mostrado como HH:mm. */
function hhmm(value: string): string {
  return value.length >= 5 ? value.slice(0, 5) : value;
}

const UUID_PATTERN = /^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$/;

/**
 * Detalle de un aliado (solo ADMIN): aprobacion con documentos y capacitacion, suspension, operadores y calidad.
 */
export function PartnerDetailPage() {
  const { partnerId } = useParams();
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const detail = useAdminPartner(partnerId);
  const approve = useApprovePartner();
  const suspend = useSuspendPartner();
  const reactivate = useReactivatePartner();
  const addOperator = useAddOperator();
  const removeOperator = useRemoveOperator();
  const [documentsVerified, setDocumentsVerified] = useState(false);
  const [protocolTrained, setProtocolTrained] = useState(false);
  const [reason, setReason] = useState('');
  const [operatorId, setOperatorId] = useState('');

  if (detail.isLoading) return <Loading />;
  if (!detail.data) return <ErrorAlert error={detail.error} />;
  const { partner, operators, metrics } = detail.data;
  const id = partner.id;

  return (
    <>
      <p>
        <Link to="/partners">{t('backoffice.back')}</Link>
      </p>
      <PageTitle subtitle={t('partnerKind.' + partner.kind)}>
        {t('backoffice.partnerDetail.title', { name: partner.legalName })}
      </PageTitle>
      <p>
        <Badge tone={partner.status === 'ACTIVE' ? 'success' : 'neutral'}>{t('partnerStatus.' + partner.status)}</Badge>{' '}
        {partner.qualityAlert ? <Badge tone="warning">{t('backoffice.partners.qualityAlert')}</Badge> : null}
      </p>
      <ErrorAlert
        error={approve.error ?? suspend.error ?? reactivate.error ?? addOperator.error ?? removeOperator.error}
      />

      <div className="m-grid">
        <Card title={t('backoffice.partnerDetail.dataTitle')}>
          <p>{t('backoffice.partnerDetail.legalId', { value: partner.legalId })}</p>
          <p>{partner.address} · {t('province.' + partner.province)}</p>
          <p>{t('backoffice.partnerDetail.contact', { phone: partner.phone, email: partner.email })}</p>
          <p>
            {t('backoffice.partnerDetail.location', {
              lat: partner.latitude,
              lng: partner.longitude,
              radius: partner.geofenceRadiusMeters,
            })}
          </p>
          <p>
            {t('backoffice.partnerDetail.schedule', {
              open: hhmm(partner.openingTime),
              close: hhmm(partner.closingTime),
              minutes: partner.slotMinutes,
              bays: partner.bays,
              daily: partner.dailyCapacity,
            })}
          </p>
          <p>{partner.workingDays.map((day) => t('weekDay.' + day)).join(', ')}</p>
          <ul>
            {partner.services.map((service) => (
              <li key={service}>{t('partnerService.' + service)}</li>
            ))}
          </ul>
          {partner.suspensionReason ? (
            <Alert tone="warning" title={t('backoffice.partnerDetail.suspendedReason', { reason: partner.suspensionReason })} />
          ) : null}
        </Card>

        <Card title={t('backoffice.partnerDetail.metricsTitle', { days: metrics.windowDays })}>
          <p>{t('backoffice.partnerDetail.completed', { value: metrics.completedSessions })}</p>
          <p>{t('backoffice.partnerDetail.noShows', { value: metrics.noShows })}</p>
          <p>{t('backoffice.partnerDetail.cancellations', { value: metrics.cancellations })}</p>
          <p>
            {t('backoffice.partnerDetail.rejected', {
              rejected: metrics.photosRejected,
              total: metrics.photosTotal,
              ratio: format.percent(metrics.rejectedRatio),
            })}
          </p>
          <p>{t('backoffice.partnerDetail.averageMinutes', { value: metrics.averageSessionMinutes })}</p>
          <p>{t('backoffice.partnerDetail.captureAlerts', { value: metrics.captureAlerts })}</p>
        </Card>
      </div>

      {partner.status === 'PENDING' ? (
        <Card title={t('backoffice.partnerDetail.approveTitle')}>
          <CheckboxField
            label={t('fields.documentsVerified')}
            checked={documentsVerified}
            onChange={(event) => setDocumentsVerified(event.target.checked)}
          />
          <CheckboxField
            label={t('fields.protocolTrained')}
            checked={protocolTrained}
            onChange={(event) => setProtocolTrained(event.target.checked)}
          />
          <Button
            disabled={!documentsVerified || !protocolTrained}
            loading={approve.isPending}
            onClick={() => approve.mutate({ partnerId: id, documentsVerified, protocolTrained })}
          >
            {t('backoffice.partnerDetail.approve')}
          </Button>
        </Card>
      ) : null}

      {partner.status === 'ACTIVE' ? (
        <Card title={t('backoffice.partnerDetail.suspendTitle')}>
          <TextAreaField
            label={t('fields.reason')}
            rows={2}
            maxLength={500}
            value={reason}
            onChange={(event) => setReason(event.target.value)}
          />
          <Button
            variant="danger"
            disabled={reason.trim().length < 5}
            loading={suspend.isPending}
            onClick={() => suspend.mutate({ partnerId: id, reason: reason.trim() })}
          >
            {t('backoffice.partnerDetail.suspend')}
          </Button>
        </Card>
      ) : null}

      {partner.status === 'SUSPENDED' ? (
        <Button loading={reactivate.isPending} onClick={() => reactivate.mutate({ partnerId: id })}>
          {t('backoffice.partnerDetail.reactivate')}
        </Button>
      ) : null}

      <Card title={t('backoffice.partnerDetail.operatorsTitle')}>
        <p className="m-field__hint">{t('backoffice.partnerDetail.operatorsHint')}</p>
        {operators.length === 0 ? <p>{t('backoffice.partnerDetail.noOperators')}</p> : null}
        <ul>
          {operators.map((operator) => (
            <li key={operator.userId}>
              {operator.userId} {operator.active ? <Badge tone="success">{t('fields.active')}</Badge> : null}{' '}
              {operator.active ? (
                <Button
                  variant="link"
                  loading={removeOperator.isPending && removeOperator.variables?.userId === operator.userId}
                  onClick={() => removeOperator.mutate({ partnerId: id, userId: operator.userId })}
                >
                  {t('backoffice.partnerDetail.removeOperator')}
                </Button>
              ) : null}
            </li>
          ))}
        </ul>
        <TextField
          label={t('backoffice.partnerDetail.operatorUserId')}
          value={operatorId}
          maxLength={36}
          onChange={(event) => setOperatorId(event.target.value.trim())}
        />
        <Button
          disabled={!UUID_PATTERN.test(operatorId)}
          loading={addOperator.isPending}
          onClick={() => addOperator.mutate({ partnerId: id, userId: operatorId }, { onSuccess: () => setOperatorId('') })}
        >
          {t('backoffice.partnerDetail.addOperator')}
        </Button>
      </Card>
    </>
  );
}
