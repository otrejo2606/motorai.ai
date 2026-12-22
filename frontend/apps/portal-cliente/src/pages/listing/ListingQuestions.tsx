import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  ANSWER_MAX_LENGTH,
  QUESTION_MAX_LENGTH,
  useAnswerQuestion,
  useAskQuestion,
  useHideQuestion,
  useListingQuestions,
  useReportQuestion,
  type ListingQuestion,
  type QuestionHoldReason,
} from '@motoria/api';
import { Alert, Badge, Button, Card, ErrorAlert, Loading, TextAreaField, useFormat, useSignIn } from '@motoria/ui';
import { appConfig } from '../../config';
import './listingQuestions.css';

/** «un teléfono y un enlace»: los motivos de la moderación en una frase. */
export function useHoldReasons() {
  const { t, i18n } = useTranslation();
  return (reasons: QuestionHoldReason[]) => {
    const labels = reasons.map((reason) => t('listingQuestions.reason.' + reason));
    if (labels.length === 0) return '';
    try {
      return new Intl.ListFormat(i18n.language, { type: 'conjunction' }).format(labels);
    } catch {
      return labels.join(', ');
    }
  };
}

/**
 * Preguntas públicas de la ficha del anuncio: cualquiera con sesión pregunta, el vendedor responde y ambas quedan
 * visibles para todos. Las que traen teléfonos, correos, enlaces o frases de estafa pasan a revisión del backoffice.
 * El vendedor puede ocultar preguntas ofensivas y cualquiera con sesión puede reportar.
 */
export function ListingQuestions({ listingId, published }: { listingId: string; published: boolean }) {
  const { t } = useTranslation();
  const auth = useAuth();
  const viewer = auth.isAuthenticated ? (auth.user?.profile.sub ?? null) : null;
  const questions = useListingQuestions(listingId, viewer);
  const items = questions.data?.items ?? [];
  const isSeller = items.some((item) => item.canHide);

  return (
    <section id="preguntas" aria-labelledby="preguntas-title" className="m-questions">
      <Card title={<span id="preguntas-title">{t('listingQuestions.title')}</span>}>
        {isSeller ? (
          <p className="m-text-muted">{t('listingQuestions.sellerIntro')}</p>
        ) : published ? (
          <AskForm listingId={listingId} dailyLimit={questions.data?.dailyLimit} />
        ) : null}
        {questions.isLoading ? <Loading /> : null}
        {questions.error ? <ErrorAlert error={questions.error} /> : null}
        {questions.data && items.length === 0 ? <p className="m-text-muted">{t('listingQuestions.empty')}</p> : null}
        {items.length > 0 ? (
          <ol className="m-questions__list">
            {items.map((item) => (
              <QuestionItem key={item.id} listingId={listingId} item={item} signedIn={Boolean(viewer)} />
            ))}
          </ol>
        ) : null}
      </Card>
    </section>
  );
}

function AskForm({ listingId, dailyLimit }: { listingId: string; dailyLimit?: number }) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const ask = useAskQuestion(listingId);
  const holdReasons = useHoldReasons();
  const [text, setText] = useState('');
  const [result, setResult] = useState<ListingQuestion | null>(null);

  if (!auth.isAuthenticated) {
    return (
      <div className="m-questions__ask">
        <p className="m-text-muted">{t('listingQuestions.intro')}</p>
        <Button variant="secondary" onClick={signIn}>
          {t('listingQuestions.signIn')}
        </Button>
      </div>
    );
  }

  const onSubmit = (event: FormEvent) => {
    event.preventDefault();
    const value = text.trim();
    if (value.length < 3) return;
    setResult(null);
    ask.mutate(value, {
      onSuccess: (question) => {
        setResult(question);
        setText('');
      },
    });
  };

  return (
    <form className="m-questions__ask" onSubmit={onSubmit}>
      <p className="m-text-muted">{t('listingQuestions.intro')}</p>
      <TextAreaField
        label={t('listingQuestions.label')}
        placeholder={t('listingQuestions.placeholder')}
        value={text}
        maxLength={QUESTION_MAX_LENGTH}
        minLength={3}
        rows={2}
        required
        hint={dailyLimit ? t('listingQuestions.limit', { count: dailyLimit }) : undefined}
        onChange={(event) => setText(event.target.value)}
      />
      <div>
        <Button type="submit" loading={ask.isPending} disabled={text.trim().length < 3}>
          {t('listingQuestions.send')}
        </Button>
      </div>
      {ask.error ? <ErrorAlert error={ask.error} /> : null}
      {result ? (
        result.status === 'HELD' ? (
          <Alert tone="warning">{t('listingQuestions.held', { reasons: holdReasons(result.holdReasons) })}</Alert>
        ) : (
          <Alert tone="success">{t('listingQuestions.sent')}</Alert>
        )
      ) : null}
    </form>
  );
}

function QuestionItem({ listingId, item, signedIn }: { listingId: string; item: ListingQuestion; signedIn: boolean }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const holdReasons = useHoldReasons();
  const hide = useHideQuestion(listingId);
  const report = useReportQuestion(listingId);
  const [reported, setReported] = useState(false);
  const hidden = item.status === 'HIDDEN';
  const held = item.status === 'HELD';

  return (
    <li className={'m-questions__item' + (hidden ? ' m-questions__item--hidden' : '')}>
      <div className="m-questions__q">
        <p className="m-questions__text">{item.question}</p>
        <p className="m-questions__meta m-text-muted">
          {item.mine ? <Badge tone="neutral">{t('listingQuestions.mine')}</Badge> : null}
          {held ? <Badge tone="warning">{t('listingQuestions.inReview')}</Badge> : null}
          {hidden ? <Badge tone="neutral">{t('listingQuestions.hiddenBadge')}</Badge> : null}
          <span>{t('listingQuestions.askedOn', { date: format.date(item.askedAt) })}</span>
        </p>
        {held && item.holdReasons.length > 0 && item.mine ? (
          <p className="m-text-muted">{t('listingQuestions.held', { reasons: holdReasons(item.holdReasons) })}</p>
        ) : null}
      </div>

      {item.answer ? (
        <div className="m-questions__a">
          <p className="m-questions__label">{t('listingQuestions.sellerAnswer')}</p>
          <p className="m-questions__text">{item.answer}</p>
          <p className="m-questions__meta m-text-muted">
            {item.answerHeld ? <Badge tone="warning">{t('listingQuestions.inReview')}</Badge> : null}
            {item.answeredAt ? <span>{t('listingQuestions.answeredOn', { date: format.date(item.answeredAt) })}</span> : null}
          </p>
          {item.answerHeld ? (
            <p className="m-text-muted">{t('listingQuestions.answerHeld', { reasons: holdReasons(item.answerHoldReasons) })}</p>
          ) : null}
        </div>
      ) : null}

      {item.canAnswer && !hidden ? <AnswerForm listingId={listingId} questionId={item.id} /> : null}

      <div className="m-questions__actions">
        {item.canHide ? (
          <Button
            variant="link"
            loading={hide.isPending}
            onClick={() => hide.mutate({ questionId: item.id, hidden: !hidden })}
          >
            {hidden ? t('listingQuestions.show') : t('listingQuestions.hide')}
          </Button>
        ) : null}
        {signedIn && !item.canHide && !item.mine && !held && !reported ? (
          <Button
            variant="link"
            loading={report.isPending}
            aria-label={t('listingQuestions.reportLabel', { question: item.question })}
            onClick={() => report.mutate({ questionId: item.id }, { onSuccess: () => setReported(true) })}
          >
            {t('listingQuestions.report')}
          </Button>
        ) : null}
        {reported ? <span className="m-text-muted" role="status">{t('listingQuestions.reported')}</span> : null}
      </div>
      {hide.error ? <ErrorAlert error={hide.error} /> : null}
      {report.error ? <ErrorAlert error={report.error} /> : null}
    </li>
  );
}

function AnswerForm({ listingId, questionId }: { listingId: string; questionId: string }) {
  const { t } = useTranslation();
  const answer = useAnswerQuestion(listingId);
  const [text, setText] = useState('');

  const onSubmit = (event: FormEvent) => {
    event.preventDefault();
    const value = text.trim();
    if (!value) return;
    answer.mutate({ questionId, text: value }, { onSuccess: () => setText('') });
  };

  return (
    <form className="m-questions__answer" onSubmit={onSubmit}>
      <TextAreaField
        label={t('listingQuestions.answerLabel')}
        value={text}
        maxLength={ANSWER_MAX_LENGTH}
        rows={2}
        required
        onChange={(event) => setText(event.target.value)}
      />
      <div>
        <Button type="submit" variant="secondary" loading={answer.isPending} disabled={!text.trim()}>
          {t('listingQuestions.answer')}
        </Button>
      </div>
      {answer.error ? <ErrorAlert error={answer.error} /> : null}
    </form>
  );
}
