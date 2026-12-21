import { useTranslation } from 'react-i18next';
import { Link } from 'react-router-dom';
import { useQueries } from '@tanstack/react-query';
import { useApiClient } from '@motoria/api';
import { AdminIcon, PageTitle, useRoles, type AdminNavGroup, type AdminNavItem } from '@motoria/ui';
import { ADMIN_ROLES, oidcSettings } from '../config';
import './dashboard.css';

/**
 * Una bandeja que espera una decision: de donde se lee el total y a que filtro lleva. Las bandejas vienen ordenadas
 * de la mas antigua a la mas nueva, asi que el primer elemento da la antiguedad.
 */
interface QueueSpec {
  /** Ruta del menu (AdminNavItem.to) a la que corresponde. */
  to: string;
  path: string;
  params: Record<string, string>;
  /** Filtro con el que se abre la bandeja desde el inicio. */
  link: string;
  adminOnly?: boolean;
}

const QUEUES: QueueSpec[] = [
  { to: '/listings', path: '/backoffice/listings', params: { status: 'PENDING_REVIEW' }, link: '/listings?status=PENDING_REVIEW' },
  { to: '/inspections', path: '/backoffice/inspections', params: { status: 'IN_REVIEW' }, link: '/inspections?status=IN_REVIEW' },
  { to: '/photo-reviews', path: '/backoffice/photo-reviews', params: {}, link: '/photo-reviews' },
  { to: '/trust-seals', path: '/backoffice/listings/trust-seals/suspended', params: {}, link: '/trust-seals' },
  {
    to: '/identity-verifications',
    path: '/backoffice/identity-verifications',
    params: { status: 'SUBMITTED' },
    link: '/identity-verifications?status=SUBMITTED',
  },
  {
    to: '/registry-reviews',
    path: '/backoffice/registry-reviews',
    params: { status: 'REGISTRY_IN_REVIEW' },
    link: '/registry-reviews?status=REGISTRY_IN_REVIEW',
  },
  {
    to: '/registry-requests',
    path: '/backoffice/registry-requests',
    params: { status: 'PENDING' },
    link: '/registry-requests?status=PENDING',
  },
  { to: '/appointments', path: '/backoffice/appointments', params: { status: 'REQUESTED' }, link: '/appointments?status=REQUESTED' },
  { to: '/transfers', path: '/backoffice/transfers', params: { status: 'REQUESTED' }, link: '/transfers?status=REQUESTED' },
  { to: '/partners', path: '/admin/partners', params: { status: 'PENDING' }, link: '/partners?status=PENDING', adminOnly: true },
  { to: '/notaries', path: '/admin/notaries', params: { status: 'PENDING' }, link: '/notaries?status=PENDING', adminOnly: true },
  {
    to: '/catalog/pending',
    path: '/admin/catalog/pending',
    params: { status: 'PENDING' },
    link: '/catalog/pending',
    adminOnly: true,
  },
];

const DATE_KEYS = ['submittedAt', 'requestedAt', 'suspendedSince', 'createdAt', 'statusChangedAt', 'updatedAt'] as const;

interface QueueState {
  spec: QueueSpec;
  item: AdminNavItem;
  total: number;
  /** Dias desde que espera el mas antiguo; null si la bandeja no trae fecha. */
  oldestDays: number | null;
}

function oldestDays(first: Record<string, unknown> | undefined, now: number): number | null {
  if (!first) return null;
  for (const key of DATE_KEYS) {
    const value = first[key];
    if (typeof value === 'string') {
      const time = Date.parse(value);
      if (!Number.isNaN(time)) return Math.max(0, Math.floor((now - time) / 86_400_000));
    }
  }
  return null;
}

/** Totales pendientes de cada bandeja que el rol puede abrir (una pagina de un elemento por bandeja). */
function useQueues(groups: AdminNavGroup[]): { queues: QueueState[]; loading: boolean } {
  const client = useApiClient();
  const roles = useRoles(oidcSettings.rolesClaim);
  const isAdmin = ADMIN_ROLES.some((role) => roles.includes(role));
  const items = new Map(groups.flatMap((group) => group.items).map((item) => [item.to, item]));
  const specs = QUEUES.filter((spec) => items.has(spec.to) && (!spec.adminOnly || isAdmin));
  const results = useQueries({
    queries: specs.map((spec) => ({
      queryKey: ['backoffice', 'dashboard', spec.path, spec.params],
      queryFn: () =>
        client.get<{ items: Record<string, unknown>[]; total: number }>(spec.path, { ...spec.params, page: 0, size: 1 }),
      staleTime: 30_000,
      retry: false,
    })),
  });
  const now = Date.now();
  const queues: QueueState[] = [];
  specs.forEach((spec, index) => {
    const data = results[index]?.data;
    const item = items.get(spec.to);
    if (!data || !item) return;
    queues.push({ spec, item, total: data.total, oldestDays: data.total > 0 ? oldestDays(data.items[0], now) : null });
  });
  return { queues, loading: results.some((result) => result.isLoading) };
}

/**
 * Inicio del backoffice: primero lo que espera una decision (cuantos y desde cuando, lo mas viejo arriba); despues
 * las secciones que el rol puede abrir, agrupadas como el menu lateral y con su total pendiente.
 */
export function DashboardPage({ groups }: { groups: AdminNavGroup[] }) {
  const { t } = useTranslation();
  const { queues, loading } = useQueues(groups);
  const pending = queues
    .filter((queue) => queue.total > 0)
    .sort((a, b) => (b.oldestDays ?? -1) - (a.oldestDays ?? -1) || b.total - a.total);
  const totals = new Map(queues.map((queue) => [queue.item.to, queue]));

  return (
    <>
      <PageTitle subtitle={t('backoffice.dashboard.subtitle')}>{t('backoffice.dashboard.title')}</PageTitle>
      <section className="m-dash__todo" aria-labelledby="dash-todo" aria-busy={loading}>
        <h2 id="dash-todo" className="m-dash__group-title">
          {t('backoffice.dashboard.todoTitle')}
        </h2>
        {!loading && pending.length === 0 ? (
          <p className="m-dash__clear">{t('backoffice.dashboard.allClear')}</p>
        ) : null}
        {pending.length > 0 ? (
          <ul className="m-dash__todo-list">
            {pending.map((queue) => (
              <li key={queue.spec.to}>
                <Link
                  to={queue.spec.link}
                  className={'m-dash__todo-card' + ((queue.oldestDays ?? 0) >= 3 ? ' m-dash__todo-card--late' : '')}
                >
                  <span className="m-dash__count">{queue.total}</span>
                  <span>
                    <span className="m-dash__label">{queue.item.label}</span>
                    <span className="m-dash__hint">
                      {queue.oldestDays === null
                        ? t('backoffice.dashboard.waiting', { count: queue.total })
                        : queue.oldestDays === 0
                          ? t('backoffice.dashboard.oldestToday')
                          : t('backoffice.dashboard.oldestDays', { count: queue.oldestDays })}
                    </span>
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        ) : null}
      </section>
      {groups
        .filter((group) => group.label)
        .map((group) => (
          <section key={group.id} className={'m-dash__group m-dash__group--' + group.id} aria-labelledby={'dash-' + group.id}>
            <h2 id={'dash-' + group.id} className="m-dash__group-title">
              {group.label}
            </h2>
            <ul className="m-dash__grid">
              {group.items.map((item) => {
                const queue = totals.get(item.to);
                return (
                  <li key={item.to}>
                    <Link to={queue && queue.total > 0 ? queue.spec.link : item.to} className="m-dash__card">
                      <span className="m-dash__icon">
                        <AdminIcon name={item.icon} size={22} />
                      </span>
                      <span>
                        <span className="m-dash__label">
                          {item.label}
                          {queue && queue.total > 0 ? (
                            <span className="m-dash__badge">
                              {t('backoffice.dashboard.pendingBadge', { count: queue.total })}
                            </span>
                          ) : null}
                        </span>
                        {item.hint ? <span className="m-dash__hint">{item.hint}</span> : null}
                      </span>
                    </Link>
                  </li>
                );
              })}
            </ul>
          </section>
        ))}
    </>
  );
}
