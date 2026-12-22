import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { TIVE_CARD_STATUSES, tiveCheckTone, useTiveQueue, type TiveCardStatus } from '@motoria/api';
import {
  Badge,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TiveOutcomeBadge,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';
import { pageFrom, statusFrom } from './params';

/**
 * Bandeja de tarjetas TIVE de DEKRA (add-lectura-tive-dekra): las que subieron los vendedores, de la mas antigua a la
 * mas nueva, con el resultado leido y la peor validacion. La revision se hace con la imagen al lado.
 */
export function TiveCardsPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [searchParams, setSearchParams] = useSearchParams();
  const status = statusFrom<TiveCardStatus>(searchParams, TIVE_CARD_STATUSES, 'PENDING_REVIEW');
  const page = pageFrom(searchParams);
  const queue = useTiveQueue(status, page);
  const statusOptions = useEnumOptions(TIVE_CARD_STATUSES, 'tive.status');
  const items = queue.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('tive.bo.subtitle')}>{t('tive.bo.title')}</PageTitle>
      <SelectField
        label={t('tive.bo.statusFilter')}
        options={statusOptions}
        value={status}
        onChange={(event) => setSearchParams({ status: event.target.value })}
      />
      {queue.isLoading ? <Loading /> : null}
      <ErrorAlert error={queue.error} />
      {queue.data && items.length === 0 ? <EmptyState>{t('tive.bo.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th scope="col">{t('tive.bo.columns.vehicle')}</th>
                <th scope="col">{t('tive.bo.columns.uploaded')}</th>
                <th scope="col">{t('tive.bo.columns.source')}</th>
                <th scope="col">{t('tive.bo.columns.outcome')}</th>
                <th scope="col">{t('tive.bo.columns.checks')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <tr key={item.id}>
                  <td>
                    <Link to={'/tive-cards/' + encodeURIComponent(item.id)}>
                      {[item.brand, item.style, item.modelYear].filter(Boolean).join(' ') || t('tive.bo.unread')}
                    </Link>
                    {item.plate ? <div className="m-field__hint">{item.plate}</div> : null}
                  </td>
                  <td>{format.dateTime(item.uploadedAt)}</td>
                  <td>{t('tive.readSource.' + item.source)}</td>
                  <td>
                    <TiveOutcomeBadge outcome={item.outcome} />
                  </td>
                  <td>
                    <Badge tone={tiveCheckTone(item.worstCheck)}>{t('tive.checkLevel.' + item.worstCheck)}</Badge>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {queue.data && queue.data.total > queue.data.size ? (
        <Pagination
          page={queue.data.page}
          size={queue.data.size}
          total={queue.data.total}
          onChange={(next) => setSearchParams({ status, page: String(next) })}
        />
      ) : null}
    </>
  );
}
