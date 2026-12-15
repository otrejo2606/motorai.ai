import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { ApiError, useAnswerAvailability, useAvailabilityLink, type SoldVia } from '@motoria/api';
import { Alert, Button, Card, ErrorAlert, Loading, PageTitle, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { SoldViaChoice } from './SoldViaChoice';
import './market.css';

function linkProblem(error: unknown): 'expired' | 'invalid' | null {
  if (!(error instanceof ApiError)) return null;
  if (error.code === 'AVAILABILITY_TOKEN_EXPIRED') return 'expired';
  if (error.code === 'AVAILABILITY_TOKEN_INVALID' || error.status === 404 || error.status === 400) return 'invalid';
  return null;
}

/**
 * Enlace de un clic del correo «¿Sigue disponible?» (add-captacion-mercado, design D1). Publico, sin sesion. Al abrirse
 * solo LEE el enlace (los antivirus de correo abren los enlaces): nada cambia hasta que la persona pulsa el boton.
 */
export function AvailabilityPage() {
  const { token } = useParams();
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const link = useAvailabilityLink(token);
  const answer = useAnswerAvailability();
  const [soldVia, setSoldVia] = useState<SoldVia | ''>('');

  if (link.isLoading) return <Loading />;
  const problem = linkProblem(link.error) ?? linkProblem(answer.error);

  if (problem) {
    return (
      <>
        <PageTitle>{t('market.availabilityLink.title')}</PageTitle>
        <Alert tone="warning" title={t('market.availabilityLink.' + problem + 'Title')}>
          <p>{t('market.availabilityLink.' + problem + 'Body')}</p>
          <p>
            <Link to="/my-listings">{t('market.availabilityLink.goMyListings')}</Link>
          </p>
        </Alert>
      </>
    );
  }
  if (!link.data) return <ErrorAlert error={link.error} />;

  const data = link.data;
  const name = data.title || t('listing.untitled');
  const done = answer.data;

  return (
    <>
      <PageTitle subtitle={t('market.availabilityLink.subtitle')}>{t('market.availabilityLink.title')}</PageTitle>
      <Card title={name}>
        <p className="m-avail__price">{format.price(data.price, data.currency)}</p>
        <p className="m-text-muted">
          {t('market.availabilityLink.status', { status: t('listingStatus.' + data.status) })} ·{' '}
          {t('market.availabilityLink.expires', { date: format.date(data.expiresAt) })}
        </p>
      </Card>

      {done ? (
        <div role="status">
          <Alert tone="success" title={t('market.availabilityLink.done.' + data.action)}>
            <p>{t('market.availabilityLink.doneStatus', { status: t('listingStatus.' + done.status) })}</p>
            <p>
              <Link to="/my-listings">{t('market.availabilityLink.goMyListings')}</Link>
            </p>
          </Alert>
        </div>
      ) : data.action === 'CONFIRM' ? (
        <Card title={t('market.availabilityLink.confirmTitle')}>
          <p>{t('market.availabilityLink.confirmBody')}</p>
          <div className="m-actions">
            <Button loading={answer.isPending} onClick={() => token && answer.mutate({ token })}>
              {t('market.availabilityLink.confirm')}
            </Button>
          </div>
          <ErrorAlert error={answer.error} />
        </Card>
      ) : (
        <Card title={t('market.availabilityLink.soldTitle')}>
          <p>{t('market.availabilityLink.soldBody')}</p>
          <SoldViaChoice name="availability-sold-via" value={soldVia} onChange={setSoldVia} />
          <div className="m-actions">
            <Button
              loading={answer.isPending}
              onClick={() => token && answer.mutate({ token, soldVia: soldVia || undefined })}
            >
              {t('market.availabilityLink.sold')}
            </Button>
          </div>
          <ErrorAlert error={answer.error} />
        </Card>
      )}
    </>
  );
}
