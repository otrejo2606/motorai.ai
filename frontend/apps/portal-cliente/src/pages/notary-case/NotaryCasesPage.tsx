import { useMemo } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { CASE_STAGES, isExternalCase, useNotaryCases, type CaseStage, type CaseSummary } from '@motoria/api';
import { EmptyState, ErrorAlert, Loading, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { NotaryShell } from './NotaryShell';
import { Pill, StageBar } from './caseParts';
import { filterCases, type CaseView } from './caseLogic';

/**
 * Bandeja del notario (add-modulo-notarios): expedientes asignados con filtros por etapa y por vencimientos, la agenda de
 * firmas y la vista de honorarios y facturas.
 */
export function NotaryCasesPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [params, setParams] = useSearchParams();
  const view = (params.get('view') as CaseView | null) ?? 'all';
  const stage = (CASE_STAGES as readonly string[]).includes(params.get('stage') ?? '') ? (params.get('stage') as CaseStage) : '';
  const due = params.get('due') === '1';
  const cases = useNotaryCases(stage, due);
  const items = useMemo(() => filterCases(cases.data ?? [], view), [cases.data, view]);

  const set = (key: string, value: string | null) => {
    const next = new URLSearchParams(params);
    if (value) next.set(key, value);
    else next.delete(key);
    setParams(next, { replace: true });
  };

  return (
    <NotaryShell>
      <header className="m-ncase-head">
        <div>
          <h1 className="m-ncase-head__title">{t('notaryCase.list.title.' + view)}</h1>
          <p className="m-ncase-head__sub">{t('notaryCase.list.intro.' + view)}</p>
        </div>
        <div className="m-ncase-head__side">
          <Link to="/notary/cases/new" className="m-btn m-btn--primary">
            {t('notaryCase.external.new')}
          </Link>
        </div>
      </header>
      <div className="m-ncase-filters" role="group" aria-label={t('notaryCase.list.filters')}>
        <button type="button" className={'m-ncase-chip' + (stage === '' ? ' is-active' : '')} aria-pressed={stage === ''} onClick={() => set('stage', null)}>
          {t('notaryCase.list.allStages')}
        </button>
        {CASE_STAGES.map((item) => (
          <button
            key={item}
            type="button"
            className={'m-ncase-chip' + (stage === item ? ' is-active' : '')}
            aria-pressed={stage === item}
            onClick={() => set('stage', item)}
          >
            {t('notaryCase.stage.' + item)}
          </button>
        ))}
        <label className="m-ncase-toggle">
          <input type="checkbox" checked={due} onChange={(event) => set('due', event.target.checked ? '1' : null)} />
          {t('notaryCase.list.due')}
        </label>
      </div>
      {cases.isLoading ? <Loading /> : null}
      <ErrorAlert error={cases.error} />
      {cases.data && items.length === 0 ? <EmptyState>{t('notaryCase.list.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-ncase-card m-ncase-table-wrap">
          <table className="m-ncase-table">
            <thead>
              <tr>
                <th scope="col">{t('notaryCase.list.case')}</th>
                <th scope="col">{t('notaryCase.list.origin')}</th>
                <th scope="col">{t('notaryCase.list.parties')}</th>
                <th scope="col">{t('notaryCase.list.stage')}</th>
                <th scope="col">{t('notaryCase.list.pending')}</th>
                <th scope="col">{t('notaryCase.list.signing')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <CaseRow key={item.id} item={item} dateTime={format.dateTime} />
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
    </NotaryShell>
  );
}

function CaseRow({ item, dateTime }: { item: CaseSummary; dateTime: (value: string | null) => string }) {
  const { t } = useTranslation();
  const external = isExternalCase(item);
  const linked = item.partiesLinked ?? 2;
  return (
    <tr>
      <th scope="row">
        <Link to={'/notary/cases/' + item.id} className="m-ncase-table__link">
          {item.caseNumber ?? t('notaryCase.noNumber')}
        </Link>
        <small>
          {item.title ?? ''}
          {item.plate ? ' · ' + item.plate : ''}
        </small>
      </th>
      <td>
        <Pill tone={external ? 'warn' : 'info'}>{t('notaryCase.origin.' + (external ? 'EXTERNAL' : 'LISTING'))}</Pill>
      </td>
      <td>
        {item.sellerName ?? t('notaryCase.party.SELLER')}
        <small>{item.buyerName ?? t('notaryCase.party.BUYER')}</small>
      </td>
      <td>
        <StageBar stage={item.stage} />
        <small>{t('notaryCase.stage.' + item.stage)}</small>
      </td>
      <td>
        <div className="m-ncase-table__pills">
          {external && linked < 2 && item.status !== 'CANCELLED' ? (
            <Pill tone="warn">{t('notaryCase.list.partiesLinked', { count: linked })}</Pill>
          ) : null}
          {item.stage === 'ACCEPTANCE' ? (
            <Pill tone={item.acceptedCount === 2 ? 'ok' : 'info'}>{t('notaryCase.list.accepted', { count: item.acceptedCount })}</Pill>
          ) : null}
          {item.openChangeRequests > 0 ? <Pill tone="warn">{t('notaryCase.list.changes', { count: item.openChangeRequests })}</Pill> : null}
          {item.documentsToReview > 0 ? <Pill tone="warn">{t('notaryCase.list.documents', { count: item.documentsToReview })}</Pill> : null}
          {item.status === 'DEFECTIVE' ? <Pill tone="bad">{t('transfers.status.DEFECTIVE')}</Pill> : null}
        </div>
      </td>
      <td>{item.scheduledAt ? dateTime(item.scheduledAt) : <span className="m-ncase-muted">—</span>}</td>
    </tr>
  );
}
