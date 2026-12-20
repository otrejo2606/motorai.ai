import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import type { VerificationReport } from '@motoria/api';
import { Card, useBlockedReason, useFormat } from '@motoria/ui';

// Informe entregado de una orden de verificacion (add-orden-verificacion). Solo lectura; lo usan «Mis verificaciones» y
// el enlace compartido /informe/:token. No incluye datos de contacto.

export function VerificationReportView({ report }: { report: VerificationReport }) {
  const { t } = useTranslation();
  const format = useFormat('USD');
  const blockedReason = useBlockedReason();
  const registry = report.registry;
  return (
    <div className="m-report">
      <header>
        <h1>{t('verifyOrder.reportTitle', { code: report.code })}</h1>
        <p>
          {t('verifyOrder.reportPlate', { plate: report.plate })} · {t('verificationLevel.' + report.level)}
        </p>
        {report.deliveredAt ? <p>{t('verifyOrder.reportDelivered', { date: format.date(report.deliveredAt) })}</p> : null}
        {report.verdict ? (
          <p className={report.verdict === 'CRITICAL' ? 'm-report__verdict--critical' : undefined}>
            <strong>{t('verificationVerdict.' + report.verdict)}</strong>
          </p>
        ) : null}
      </header>

      <Card title={t('verifyOrder.reportRegistry')}>
        {!registry || registry.answer === 'NO_DATA' || !registry.status ? (
          <p>{t('verifyOrder.reportRegistryNoData')}</p>
        ) : (
          <>
            {registry.checkedAt ? <p>{t('verifyOrder.reportRegistryChecked', { date: format.date(registry.checkedAt) })}</p> : null}
            <p>
              {registry.transferBlocked
                ? t('verifyOrder.reportImpediments', { reasons: blockedReason(registry.transferBlockReason) })
                : t('verifyOrder.reportNoImpediments')}
            </p>
            {registry.attributes.length > 0 ? (
              <dl className="m-attributes">
                {registry.attributes.map((attribute) => (
                  <div key={attribute.key}>
                    <dt>{t('attributes.' + attribute.key, { defaultValue: attribute.key })}</dt>
                    <dd>{attribute.value}</dd>
                  </div>
                ))}
              </dl>
            ) : null}
          </>
        )}
      </Card>

      {report.aiSummary ? (
        <Card title={t('verifyOrder.reportAi')}>
          <p className="m-report__text">{report.aiSummary}</p>
        </Card>
      ) : null}

      {report.level === 'FULL' && report.mechanicalSummary ? (
        <Card title={t('verifyOrder.reportMechanical')}>
          {report.partner ? <p>{t('verifyOrder.reportPartner', { name: report.partner.name })}</p> : null}
          <p className="m-report__text">{report.mechanicalSummary}</p>
        </Card>
      ) : null}

      {report.inspectionId ? (
        <p>
          <Link to={'/inspections/' + encodeURIComponent(report.inspectionId) + '/report'}>{t('verifyOrder.reportInspection')}</Link>
        </p>
      ) : null}

      {report.conclusion ? (
        <Card title={t('verifyOrder.reportConclusion')}>
          <p className="m-report__text">{report.conclusion}</p>
        </Card>
      ) : null}

      {report.expiresAt ? <p className="m-field__hint">{t('verifyOrder.reportExpires', { date: format.date(report.expiresAt) })}</p> : null}
      <p className="m-field__hint">{t('verifyOrder.reportDisclaimer')}</p>
    </div>
  );
}
