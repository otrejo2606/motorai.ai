import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import type { IsoDateTime, Page, Uuid } from './types';

// Preguntas publicas de la ficha del anuncio: cualquiera con sesion pregunta, el vendedor responde y ambas quedan
// visibles para todos. La moderacion automatica retiene telefonos, correos, enlaces, invitaciones a otras apps y frases
// de estafa para revision del backoffice.

export const QUESTION_HOLD_REASONS = ['PHONE', 'EMAIL', 'LINK', 'OFF_PLATFORM', 'SCAM'] as const;
export type QuestionHoldReason = (typeof QUESTION_HOLD_REASONS)[number];

export const LISTING_QUESTION_STATUSES = ['PUBLISHED', 'HELD', 'HIDDEN', 'REMOVED'] as const;
export type ListingQuestionStatus = (typeof LISTING_QUESTION_STATUSES)[number];

/** Una pregunta como la ve quien consulta: el estado y los motivos solo para el vendedor y quien pregunto. */
export interface ListingQuestion {
  id: Uuid;
  question: string;
  askedAt: IsoDateTime;
  answer: string | null;
  answeredAt: IsoDateTime | null;
  status: ListingQuestionStatus | null;
  holdReasons: QuestionHoldReason[];
  answerHeld: boolean;
  answerHoldReasons: QuestionHoldReason[];
  mine: boolean;
  canAnswer: boolean;
  canHide: boolean;
}

export interface ListingQuestionsPage {
  items: ListingQuestion[];
  page: number;
  size: number;
  total: number;
  dailyLimit: number;
}

/** Fila de la cola del backoffice: retenida por la moderacion o reportada. */
export interface ListingQuestionReviewItem {
  id: Uuid;
  listingId: Uuid;
  listingTitle: string | null;
  question: string;
  status: ListingQuestionStatus;
  holdReasons: QuestionHoldReason[];
  answer: string | null;
  answerHeld: boolean;
  answerHoldReasons: QuestionHoldReason[];
  reportCount: number;
  lastReportReason: string | null;
  reportedAt: IsoDateTime | null;
  askedAt: IsoDateTime;
  answeredAt: IsoDateTime | null;
}

export const QUESTION_MAX_LENGTH = 500;
export const ANSWER_MAX_LENGTH = 1000;

const keys = {
  listing: (listingId: Uuid) => ['listing-questions', listingId] as const,
  review: (page: number) => ['backoffice', 'listing-questions', page] as const,
};

/** La lista depende de quien consulta (vendedor, autor de una retenida): viewer va en la clave. */
export function useListingQuestions(listingId: Uuid, viewer: string | null, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: [...keys.listing(listingId), viewer, page],
    queryFn: () => client.get<ListingQuestionsPage>('/listings/' + seg(listingId) + '/questions', { page, size: 20 }),
  });
}

function useQuestionMutation<V, R>(listingId: Uuid, run: (variables: V) => Promise<R>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: run,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: keys.listing(listingId) }),
  });
}

export function useAskQuestion(listingId: Uuid) {
  const client = useApiClient();
  return useQuestionMutation(listingId, (text: string) =>
    client.post<ListingQuestion>('/listings/' + seg(listingId) + '/questions', { text }),
  );
}

export function useAnswerQuestion(listingId: Uuid) {
  const client = useApiClient();
  return useQuestionMutation(listingId, ({ questionId, text }: { questionId: Uuid; text: string }) =>
    client.post<ListingQuestion>('/listings/' + seg(listingId) + '/questions/' + seg(questionId) + '/answer', { text }),
  );
}

export function useHideQuestion(listingId: Uuid) {
  const client = useApiClient();
  return useQuestionMutation(listingId, ({ questionId, hidden }: { questionId: Uuid; hidden: boolean }) =>
    client.post<ListingQuestion>(
      '/listings/' + seg(listingId) + '/questions/' + seg(questionId) + (hidden ? '/hide' : '/show'),
    ),
  );
}

export function useReportQuestion(listingId: Uuid) {
  const client = useApiClient();
  return useQuestionMutation(listingId, ({ questionId, reason }: { questionId: Uuid; reason?: string }) =>
    client.post<void>('/listings/' + seg(listingId) + '/questions/' + seg(questionId) + '/report', {
      reason: reason ?? null,
    }),
  );
}

// ---------- Backoffice ----------

export function useQuestionReview(page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: keys.review(page),
    queryFn: () => client.get<Page<ListingQuestionReviewItem>>('/backoffice/listing-questions', { page, size: 20 }),
    placeholderData: (previous) => previous,
  });
}

export function useReviewQuestion() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ questionId, action }: { questionId: Uuid; action: 'approve' | 'remove' | 'removeAnswer' }) =>
      action === 'approve'
        ? client.post<void>('/backoffice/listing-questions/' + seg(questionId) + '/approve')
        : client.post<void>(
            '/backoffice/listing-questions/' + seg(questionId) + '/remove' + (action === 'removeAnswer' ? '?answerOnly=true' : ''),
          ),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['backoffice', 'listing-questions'] }),
  });
}
