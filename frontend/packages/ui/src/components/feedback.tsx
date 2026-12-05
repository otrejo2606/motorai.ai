import { useEffect, useId, useRef, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { ApiError, type CertificationLevel, type TrustLevel } from '@motoria/api';

export type Tone = 'info' | 'success' | 'warning' | 'error';

export interface AlertProps {
  tone?: Tone;
  title?: ReactNode;
  children?: ReactNode;
}

export function Alert({ tone = 'info', title, children }: AlertProps) {
  return (
    <div className={'m-alert m-alert--' + tone} role={tone === 'error' ? 'alert' : 'status'}>
      {title ? <p className="m-alert__title">{title}</p> : null}
      {children ? <div className="m-alert__body">{children}</div> : null}
    </div>
  );
}

/** Devuelve el codigo estable de un error (ErrorResponse.code) o UNKNOWN. */
export function errorCode(error: unknown): string {
  if (error instanceof ApiError) return error.code;
  return 'UNKNOWN';
}

/** Traduce un error del backend con la clave errors.CODIGO; si no existe, usa errors.UNKNOWN. */
export function useErrorMessage() {
  const { t, i18n } = useTranslation();
  return (error: unknown): string => {
    const code = errorCode(error);
    const key = 'errors.' + code;
    return i18n.exists(key) ? t(key) : t('errors.UNKNOWN');
  };
}

/**
 * Traduce un codigo de details: primero como error (errors.CODIGO) y si no, como toma de foto
 * (photoProtocol.slots.CODIGO.label). Los errores del equipamiento (add-caracteristicas-vehiculo) traen codigos de
 * caracteristica (features.CODIGO) o nombres de campo de la ficha (fields.NOMBRE). Devuelve null si no hay traduccion.
 */
export function useDetailLabel() {
  const { t, i18n } = useTranslation();
  return (code: string): string | null => {
    if (i18n.exists('errors.' + code)) return t('errors.' + code);
    if (i18n.exists('photoProtocol.slots.' + code + '.label')) {
      return t('errors.missingSlot', { slot: t('photoProtocol.slots.' + code + '.label') });
    }
    if (i18n.exists('features.' + code)) return t('features.' + code);
    if (i18n.exists('fields.' + code)) return t('fields.' + code);
    return null;
  };
}

export function ErrorAlert({ error }: { error: unknown }) {
  const { t, i18n } = useTranslation();
  const message = useErrorMessage();
  const detailLabel = useDetailLabel();
  if (!error) return null;
  const code = errorCode(error);
  const details =
    error instanceof ApiError
      ? error.details
          .filter((detail) => detail !== code)
          .map((detail) => detailLabel(detail))
          .filter((label): label is string => Boolean(label))
      : [];
  // Solo se nombran los campos con traduccion (fields.NOMBRE); los demas quedan cubiertos por errors.VALIDATION_ERROR.
  const violations = error instanceof ApiError && code === 'VALIDATION_ERROR' ? error.violations : [];
  const invalidFields = Array.from(
    new Set(
      violations
        .map((violation) => violation.field.split('.').pop() ?? '')
        .filter((name) => name !== '' && i18n.exists('fields.' + name))
        .map((name) => t('fields.' + name)),
    ),
  );
  return (
    <Alert tone="error" title={t('common.errorTitle')}>
      <p>{message(error)}</p>
      {details.length > 0 ? (
        <ul>
          {details.map((label) => (
            <li key={label}>{label}</li>
          ))}
        </ul>
      ) : null}
      {invalidFields.length > 0 ? (
        <ul>
          {invalidFields.map((field) => (
            <li key={field}>{t('errors.fieldInvalid', { field })}</li>
          ))}
        </ul>
      ) : null}
    </Alert>
  );
}

export function Loading({ label }: { label?: string }) {
  const { t } = useTranslation();
  return (
    <div className="m-loading" role="status" aria-live="polite">
      <span className="m-spinner" aria-hidden="true" />
      <span>{label ?? t('common.loading')}</span>
    </div>
  );
}

export function EmptyState({ children }: { children: ReactNode }) {
  return <p className="m-empty">{children}</p>;
}

export function Card({ title, children, actions }: { title?: ReactNode; children: ReactNode; actions?: ReactNode }) {
  return (
    <section className="m-card">
      {title ? <h2 className="m-card__title">{title}</h2> : null}
      <div className="m-card__body">{children}</div>
      {actions ? <div className="m-card__actions">{actions}</div> : null}
    </section>
  );
}

export function Badge({ tone = 'info', children }: { tone?: Tone | 'neutral'; children: ReactNode }) {
  return <span className={'m-badge m-badge--' + tone}>{children}</span>;
}

export function TrustBadge({ level }: { level: TrustLevel | null | undefined }) {
  const { t } = useTranslation();
  const value: TrustLevel = level ?? 'NONE';
  return (
    <Badge tone={value === 'REGISTRY_VERIFIED' ? 'success' : 'neutral'}>{t('trust.' + value)}</Badge>
  );
}

/**
 * Sello de certificacion vigente (F2). No muestra nada sin nivel: un certificado vencido llega como null.
 */
export function CertificationBadge({ level }: { level: CertificationLevel | null | undefined }) {
  const { t } = useTranslation();
  if (!level) return null;
  return <Badge tone={level === 'MOTORIA_CERTIFIED' ? 'success' : 'info'}>{t('certificationLevel.' + level)}</Badge>;
}

export interface PaginationProps {
  page: number;
  size: number;
  total: number;
  onChange: (page: number) => void;
}

/** Paginacion con pagina base 0. */
export function Pagination({ page, size, total, onChange }: PaginationProps) {
  const { t } = useTranslation();
  const pages = Math.max(1, Math.ceil(total / Math.max(1, size)));
  return (
    <nav className="m-pagination" aria-label={t('common.pagination')}>
      <button type="button" className="m-btn m-btn--secondary" disabled={page <= 0} onClick={() => onChange(page - 1)}>
        {t('common.previous')}
      </button>
      <span aria-live="polite">{t('common.pageOf', { page: page + 1, pages })}</span>
      <button
        type="button"
        className="m-btn m-btn--secondary"
        disabled={page + 1 >= pages}
        onClick={() => onChange(page + 1)}
      >
        {t('common.next')}
      </button>
    </nav>
  );
}

export interface StepperStep {
  /** Clave estable del paso (para React y los id). */
  key: string;
  label: string;
  /** Si trae texto, el paso no se puede abrir todavia: queda con aria-disabled y ese texto como razon y tooltip. */
  disabledReason?: string | null;
}

export interface StepperProps {
  steps: StepperStep[];
  current: number;
  /** Con onSelect los pasos son botones (navegacion del asistente); sin el, el indicador es solo de lectura. */
  onSelect?: (index: number) => void;
  /** Nombre accesible del nav; por defecto, common.progress. */
  label?: string;
  /** Mientras se guarda antes de cambiar de paso: los botones quedan ocupados (aria-busy) y no responden. */
  busy?: boolean;
}

/**
 * Indicador unico de pasos del asistente (add-caracteristicas-vehiculo, design D17). nav con aria-label, el paso actual
 * con aria-current="step" y, con onSelect, cada paso es un boton nativo (Tab y Enter). Los pasos sin requisitos quedan
 * enfocables con aria-disabled y la razon leida por aria-describedby y mostrada como tooltip (title). En el celular la
 * lista se desplaza en horizontal y el paso actual se lleva a la vista.
 */
export function Stepper({ steps, current, onSelect, label, busy }: StepperProps) {
  const { t } = useTranslation();
  const baseId = useId();
  const listRef = useRef<HTMLOListElement>(null);

  useEffect(() => {
    const list = listRef.current;
    if (!list) return;
    const active = list.querySelector<HTMLElement>('[aria-current="step"]');
    if (active && typeof active.scrollIntoView === 'function') {
      active.scrollIntoView({ block: 'nearest', inline: 'center' });
    }
  }, [current]);

  return (
    <nav className="m-stepper" aria-label={label ?? t('common.progress')}>
      <ol className="m-stepper__list" ref={listRef}>
        {steps.map((step, index) => {
          const state = index < current ? 'done' : index === current ? 'current' : 'todo';
          const isCurrent = index === current;
          const blocked = Boolean(step.disabledReason);
          const reasonId = baseId + '-' + step.key + '-reason';
          const content = (
            <>
              <span className="m-stepper__index" aria-hidden="true">
                {index + 1}
              </span>
              <span className="m-stepper__label">{step.label}</span>
            </>
          );
          return (
            <li key={step.key} className={'m-stepper__item m-stepper__item--' + state + (blocked ? ' m-stepper__item--blocked' : '')}>
              {onSelect ? (
                <button
                  type="button"
                  className="m-stepper__btn"
                  aria-current={isCurrent ? 'step' : undefined}
                  aria-disabled={blocked || busy ? true : undefined}
                  aria-busy={busy || undefined}
                  aria-describedby={blocked ? reasonId : undefined}
                  title={blocked ? (step.disabledReason ?? undefined) : step.label}
                  onClick={() => {
                    if (blocked || busy || isCurrent) return;
                    onSelect(index);
                  }}
                >
                  {content}
                  {blocked ? (
                    <span className="m-visually-hidden" id={reasonId}>
                      {step.disabledReason}
                    </span>
                  ) : null}
                </button>
              ) : (
                <span className="m-stepper__btn" aria-current={isCurrent ? 'step' : undefined}>
                  {content}
                </span>
              )}
            </li>
          );
        })}
      </ol>
    </nav>
  );
}
