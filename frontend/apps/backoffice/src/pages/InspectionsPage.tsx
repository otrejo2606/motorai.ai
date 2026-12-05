import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { INSPECTION_STATUSES, useInspectionTray } from '@motoria/api';
import {
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';
import { pageFrom, statusFrom } from './params';
import { useReasonLabel } from './reasons';

const DEFAULT_STATUS = 'IN_REVIEW';

/** Bandeja de inspecciones del analista (F2 design D9); por defecto las que esperan decision. */
export function InspectionsPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const reasonLabel = useReasonLabel();
  const [searchParams, setSearchParams] = useSearchParams();
  const status = statusFrom(searchParams, INSPECTION_STATUSES, DEFAULT_STATUS);
  const page = pageFrom(searchParams);
  const tray = useInspectionTray(status, page);
  const statusOptions = useEnumOptions(INSPECTION_STATUSES, 'inspectionStatus');
  const items = tray.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('backoffice.inspections.subtitle')}>{t('backoffice.inspections.title')}</PageTitle>
      <SelectField
        label={t('backoffice.statusFilter')}
        options={statusOptions}
        value={status}
        onChange={(event) => setSearchParams({ status: event.target.value })}
      />
      {tray.isLoading ? <Loading /> : null}
      <ErrorAlert error={tray.error} />
      {tray.data && items.length === 0 ? <EmptyState>{t('backoffice.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('backoffice.inspections.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('backoffice.columns.plate')}</th>
                <th scope="col">{t('backoffice.inspections.mode')}</th>
                <th scope="col">{t('backoffice.inspections.proposed')}</th>
                <th scope="col">{t('backoffice.inspections.confidence')}</th>
                <th scope="col">{t('backoffice.columns.reasons')}</th>
                <th scope="col">{t('backoffice.columns.updated')}</th>
                <th scope="col">{t('backoffice.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <tr key={item.id}>
                  <td>{item.plate}</td>
                  <td>{t('inspectionMode.' + item.mode)}</td>
                  <td>{item.proposedLevel ? t('inspectionLevel.' + item.proposedLevel) : ''}</td>
                  <td>{format.percent(item.aiConfidence)}</td>
                  <td>{item.reviewReasons.map(reasonLabel).join(', ')}</td>
                  <td>{format.dateTime(item.updatedAt)}</td>
                  <td>
                    <Link className="m-btn m-btn--secondary" to={'/inspections/' + encodeURIComponent(item.id)}>
                      {t('backoffice.open')}
                    </Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {tray.data && tray.data.total > tray.data.size ? (
        <Pagination
          page={tray.data.page}
          size={tray.data.size}
          total={tray.data.total}
          onChange={(next) => setSearchParams({ status, page: String(next) })}
        />
      ) : null}
    </>
  );
}
