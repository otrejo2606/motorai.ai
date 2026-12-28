import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useQuestionReview, useReviewQuestion, type ListingQuestionReviewItem, type QuestionHoldReason } from '@motoria/api';
import { Badge, Button, EmptyState, ErrorAlert, Loading, PageTitle, Pagination, useFormat } from '@motoria/ui';
import { appConfig } from '../config';
import { pageFrom } from './params';

/**
 * Cola de revision de las preguntas publicas de los anuncios: las que la moderacion automatica retuvo (telefonos,
 * correos, enlaces, otras apps, frases de estafa), las respuestas retenidas y las reportadas por los usuarios.
 * Publicar las deja visibles (y avisa al vendedor o a quien pregunto); eliminar las saca de la ficha.
 */
export function ListingQuestionsReviewPage() {
  const { t } = useTranslation();
  const [searchParams, setSearchParams] = useSearchParams();
  const page = pageFrom(searchParams);
  const queue = useQuestionReview(page);
  const review = useReviewQuestion();
  const items = queue.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('listingQuestions.bo.subtitle')}>{t('listingQuestions.bo.title')}</PageTitle>
      {queue.isLoading ? <Loading /> : null}
      <ErrorAlert error={queue.error} />
      <ErrorAlert error={review.error} />
      {queue.data && items.length === 0 ? <EmptyState>{t('listingQuestions.bo.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th scope="col">{t('listingQuestions.bo.listing')}</th>
                <th scope="col">{t('listingQuestions.bo.question')}</th>
                <th scope="col">{t('listingQuestions.bo.answer')}</th>
                <th scope="col">{t('listingQuestions.bo.why')}</th>
                <th scope="col">
                  <span className="m-visually-hidden">{t('socialVideos.columns.actions')}</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <ReviewRow
                  key={item.id}
                  item={item}
                  busy={review.isPending && review.variables?.questionId === item.id}
                  onAction={(action) => review.mutate({ questionId: item.id, action })}
                />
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
          onChange={(next) => setSearchParams({ page: String(next) })}
        />
      ) : null}
    </>
  );
}

function ReviewRow({
  item,
  busy,
  onAction,
}: {
  item: ListingQuestionReviewItem;
  busy: boolean;
  onAction: (action: 'approve' | 'remove' | 'removeAnswer') => void;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const reasons = (list: QuestionHoldReason[]) => list.map((reason) => t('listingQuestions.reason.' + reason)).join(', ');
  return (
    <tr>
      <td>
        <Link to={'/listings/' + encodeURIComponent(item.listingId)} state={{ from: '/listing-questions' }}>
          {item.listingTitle ?? item.listingId}
        </Link>
        <div className="m-field__hint">{format.dateTime(item.askedAt)}</div>
      </td>
      <td>
        <p style={{ margin: 0, whiteSpace: 'pre-line', overflowWrap: 'anywhere' }}>{item.question}</p>
        <Badge tone={item.status === 'HELD' ? 'warning' : 'neutral'}>{t('listingQuestions.bo.status.' + item.status)}</Badge>
      </td>
      <td>
        {item.answer ? <p style={{ margin: 0, whiteSpace: 'pre-line', overflowWrap: 'anywhere' }}>{item.answer}</p> : '-'}
      </td>
      <td>
        <ul style={{ margin: 0, paddingLeft: 18 }}>
          {item.holdReasons.length > 0 ? <li>{t('listingQuestions.bo.held', { reasons: reasons(item.holdReasons) })}</li> : null}
          {item.answerHeld ? (
            <li>{t('listingQuestions.bo.answerHeld', { reasons: reasons(item.answerHoldReasons) })}</li>
          ) : null}
          {item.reportCount > 0 ? <li>{t('listingQuestions.bo.reports', { count: item.reportCount })}</li> : null}
          {item.lastReportReason ? (
            <li className="m-field__hint">{t('listingQuestions.bo.lastReport', { reason: item.lastReportReason })}</li>
          ) : null}
        </ul>
      </td>
      <td>
        <div className="m-actions">
          <Button variant="primary" loading={busy} onClick={() => onAction('approve')}>
            {t('listingQuestions.bo.approve')}
          </Button>
          {item.answerHeld ? (
            <Button variant="secondary" disabled={busy} onClick={() => onAction('removeAnswer')}>
              {t('listingQuestions.bo.removeAnswer')}
            </Button>
          ) : null}
          <Button variant="danger" disabled={busy} onClick={() => onAction('remove')}>
            {t('listingQuestions.bo.remove')}
          </Button>
        </div>
      </td>
    </tr>
  );
}
