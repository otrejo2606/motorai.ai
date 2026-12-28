import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  safeCheckoutUrl,
  acceptFor,
  normalizeCode,
  shortHash,
  usePartyCase,
  usePartyCaseAction,
  usePartyCaseEvents,
  usePartyCaseLinks,
  usePartyDraftDiff,
  useUploadWithProgress,
  type CaseDetail,
  type CaseDocumentType,
  type OtpChannel,
} from '@motoria/api';
import { Alert, Button, Dialog, ErrorAlert, FileField, Loading, TextAreaField, errorCode, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { AcceptanceList, CostsTable, DeedDiff, DeedDocument, EventList, ExternalNotice, OtpBoxes, Pill, StageBar, casePrice, documentTone, openSigned, useMoney } from './caseParts';
import { defaultParty, latestByType, mmss, myAcceptance, secondsLeft, viewerParty } from './caseLogic';
import './notaryCase.css';

/**
 * Revision del borrador por el vendedor o el comprador (add-modulo-notarios), pensada primero para el telefono:
 * resumen, gastos, PDF y cambios desde la version anterior, «Pedir un cambio» y «Acepto el borrador» con un codigo de
 * seis digitos. Aceptar el borrador no es firmar la escritura.
 */
export function PartyReviewPage() {
  const { transferId = '' } = useParams();
  const { t } = useTranslation();
  const query = usePartyCase(transferId);

  if (query.isLoading) return <Loading />;
  if (!query.data) {
    return (
      <div className="m-ncase-party-page">
        <ErrorAlert error={query.error} />
        <Link to="/my-transfers">{t('notaryCase.review.back')}</Link>
      </div>
    );
  }
  return <Review detail={query.data} />;
}

function Review({ detail }: { detail: CaseDetail }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const money = useMoney();
  const links = usePartyCaseLinks(detail.id);
  const [showChanges, setShowChanges] = useState(false);
  const [asking, setAsking] = useState(false);
  const [showLog, setShowLog] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const version = detail.acceptance.version;
  const versionInfo = detail.draft.versions.find((item) => item.version === version);
  const diff = usePartyDraftDiff(detail.id, showChanges ? version : null);
  const mine = myAcceptance(detail);
  const vehicle = [detail.vehicle.brand, detail.vehicle.style, detail.vehicle.year].filter(Boolean).join(' ') || detail.title;
  const notaryName = detail.notary?.fullName ?? detail.notary?.officeName ?? t('notaryCase.review.notaryPending');

  return (
    <div className="m-ncase-party-page">
      <header className="m-ncase-party-hero">
        <p>
          <Link to="/my-transfers">{t('notaryCase.review.back')}</Link>
        </p>
        <span className="m-ncase-party-hero__eyebrow">{t('notaryCase.review.caseLabel', { number: detail.caseNumber ?? '' })}</span>
        <h1>{detail.stage === 'ACCEPTANCE' && version ? t('notaryCase.review.title') : t('notaryCase.review.titleCase')}</h1>
        <div className="m-ncase-party-hero__stage">
          <StageBar stage={detail.stage} />
          <span>{t('notaryCase.stage.' + detail.stage)}</span>
        </div>
      </header>

      {detail.origin === 'EXTERNAL' ? <ExternalNotice /> : null}
      <div className="m-ncase-party-grid">
        <div className="m-ncase-party-main">
          <section className="m-ncase-card m-ncase-summary-card">
            <dl className="m-ncase-summary">
              <div>
                <dt>{t('notaryCase.review.vehicle')}</dt>
                <dd>{vehicle}</dd>
              </div>
              <div>
                <dt>{t('notaryCase.review.price')}</dt>
                <dd>{casePrice(detail, money, format.price)}</dd>
              </div>
              <div>
                <dt>{t('notaryCase.review.notary')}</dt>
                <dd>{notaryName}</dd>
              </div>
              <div>
                <dt>{t('notaryCase.review.yourCosts')}</dt>
                <dd>{money(detail.fees.myShare ?? 0)}</dd>
              </div>
            </dl>
          </section>

          {version && versionInfo ? (
            <section className="m-ncase-card">
              <header className="m-ncase-card__head">
                <h2 className="m-ncase-card__title">{t('notaryCase.review.draftTitle', { version })}</h2>
                {version > 1 ? (
                  <button type="button" className="m-ncase-linkbtn" aria-pressed={showChanges} onClick={() => setShowChanges(!showChanges)}>
                    {showChanges ? t('notaryCase.review.fullText') : t('notaryCase.review.seeChanges')}
                  </button>
                ) : null}
              </header>
              {version > 1 && versionInfo.changeNote ? (
                <p className="m-ncase-note m-ncase-note--warn">
                  {t('notaryCase.review.changeNote', { version, note: versionInfo.changeNote })}{' '}
                  {!showChanges ? (
                    <button type="button" className="m-ncase-linkbtn" onClick={() => setShowChanges(true)}>
                      <strong>{t('notaryCase.review.seeChanges')}</strong>
                    </button>
                  ) : null}
                </p>
              ) : null}
              {showChanges && diff.data ? <DeedDiff parts={diff.data.parts} /> : detail.draft.body ? <DeedDocument body={detail.draft.body} /> : null}
              <p className="m-ncase-hash" title={versionInfo.pdfSha256}>
                {t('notaryCase.draft.hash', { hash: shortHash(versionInfo.pdfSha256) })}
              </p>
            </section>
          ) : (
            <section className="m-ncase-card">
              <p className="m-ncase-muted">{t('notaryCase.review.noDraft')}</p>
            </section>
          )}

          <section className="m-ncase-card">
            <header className="m-ncase-card__head">
              <h2 className="m-ncase-card__title">{t('notaryCase.fees.title')}</h2>
              {detail.fees.paidAt ? <Pill tone="ok">{t('notaryCase.fees.paid')}</Pill> : null}
            </header>
            <CostsTable fees={detail.fees} mine />
            {detail.fees.feeOverrideReason ? <p className="m-ncase-muted">{t('notaryCase.review.adjusted', { reason: detail.fees.feeOverrideReason })}</p> : null}
            {detail.terms.feeReviewStatus === 'PENDING' && !detail.fees.paidAt ? (
              <p className="m-ncase-muted">{t('notaryCase.terms.underReview')}</p>
            ) : null}
            <PayFees detail={detail} />
          </section>

          <PartyDocuments detail={detail} />

          <section className="m-ncase-card">
            <h2 className="m-ncase-card__title">{t('notaryCase.signing.title')}</h2>
            <p>
              {detail.signing.deedNumber
                ? t('notaryCase.signing.signed', { number: detail.signing.deedNumber, ref: detail.signing.protocolRef ?? '', date: format.date(detail.signing.signedOn) })
                : detail.signing.scheduledAt
                  ? t('notaryCase.signing.appointment', { at: format.dateTime(detail.signing.scheduledAt), place: detail.signing.place ?? '' })
                  : t('notaryCase.review.signingLater')}
            </p>
            {detail.registry.presentationNumber ? (
              <p>
                {detail.registry.registeredOn
                  ? t('notaryCase.registry.registered', { date: format.date(detail.registry.registeredOn), number: detail.registry.presentationNumber })
                  : detail.registry.defects
                    ? t('notaryCase.registry.defective', { defects: detail.registry.defects })
                    : t('notaryCase.registry.presented', { number: detail.registry.presentationNumber, date: format.date(detail.registry.presentedOn) })}
              </p>
            ) : null}
            <button type="button" className="m-ncase-linkbtn" onClick={() => setShowLog(true)}>
              {t('notaryCase.review.myActivity')}
            </button>
          </section>
        </div>

        <aside className="m-ncase-party-aside" aria-label={t('notaryCase.review.decision')}>
          <section className="m-ncase-card m-ncase-decision">
            {version ? (
              <>
                <Button
                  variant="secondary"
                  className="m-ncase-wide"
                  onClick={() => {
                    setError(null);
                    openSigned(() => links.draftPdf()).catch(setError);
                  }}
                >
                  {t('notaryCase.review.readPdf')}
                </Button>
                {detail.actions.includes('REQUEST_CHANGE') ? (
                  <Button variant="secondary" className="m-ncase-wide" onClick={() => setAsking(true)}>
                    {t('notaryCase.review.askChange')}
                  </Button>
                ) : null}
                <ErrorAlert error={error} />
              </>
            ) : null}
            {mine?.state === 'ACCEPTED' ? (
              <Alert tone="success" title={t('notaryCase.review.acceptedTitle', { version })}>
                {t('notaryCase.review.acceptedBody', { at: format.dateTime(mine.at), channel: t('notaryCase.channel.' + (mine.channel ?? 'SMS')), hash: shortHash(mine.pdfSha256) })}
              </Alert>
            ) : detail.actions.includes('ACCEPT') ? (
              <AcceptBox detail={detail} />
            ) : null}
            {version ? (
              <>
                <h3 className="m-ncase-decision__sub">{t('notaryCase.review.bothParties')}</h3>
                <AcceptanceList detail={detail} />
              </>
            ) : null}
            <p className="m-ncase-legal">{t('notaryCase.review.legal')}</p>
          </section>
        </aside>
      </div>
      {asking ? <AskChangeDialog detail={detail} onClose={() => setAsking(false)} /> : null}
      {showLog ? <ActivityDialog detail={detail} onClose={() => setShowLog(false)} /> : null}
    </div>
  );
}

function AcceptBox({ detail }: { detail: CaseDetail }) {
  const { t } = useTranslation();
  const actions = usePartyCaseAction(detail.id);
  const challenge = detail.acceptance.code;
  const options = detail.acceptance.options;
  const [channel, setChannel] = useState<OtpChannel | null>(options[0]?.channel ?? null);
  const [code, setCode] = useState('');
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    if (!challenge) return undefined;
    const timer = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, [challenge]);
  const left = secondsLeft(challenge?.expiresAt, now);
  const failed = actions.accept.error ? errorCode(actions.accept.error) : null;
  // La aceptación queda atada a la versión y a la huella del PDF que la parte tiene en pantalla.
  const shown = detail.acceptance.version != null && detail.acceptance.pdfSha256
    ? { version: detail.acceptance.version, pdfSha256: detail.acceptance.pdfSha256 }
    : null;
  const send = (selected: OtpChannel) => {
    if (!shown) return;
    setCode('');
    actions.accept.reset();
    actions.requestCode.mutate({ channel: selected, ...shown });
  };

  if (!challenge || left === 0 || challenge.remainingAttempts === 0) {
    return (
      <div className="m-ncase-accept-box">
        <h3>{t('notaryCase.review.acceptTitle')}</h3>
        <p className="m-ncase-muted">{challenge ? t('notaryCase.review.codeGone') : t('notaryCase.review.chooseChannel')}</p>
        {options.length === 0 ? <Alert tone="warning">{t('notaryCase.review.noChannel')}</Alert> : null}
        <div className="m-ncase-channels" role="radiogroup" aria-label={t('notaryCase.review.channel')}>
          {options.map((option) => (
            <label key={option.channel} className={'m-ncase-channel' + (channel === option.channel ? ' is-selected' : '')}>
              <input type="radio" name="otp-channel" checked={channel === option.channel} onChange={() => setChannel(option.channel)} />
              <strong>{t('notaryCase.channel.' + option.channel)}</strong>
              <small>{option.maskedDestination ?? ''}</small>
            </label>
          ))}
        </div>
        <Button className="m-ncase-wide" disabled={!channel || !shown} loading={actions.requestCode.isPending} onClick={() => channel && send(channel)}>
          {t('notaryCase.review.sendCode')}
        </Button>
        <ErrorAlert error={actions.requestCode.error} />
      </div>
    );
  }

  return (
    <form
      className="m-ncase-accept-box"
      onSubmit={(event) => {
        event.preventDefault();
        if (code.length === 6 && shown) {
          actions.accept.mutate({ code: normalizeCode(code), ...shown }, { onSuccess: () => setCode('') });
        }
      }}
    >
      <h3 className="m-ncase-accept-box__prompt">
        {t('notaryCase.review.enterCode', { destination: challenge.maskedDestination ?? t('notaryCase.channel.' + challenge.channel) })}
      </h3>
      <OtpBoxes value={code} onChange={setCode} label={t('notaryCase.review.codeLabel')} invalid={failed === 'CASE_OTP_INVALID'} disabled={actions.accept.isPending} />
      <p className="m-ncase-muted m-ncase-center" aria-live="polite">
        {t('notaryCase.review.expiresIn', { time: mmss(left) })} · {t('notaryCase.review.attempts', { count: challenge.remainingAttempts })}
      </p>
      <Button type="submit" className="m-ncase-wide m-ncase-accept-btn" disabled={code.length !== 6 || !shown} loading={actions.accept.isPending}>
        {t('notaryCase.review.accept')}
      </Button>
      <ErrorAlert error={actions.accept.error ?? actions.requestCode.error} />
      {challenge.remainingSends > 0 ? (
        <p className="m-ncase-center">
          <button type="button" className="m-ncase-linkbtn" disabled={actions.requestCode.isPending} onClick={() => send(challenge.channel)}>
            {t('notaryCase.review.resend', { count: challenge.remainingSends })}
          </button>
          {options.filter((option) => option.channel !== challenge.channel).map((option) => (
            <span key={option.channel}>
              {' · '}
              <button type="button" className="m-ncase-linkbtn" disabled={actions.requestCode.isPending} onClick={() => send(option.channel)}>
                {t('notaryCase.review.useChannel', { channel: t('notaryCase.channel.' + option.channel) })}
              </button>
            </span>
          ))}
        </p>
      ) : null}
    </form>
  );
}

function PayFees({ detail }: { detail: CaseDetail }) {
  const { t } = useTranslation();
  const actions = usePartyCaseAction(detail.id);
  const money = useMoney();
  // La página de cobro llega de la API: solo se abre si es del propio portal o de un procesador permitido (S01).
  const [blocked, setBlocked] = useState(false);
  const pay = () => {
    setBlocked(false);
    actions.checkout.mutate(undefined, {
      onSuccess: (checkout) => {
        const url = safeCheckoutUrl(checkout.checkoutUrl, window.location.origin);
        if (url) window.location.assign(url);
        else setBlocked(true);
      },
    });
  };
  if (!detail.actions.includes('PAY_FEES')) {
    if (!detail.fees.paidAt && detail.stage !== 'FEES' && viewerParty(detail)) {
      return <p className="m-ncase-muted">{t('notaryCase.review.payLater')}</p>;
    }
    return null;
  }
  return (
    <div className="m-ncase-actions">
      <Button loading={actions.checkout.isPending} onClick={pay}>
        {t('notaryCase.review.pay', { amount: money(detail.fees.myShare) })}
      </Button>
      <ErrorAlert error={actions.checkout.error} />
      {blocked ? <Alert tone="error">{t('hostedPayment.formError')}</Alert> : null}
    </div>
  );
}

function PartyDocuments({ detail }: { detail: CaseDetail }) {
  const { t } = useTranslation();
  const party = viewerParty(detail);
  const actions = usePartyCaseAction(detail.id);
  const links = usePartyCaseLinks(detail.id);
  const { mutation: upload, progress } = useUploadWithProgress();
  const [uploading, setUploading] = useState<CaseDocumentType | null>(null);
  const [error, setError] = useState<unknown>(null);
  const latest = latestByType(detail.documents);
  const mineTypes = detail.requiredDocuments.filter((type) => defaultParty(type) === party);
  if (!party || mineTypes.length === 0) return null;
  const onFile = (type: CaseDocumentType) => (file: File) => {
    setUploading(type);
    upload.mutate(
      { file, kind: 'NOTARY_DOCUMENT' },
      {
        onSuccess: (media) => actions.upload.mutate({ type, mediaId: media.id }, { onSettled: () => setUploading(null) }),
        onError: () => setUploading(null),
      },
    );
  };
  return (
    <section className="m-ncase-card">
      <h2 className="m-ncase-card__title">{t('notaryCase.review.yourDocuments')}</h2>
      <ul className="m-ncase-docs">
        {mineTypes.map((type) => {
          const document = latest.get(type);
          return (
            <li key={type}>
              <span>
                {t('notaryCase.documentType.' + type)}
                {document?.rejectionReason ? <small className="m-ncase-bad">{document.rejectionReason}</small> : null}
              </span>
              <span className="m-ncase-docs__side">
                <Pill tone={documentTone(document)}>{document ? t('notaryCase.documents.review.' + document.reviewStatus) : t('notaryCase.review.toUpload')}</Pill>
                {document?.mine ? (
                  <button type="button" className="m-ncase-linkbtn" onClick={() => openSigned(() => links.document(document.id)).catch(setError)}>
                    {t('notaryCase.documents.open')}
                  </button>
                ) : null}
              </span>
              {detail.actions.includes('DOCUMENTS') && (!document || document.reviewStatus === 'REJECTED') ? (
                <div className="m-ncase-docs__upload">
                  <FileField label={t('notaryCase.review.uploadFor', { type: t('notaryCase.documentType.' + type) })} accept={acceptFor('NOTARY_DOCUMENT')} disabled={uploading !== null} onFile={onFile(type)} />
                  {uploading === type && progress != null ? <progress max={1} value={progress} aria-label={t('notaryCase.documents.progress')} /> : null}
                </div>
              ) : null}
            </li>
          );
        })}
      </ul>
      <ErrorAlert error={error ?? upload.error ?? actions.upload.error} />
    </section>
  );
}

function AskChangeDialog({ detail, onClose }: { detail: CaseDetail; onClose: () => void }) {
  const { t } = useTranslation();
  const actions = usePartyCaseAction(detail.id);
  const [comment, setComment] = useState('');
  return (
    <Dialog
      open
      title={t('notaryCase.review.askChangeTitle')}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('notaryCase.cancel')}
          </Button>
          <Button loading={actions.requestChange.isPending} disabled={!comment.trim()} onClick={() => actions.requestChange.mutate(comment.trim(), { onSuccess: onClose })}>
            {t('notaryCase.review.askChangeSend')}
          </Button>
        </>
      }
    >
      <TextAreaField label={t('notaryCase.review.askChangeLabel')} hint={t('notaryCase.review.askChangeHint')} required maxLength={1000} rows={5} value={comment} onChange={(event) => setComment(event.target.value)} />
      <ErrorAlert error={actions.requestChange.error} />
    </Dialog>
  );
}

function ActivityDialog({ detail, onClose }: { detail: CaseDetail; onClose: () => void }) {
  const { t } = useTranslation();
  const events = usePartyCaseEvents(detail.id);
  return (
    <Dialog open title={t('notaryCase.review.myActivity')} onClose={onClose}>
      {events.isLoading ? <Loading /> : null}
      <ErrorAlert error={events.error} />
      {events.data ? <EventList events={events.data} showActor={false} /> : null}
    </Dialog>
  );
}
