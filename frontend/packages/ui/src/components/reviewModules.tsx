import { useTranslation } from 'react-i18next';
import type { ReviewModule, ReviewModuleItem, ReviewSource } from '@motoria/api';
import { useFormat } from '../format';
import { useTrustSealCodeLabel } from './trustSeal';

// Modulos con fecha, fuente y estado (add-sello-trust-verified D8). El color nunca va solo: cada modulo lleva su
// estado escrito y un icono; verde solo para una revision completa sin observaciones, ambar para observaciones, rojo
// para alertas criticas y gris para pendiente.

function ToneIcon({ tone }: { tone: ReviewModule['tone'] }) {
  const common = { width: 16, height: 16, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', strokeWidth: 2.5, 'aria-hidden': true } as const;
  switch (tone) {
    case 'complete':
      return (
        <svg {...common}>
          <path d="M5 12l5 5 9-10" />
        </svg>
      );
    case 'observation':
      return (
        <svg {...common}>
          <circle cx="12" cy="12" r="9" />
          <path d="M12 7v6M12 16.5v.5" />
        </svg>
      );
    case 'critical':
      return (
        <svg {...common}>
          <path d="M12 3l10 18H2z" />
          <path d="M12 10v5M12 18v.5" />
        </svg>
      );
    default:
      return (
        <svg {...common}>
          <circle cx="12" cy="12" r="9" />
          <path d="M12 7v5l3 2" />
        </svg>
      );
  }
}

function useItemLabel() {
  const { t, i18n } = useTranslation();
  const codeLabel = useTrustSealCodeLabel();
  return (item: ReviewModuleItem): string => {
    if (item.panel && item.damageType) {
      const severity = item.severity ? ' · ' + t('damageSeverity.' + item.severity) : '';
      return t('reviewModules.damage', { panel: t('panel.' + item.panel), type: t('damageType.' + item.damageType) }) + severity;
    }
    if (item.checklistCode) {
      const label = item.checklistKey && i18n.exists(item.checklistKey) ? t(item.checklistKey) : item.checklistCode;
      return label + (item.text ? ' · ' + item.text : '');
    }
    if (item.suspensionReason) return t('trustSeal.suspension.' + item.suspensionReason);
    if (item.obdCode) return t('reviewModules.obd', { code: item.obdCode }) + (item.text ? ': ' + item.text : '');
    if (item.code) return codeLabel(item.code);
    return item.text ?? '';
  };
}

function sourcesText(t: (key: string) => string, sources: ReviewSource[], sourceName?: string | null): string {
  const names = sources.map((source) => t('reviewModules.source.' + source));
  const joined = names.length > 1 ? names.slice(0, -1).join(', ') + ' + ' + names[names.length - 1] : names.join('');
  return sourceName ? joined + ' (' + sourceName + ')' : joined;
}

/** Un modulo del informe o de la ficha. */
export function ReviewModuleCard({ module }: { module: ReviewModule }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const itemLabel = useItemLabel();
  const toneText = t('reviewModules.tone.' + module.tone);
  return (
    <li className={'m-review-module m-review-module--' + module.tone}>
      <div className="m-review-module__head">
        <h4 className="m-review-module__name">{t('reviewModules.module.' + module.key)}</h4>
        <span className={'m-review-chip m-review-chip--' + module.tone}>
          <ToneIcon tone={module.tone} />
          {toneText}
        </span>
      </div>
      <p className="m-review-module__meta">
        {module.expired && module.date
          ? t('reviewModules.expired', { date: format.date(module.date), until: format.date(module.validUntil ?? null) })
          : module.date
            ? t('reviewModules.date', { date: format.date(module.date) }) +
              (module.validUntil ? ' · ' + t('reviewModules.validUntil', { date: format.date(module.validUntil) }) : '')
            : null}
        {module.date ? <br /> : null}
        {t('reviewModules.sourceLine', { sources: sourcesText(t, module.sources, module.sourceName) })}
      </p>
      {module.tone === 'pending' || (module.pendingReason && module.items.length === 0) ? (
        <p className="m-review-module__pending">{t('reviewModules.pending.' + (module.pendingReason ?? 'missing'))}</p>
      ) : module.items.length === 0 && !module.summary ? (
        <p className="m-review-module__none">{t('reviewModules.noFindings')}</p>
      ) : null}
      {module.items.length > 0 ? (
        <ul className="m-review-module__items">
          {module.items.map((item, index) => (
            <li key={index} className={'m-review-item m-review-item--' + item.tone}>
              <span className="m-review-item__tone">{t('reviewModules.itemTone.' + item.tone)}:</span> {itemLabel(item)}
              {item.source ? <span className="m-review-item__by"> · {t('reviewModules.by.' + item.source)}</span> : null}
              {item.date ? <span className="m-review-item__by"> · {t('reviewModules.itemDate', { date: format.date(item.date) })}</span> : null}
              {item.photoUrl ? (
                <>
                  {' · '}
                  <a href={item.photoUrl} target="_blank" rel="noopener noreferrer">
                    {t('reviewModules.photo')}
                  </a>
                </>
              ) : null}
            </li>
          ))}
        </ul>
      ) : null}
      {module.summary ? (
        <div className="m-review-module__summary">
          <strong>{t('reviewModules.summary')}</strong>
          <p>{module.summary}</p>
        </div>
      ) : null}
    </li>
  );
}

/** Lista de modulos con la leyenda de colores escrita. */
export function ReviewModules({ modules, title }: { modules: ReviewModule[]; title?: string | null }) {
  const { t } = useTranslation();
  return (
    <section className="m-review-modules" aria-label={title ?? t('reviewModules.title')}>
      {title !== null ? <h3 className="m-review-modules__title">{title ?? t('reviewModules.title')}</h3> : null}
      <ul className="m-review-modules__list">
        {modules.map((module) => (
          <ReviewModuleCard key={module.key} module={module} />
        ))}
      </ul>
      <p className="m-review-modules__legend">{t('reviewModules.legend')}</p>
    </section>
  );
}
