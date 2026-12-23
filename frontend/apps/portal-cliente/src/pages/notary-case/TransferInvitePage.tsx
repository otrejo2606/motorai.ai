import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from 'react-oidc-context';
import { useTranslation } from 'react-i18next';
import { inviteTokenFromHash, useAcceptInvite, useInvitePreview } from '@motoria/api';
import { Alert, Button, Card, CheckboxField, ErrorAlert, Loading, PageTitle, useFormat, useSignIn, useSignUp } from '@motoria/ui';
import { appConfig } from '../../config';
import { forgetInviteToken, rememberInviteToken, storedInviteToken } from './externalCaseLogic';

/**
 * Invitación a un trámite externo (add-tramite-notarial-externo): la persona llega con el enlace que le dio la notaría
 * (`/transfers/invite#<token>`), entra con su cuenta de Motoria —o la crea—, ve quién la invita y a qué, autoriza
 * compartir sus datos con esa notaría (Ley 8968) y queda como parte del expediente. La ruta es pública para poder
 * guardar el token antes del inicio de sesión; el token nunca viaja en la dirección de una petición.
 */
export function TransferInvitePage() {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const signUp = useSignUp();
  const navigate = useNavigate();
  const format = useFormat(appConfig.currency);
  const [token] = useState(() => {
    const fromHash = inviteTokenFromHash(window.location.hash);
    rememberInviteToken(fromHash, window.sessionStorage);
    return fromHash || storedInviteToken(window.sessionStorage);
  });
  const [consent, setConsent] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const preview = useInvitePreview(token, auth.isAuthenticated);
  const accept = useAcceptInvite();

  // El token sale de la dirección apenas se lee: no queda en el historial ni viaja en el retorno del inicio de sesión.
  useEffect(() => {
    if (window.location.hash) window.history.replaceState(null, '', window.location.pathname + window.location.search);
  }, []);

  const openCase = (transferId: string) => {
    forgetInviteToken(window.sessionStorage);
    navigate('/transfers/' + transferId + '/review', { replace: true });
  };

  if (token === '') {
    return (
      <>
        <PageTitle>{t('notaryCase.invite.title')}</PageTitle>
        <Alert tone="warning" title={t('notaryCase.invite.noToken')}>
          <p>{t('notaryCase.invite.noTokenBody')}</p>
        </Alert>
        <p>
          <Link to="/my-transfers">{t('notaryCase.invite.myTransfers')}</Link>
        </p>
      </>
    );
  }
  if (auth.isLoading || auth.activeNavigator) return <Loading label={t('auth.checking')} />;
  if (!auth.isAuthenticated) {
    return (
      <>
        <PageTitle subtitle={t('notaryCase.invite.intro')}>{t('notaryCase.invite.title')}</PageTitle>
        <Card
          title={t('notaryCase.invite.signInTitle')}
          actions={
            <>
              <Button onClick={() => signIn('/transfers/invite')}>{t('auth.signIn')}</Button>
              <Button variant="secondary" onClick={() => signUp()}>
                {t('notaryCase.invite.createAccount')}
              </Button>
            </>
          }
        >
          <p>{t('notaryCase.invite.signInBody')}</p>
        </Card>
      </>
    );
  }
  if (preview.isLoading) return <Loading />;
  if (!preview.data) {
    return (
      <>
        <PageTitle>{t('notaryCase.invite.title')}</PageTitle>
        <ErrorAlert error={preview.error} />
        <p>{t('notaryCase.invite.askNotary')}</p>
      </>
    );
  }
  const invite = preview.data;
  if (invite.state === 'LINKED' && invite.transferId) {
    const transferId = invite.transferId;
    return (
      <>
        <PageTitle>{t('notaryCase.invite.title')}</PageTitle>
        <Alert tone="success" title={t('notaryCase.invite.alreadyLinked')} />
        <Button onClick={() => openCase(transferId)}>{t('notaryCase.invite.openCase')}</Button>
      </>
    );
  }
  const vehicle = [invite.brand, invite.model, invite.year].filter(Boolean).join(' ');
  const notary = [invite.notaryName, invite.officeName].filter(Boolean).join(' · ');

  return (
    <>
      <PageTitle subtitle={t('notaryCase.invite.intro')}>{t('notaryCase.invite.title')}</PageTitle>
      <Card title={t('notaryCase.invite.cardTitle', { number: invite.caseNumber ?? '' })}>
        <dl className="m-bo-dl">
          <dt>{t('notaryCase.invite.notary')}</dt>
          <dd>{notary || t('notaryCase.unknownName')}</dd>
          <dt>{t('notaryCase.invite.vehicle')}</dt>
          <dd>{[vehicle, invite.plate ? t('notaryCase.plate', { plate: invite.plate }) : null].filter(Boolean).join(' · ')}</dd>
          <dt>{t('notaryCase.invite.role')}</dt>
          <dd>{t('notaryCase.party.' + invite.party)}</dd>
          <dt>{t('notaryCase.invite.invited')}</dt>
          <dd>{[invite.invitedName, invite.maskedIdNumber].filter(Boolean).join(' · ')}</dd>
          {invite.expiresAt ? (
            <>
              <dt>{t('notaryCase.invite.expires')}</dt>
              <dd>{format.dateTime(invite.expiresAt)}</dd>
            </>
          ) : null}
        </dl>
        <Alert tone="warning" title={t('notaryCase.external.noSealTitle')}>
          <p>{t('notaryCase.invite.noSealBody')}</p>
        </Alert>
        <p>{t('notaryCase.invite.notYou')}</p>
        <form
          className="m-form"
          noValidate
          onSubmit={(event) => {
            event.preventDefault();
            setSubmitted(true);
            if (!consent) return;
            accept.mutate({ token, consentVersion: invite.consentVersion }, { onSuccess: (result) => openCase(result.transferId) });
          }}
        >
          <h2>{t('transfers.consentTitle')}</h2>
          <p>{t('transfers.consentText')}</p>
          <p className="m-field__hint">{t('transfers.consentVersion', { version: invite.consentVersion })}</p>
          <CheckboxField
            label={t('notaryCase.invite.consentLabel')}
            checked={consent}
            error={submitted && !consent ? t('notaryCase.invite.consentRequired') : undefined}
            onChange={(event) => setConsent(event.target.checked)}
          />
          <p className="m-field__hint">{t('notaryCase.invite.notSignature')}</p>
          <ErrorAlert error={accept.error} />
          <div className="m-actions">
            <Button type="submit" loading={accept.isPending}>
              {t('notaryCase.invite.accept')}
            </Button>
          </div>
        </form>
      </Card>
    </>
  );
}
