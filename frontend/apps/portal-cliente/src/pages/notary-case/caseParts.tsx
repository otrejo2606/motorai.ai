import { Fragment, useRef, type ClipboardEvent, type KeyboardEvent, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import {
  CASE_STAGES,
  acceptedCount,
  shortHash,
  stageIndex,
  type CaseCheck,
  type CaseDetail,
  type CaseDocument,
  type CaseEvent,
  type CaseFees,
  type CaseStage,
  type DiffPart,
} from '@motoria/api';
import { Alert, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { cleanDiff, deedBlocks, deedSpans } from './deedMarkdown';

// Piezas comunes del expediente notarial (add-modulo-notarios): las usan la vista del notario, la de las partes y la
// del backoffice. Todo el texto del borrador se pinta como texto (nunca HTML).

export function useMoney() {
  const format = useFormat(appConfig.currency);
  return (value: number | null | undefined) => (value == null ? '—' : format.price(value, 'CRC'));
}

/**
 * Precio del expediente: el pactado (en colones) o, mientras no se registre, el del anuncio o el declarado por el
 * notario en su moneda (un trámite externo puede declararse en dólares).
 */
export function casePrice(
  detail: CaseDetail,
  money: (value: number | null | undefined) => string,
  price: (value: number, currency?: string | null) => string,
): string {
  if (detail.terms.agreedPrice != null || detail.vehicle.listingPrice == null) return money(detail.terms.agreedPrice);
  return price(detail.vehicle.listingPrice, detail.vehicle.listingCurrency ?? 'CRC');
}

/**
 * Aviso fijo de un trámite externo (add-tramite-notarial-externo): Motoria no verificó ese vehículo; no tiene sello ni
 * certificación de Motoria. Lo ven la notaría y las partes.
 */
export function ExternalNotice() {
  const { t } = useTranslation();
  return (
    <p className="m-ncase-note m-ncase-note--warn" role="note">
      <strong>{t('notaryCase.external.noSealTitle')}</strong> {t('notaryCase.external.noSealBody')}
    </p>
  );
}

/** Resumen corto de cada etapa para la columna de avance. */
export function stageNotes(detail: CaseDetail, t: (key: string, options?: Record<string, unknown>) => string) {
  const approved = detail.documents.filter((document) => document.reviewStatus === 'APPROVED').length;
  const required = detail.requiredDocuments.length;
  const checksOk = detail.checks.filter((check) => check.status === 'OK').length;
  return {
    FILE: t('notaryCase.stageNote.FILE', { ok: checksOk, total: detail.checks.length }),
    DOCUMENTS: t('notaryCase.stageNote.DOCUMENTS', { done: Math.min(approved, required), total: required }),
    DRAFT: detail.draft.latestVersion
      ? t('notaryCase.stageNote.DRAFT', { version: detail.draft.latestVersion })
      : t('notaryCase.stageNote.DRAFT_NONE'),
    ACCEPTANCE: t('notaryCase.stageNote.ACCEPTANCE', { count: acceptedCount(detail.acceptance) }),
    FEES: detail.fees.paidAt ? t('notaryCase.stageNote.FEES_PAID') : t('notaryCase.stageNote.FEES'),
    SIGNATURE: detail.signing.deedNumber
      ? t('notaryCase.stageNote.SIGNED', { number: detail.signing.deedNumber })
      : t('notaryCase.stageNote.SIGNATURE'),
    REGISTRY: detail.registry.presentationNumber
      ? t('notaryCase.stageNote.PRESENTED', { number: detail.registry.presentationNumber })
      : t('notaryCase.stageNote.REGISTRY'),
    REGISTERED: detail.registry.registeredOn ? t('notaryCase.stageNote.REGISTERED_ON') : '',
  } satisfies Record<CaseStage, string>;
}

export function StageRail({ detail, footer }: { detail: CaseDetail; footer?: ReactNode }) {
  const { t } = useTranslation();
  const current = stageIndex(detail.stage);
  const notes = stageNotes(detail, t);
  const cancelled = detail.status === 'CANCELLED';
  return (
    <nav className="m-ncase-card m-ncase-stages" aria-label={t('notaryCase.stagesTitle')}>
      <h2 className="m-ncase-card__title">{t('notaryCase.stagesTitle')}</h2>
      <ol className="m-ncase-stages__list">
        {CASE_STAGES.map((stage, index) => {
          const state = cancelled ? 'todo' : index < current || (stage === 'REGISTERED' && index === current) ? 'done' : index === current ? 'now' : 'todo';
          return (
            <li key={stage} className={'m-ncase-stage m-ncase-stage--' + state} aria-current={state === 'now' ? 'step' : undefined}>
              <span className="m-ncase-stage__dot" aria-hidden="true">
                {state === 'done' ? '✓' : index + 1}
              </span>
              <span>
                <strong>{t('notaryCase.stage.' + stage)}</strong>
                {notes[stage] ? <small>{notes[stage]}</small> : null}
              </span>
              {state === 'done' ? <span className="m-visually-hidden">{t('notaryCase.stageDone')}</span> : null}
            </li>
          );
        })}
      </ol>
      {cancelled ? <p className="m-ncase-note m-ncase-note--warn">{t('notaryCase.cancelled', { reason: detail.cancellationReason ?? '' })}</p> : null}
      {footer ? <div className="m-ncase-stages__footer">{footer}</div> : null}
    </nav>
  );
}

/** Indicador compacto de avance para listas y movil: ocho segmentos. */
export function StageBar({ stage }: { stage: CaseStage }) {
  const { t } = useTranslation();
  const current = stageIndex(stage);
  return (
    <span className="m-ncase-bar" role="img" aria-label={t('notaryCase.stageOf', { index: current + 1, stage: t('notaryCase.stage.' + stage) })}>
      {CASE_STAGES.map((item, index) => (
        <span key={item} className={index < current ? 'is-done' : index === current ? 'is-now' : ''} />
      ))}
    </span>
  );
}

function Spans({ text }: { text: string }) {
  return (
    <>
      {deedSpans(text).map((span, index) => {
        let node: ReactNode = span.text;
        if (span.italic) node = <em>{node}</em>;
        if (span.bold) node = <strong>{node}</strong>;
        return <Fragment key={index}>{node}</Fragment>;
      })}
    </>
  );
}

/** El borrador con su tipografia de escritura; los datos pendientes se resaltan en ambar. */
export function DeedDocument({ body, compact = false }: { body: string; compact?: boolean }) {
  return (
    <div className={'m-ncase-deed' + (compact ? ' m-ncase-deed--compact' : '')}>
      {deedBlocks(body).map((block, index) => {
        const content = <PendingAware text={block.text} />;
        switch (block.kind) {
          case 'HEADING':
            return <h3 key={index}>{content}</h3>;
          case 'SUBHEADING':
            return <h4 key={index}>{content}</h4>;
          case 'ITEM':
            return (
              <p key={index} className="m-ncase-deed__item">
                {content}
              </p>
            );
          case 'SPACE':
            return <span key={index} className="m-ncase-deed__space" aria-hidden="true" />;
          default:
            return <p key={index}>{content}</p>;
        }
      })}
    </div>
  );
}

function PendingAware({ text }: { text: string }) {
  const pieces = text.split(/(\[[a-z_.]+ pendiente\])/g);
  return (
    <>
      {pieces.map((piece, index) =>
        /^\[[a-z_.]+ pendiente\]$/.test(piece) ? (
          <mark key={index} className="m-ncase-deed__pending">
            {piece}
          </mark>
        ) : (
          <Spans key={index} text={piece} />
        ),
      )}
    </>
  );
}

/** Cambios entre dos versiones en el mismo texto: lo agregado resaltado, lo quitado tachado. */
export function DeedDiff({ parts }: { parts: DiffPart[] }) {
  const { t } = useTranslation();
  return (
    <div className="m-ncase-deed m-ncase-deed--diff">
      {cleanDiff(parts).map((part, index) =>
        part.op === 'ADDED' ? (
          <ins key={index}>
            <span className="m-visually-hidden">{t('notaryCase.diff.added')} </span>
            {part.text}
          </ins>
        ) : part.op === 'REMOVED' ? (
          <del key={index}>
            <span className="m-visually-hidden">{t('notaryCase.diff.removed')} </span>
            {part.text}
          </del>
        ) : (
          <span key={index}>{part.text}</span>
        ),
      )}
    </div>
  );
}

export function CheckGrid({ checks, action }: { checks: CaseCheck[]; action?: (check: CaseCheck) => ReactNode }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  return (
    <ul className="m-ncase-checks">
      {checks.map((check) => (
        <li key={check.kind} className={'m-ncase-check m-ncase-check--' + check.status.toLowerCase()}>
          <strong>
            <span aria-hidden="true">{check.status === 'OK' ? '✓ ' : check.status === 'WARNING' ? '! ' : '○ '}</span>
            {t('notaryCase.check.' + check.kind)}
          </strong>
          <span className="m-visually-hidden">{t('notaryCase.checkStatus.' + check.status)}</span>
          <span>{check.detail || t('notaryCase.checkStatus.' + check.status)}</span>
          <small>
            {check.source ? t('notaryCase.checkSource.' + check.source, { defaultValue: check.source }) : ''}
            {check.checkedAt ? ' · ' + format.dateTime(check.checkedAt) : ''}
          </small>
          {action ? action(check) : null}
        </li>
      ))}
    </ul>
  );
}

export function documentTone(document: CaseDocument | undefined): 'ok' | 'warn' | 'bad' | 'todo' {
  if (!document) return 'todo';
  if (document.reviewStatus === 'APPROVED') return 'ok';
  if (document.reviewStatus === 'REJECTED') return 'bad';
  return 'warn';
}

export function Pill({ tone, children }: { tone: 'ok' | 'warn' | 'bad' | 'todo' | 'info'; children: ReactNode }) {
  return <span className={'m-ncase-pill m-ncase-pill--' + tone}>{children}</span>;
}

export function CostsTable({ fees, mine = false }: { fees: CaseFees; mine?: boolean }) {
  const { t } = useTranslation();
  const money = useMoney();
  const pct = (value: number | null) => (value == null ? '' : String(value).replace('.', ',') + ' %');
  if (fees.total == null) {
    return <p className="m-ncase-muted">{t('notaryCase.fees.needsPrice')}</p>;
  }
  return (
    <>
      <dl className="m-ncase-costs">
        <div>
          <dt>
            {t('notaryCase.fees.notary')}
            {fees.feeOverrideReason ? <small>{t('notaryCase.fees.adjusted', { reason: fees.feeOverrideReason })}</small> : null}
          </dt>
          <dd>{money(fees.notaryFees)}</dd>
        </div>
        <div>
          <dt>{t('notaryCase.fees.vat', { pct: pct(fees.vatPct) })}</dt>
          <dd>{money(fees.vat)}</dd>
        </div>
        <div>
          <dt>{t('notaryCase.fees.tax', { pct: pct(fees.transferTaxPct) })}</dt>
          <dd>{money(fees.transferTax)}</dd>
        </div>
        <div>
          <dt>{t('notaryCase.fees.registry')}</dt>
          <dd>{money(fees.registryAndStamps)}</dd>
        </div>
        <div className="m-ncase-costs__total">
          <dt>{t('notaryCase.fees.total')}</dt>
          <dd>{money(fees.total)}</dd>
        </div>
        {mine && fees.myShare != null && fees.myShare !== fees.total ? (
          <div className="m-ncase-costs__mine">
            <dt>{t('notaryCase.fees.myShare')}</dt>
            <dd>{money(fees.myShare)}</dd>
          </div>
        ) : null}
      </dl>
      <p className="m-ncase-muted">
        {t('notaryCase.fees.base', { base: money(fees.base) })} ·{' '}
        {fees.paidAt
          ? t('notaryCase.fees.paidOn', { via: t('notaryCase.fees.via.' + (fees.paidVia ?? 'ONLINE')) })
          : t('notaryCase.fees.payer.' + fees.payer)}
        {fees.invoiceNumber ? ' · ' + t('notaryCase.fees.invoice', { number: fees.invoiceNumber }) : ''}
      </p>
    </>
  );
}

export function AcceptanceList({ detail }: { detail: CaseDetail }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  return (
    <ul className="m-ncase-accept">
      {detail.acceptance.parties.map((party) => (
        <li key={party.party}>
          <div>
            <strong>{t('notaryCase.party.' + party.party)}</strong>
            <small>
              {party.state === 'ACCEPTED'
                ? t('notaryCase.acceptance.acceptedVia', {
                    channel: t('notaryCase.channel.' + (party.channel ?? 'SMS')),
                    at: format.dateTime(party.at),
                  })
                : party.state === 'CHANGES_REQUESTED'
                  ? t('notaryCase.acceptance.askedChange', { comment: party.comment ?? '', at: format.dateTime(party.at) })
                  : t('notaryCase.acceptance.waiting')}
            </small>
            {party.pdfSha256 ? (
              <small className="m-ncase-hash" title={party.pdfSha256}>
                {t('notaryCase.acceptance.hash', { hash: shortHash(party.pdfSha256) })}
              </small>
            ) : null}
          </div>
          <Pill tone={party.state === 'ACCEPTED' ? 'ok' : party.state === 'CHANGES_REQUESTED' ? 'warn' : 'todo'}>
            {t('notaryCase.acceptance.state.' + party.state)}
          </Pill>
        </li>
      ))}
    </ul>
  );
}

export function EventList({ events, showActor = true }: { events: CaseEvent[]; showActor?: boolean }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  if (events.length === 0) return <p className="m-ncase-muted">{t('notaryCase.events.empty')}</p>;
  return (
    <ol className="m-ncase-events">
      {events.map((event, index) => (
        <li key={index}>
          <time dateTime={event.occurredAt}>{format.dateTime(event.occurredAt)}</time>
          <span>
            <strong>{t('notaryCase.action.' + event.action, { defaultValue: event.action })}</strong>
            {showActor ? ' · ' + t('notaryCase.role.' + event.actorRole, { defaultValue: event.actorRole }) : ''}
            {event.detail ? <small>{event.detail}</small> : null}
          </span>
        </li>
      ))}
    </ol>
  );
}

/** Seis casillas para el codigo; acepta pegar el codigo completo y se mueve con flechas y retroceso. */
export function OtpBoxes({
  value,
  onChange,
  disabled,
  label,
  invalid,
}: {
  value: string;
  onChange: (value: string) => void;
  disabled?: boolean;
  label: string;
  invalid?: boolean;
}) {
  const refs = useRef<Array<HTMLInputElement | null>>([]);
  const digits = value.padEnd(6, ' ').slice(0, 6).split('');
  const focus = (index: number) => refs.current[Math.max(0, Math.min(5, index))]?.focus();
  const setAt = (index: number, digit: string) => {
    const next = digits.slice();
    next[index] = digit || ' ';
    onChange(next.join('').replace(/\s+$/, '').replace(/\s/g, ''));
  };
  const onKey = (index: number) => (event: KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'Backspace' && digits[index] === ' ') {
      event.preventDefault();
      setAt(index - 1, '');
      focus(index - 1);
    } else if (event.key === 'ArrowLeft') {
      focus(index - 1);
    } else if (event.key === 'ArrowRight') {
      focus(index + 1);
    }
  };
  const onPaste = (event: ClipboardEvent<HTMLInputElement>) => {
    const pasted = event.clipboardData.getData('text').replace(/\D/g, '').slice(0, 6);
    if (pasted) {
      event.preventDefault();
      onChange(pasted);
      focus(pasted.length);
    }
  };
  return (
    <fieldset className={'m-ncase-otp' + (invalid ? ' m-ncase-otp--invalid' : '')} disabled={disabled}>
      <legend className="m-visually-hidden">{label}</legend>
      {digits.map((digit, index) => (
        <input
          key={index}
          ref={(node) => {
            refs.current[index] = node;
          }}
          inputMode="numeric"
          autoComplete={index === 0 ? 'one-time-code' : 'off'}
          pattern="[0-9]"
          maxLength={1}
          aria-label={label + ' ' + (index + 1)}
          aria-invalid={invalid || undefined}
          value={digit.trim()}
          onPaste={onPaste}
          onKeyDown={onKey(index)}
          onChange={(event) => {
            const typed = event.target.value.replace(/\D/g, '');
            if (typed.length > 1) {
              onChange((value.slice(0, index) + typed).slice(0, 6));
              focus(index + typed.length);
              return;
            }
            setAt(index, typed);
            if (typed) focus(index + 1);
          }}
        />
      ))}
    </fieldset>
  );
}

/** Abre una URL firmada de vida corta en otra pestaña sin guardarla. */
export async function openSigned(fetcher: () => Promise<{ url: string }>) {
  const opened = window.open('about:blank', '_blank');
  if (opened) opened.opener = null;
  let url: string;
  try {
    url = (await fetcher()).url;
  } catch (error) {
    opened?.close();
    throw error;
  }
  if (opened) {
    opened.location.href = url;
  } else {
    window.location.assign(url);
  }
}

/** Aviso (no bloquea) de precio pactado muy por debajo del valor fiscal frente a vehículos similares. */
export function FiscalCheckNotice({ check }: { check: CaseDetail['terms']['fiscalCheck'] }) {
  const { t } = useTranslation();
  if (!check || check.status === 'OK') return null;
  const pct = (ratio: number | null) => (ratio == null ? '' : String(Math.round(ratio * 100)));
  return (
    <Alert tone="warning">
      {t('notaryCase.terms.fiscalCheck.' + check.status, {
        pct: pct(check.ratio),
        median: pct(check.expectedMedianRatio),
        samples: check.samples ?? 0,
      })}
    </Alert>
  );
}
