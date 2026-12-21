import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { DEFAULT_PAGE_SIZE } from './hooks';
import type { IsoDateTime, Page, Uuid } from './types';

// Canal oficial de WhatsApp (add-whatsapp-asistente): conversaciones con el asistente y con operadores, ventana de
// atencion de 24 h (fuera de ella solo plantillas aprobadas) y simulador para la demo sin Meta.

export const WHATSAPP_CONVERSATION_STATES = ['BOT', 'HUMAN', 'CLOSED'] as const;
export type WhatsAppConversationState = (typeof WHATSAPP_CONVERSATION_STATES)[number];

/** Filtros de la bandeja; '' son todas. */
export const WHATSAPP_FILTERS = ['', 'UNASSIGNED', 'HUMAN', 'BOT', 'WINDOW_OPEN', 'CLOSED'] as const;
export type WhatsAppFilter = (typeof WHATSAPP_FILTERS)[number];

export type WhatsAppDirection = 'IN' | 'OUT';
export type WhatsAppMessageType = 'TEXT' | 'TEMPLATE' | 'INTERACTIVE' | 'OTHER';
export type WhatsAppAuthor = 'CUSTOMER' | 'BOT' | 'OPERATOR' | 'SYSTEM';
export type WhatsAppMessageStatus = 'RECEIVED' | 'QUEUED' | 'SENT' | 'DELIVERED' | 'READ' | 'FAILED';
export type WhatsAppLinkKind = 'VERIFICATION_ORDER' | 'PARTNER_REQUEST' | 'CLAIM' | 'LISTING';

export interface WhatsAppConversationSummary {
  id: Uuid;
  phoneMasked: string;
  profileName: string | null;
  linkedUser: boolean;
  state: WhatsAppConversationState;
  assignedTo: string | null;
  assignedToMe: boolean;
  lastInboundAt: IsoDateTime | null;
  windowOpen: boolean;
  windowClosesAt: IsoDateTime | null;
  lastMessagePreview: string | null;
  lastMessageDirection: WhatsAppDirection | null;
}

export interface WhatsAppMessage {
  id: Uuid;
  direction: WhatsAppDirection;
  type: WhatsAppMessageType;
  author: WhatsAppAuthor;
  body: string | null;
  templateName: string | null;
  status: WhatsAppMessageStatus;
  errorCode: string | null;
  operator: string | null;
  sentAt: IsoDateTime;
  statusAt: IsoDateTime;
}

export interface WhatsAppLink {
  kind: WhatsAppLinkKind;
  refId: Uuid;
  code: string;
}

export interface WhatsAppConversation {
  id: Uuid;
  phone: string;
  profileName: string | null;
  userId: Uuid | null;
  state: WhatsAppConversationState;
  assignedTo: string | null;
  assignedToMe: boolean;
  handoffReason: string | null;
  handoffAt: IsoDateTime | null;
  lastInboundAt: IsoDateTime | null;
  windowOpen: boolean;
  windowClosesAt: IsoDateTime | null;
  optIn: boolean;
  botFlow: string | null;
  links: WhatsAppLink[];
  messages: WhatsAppMessage[];
}

export interface WhatsAppTemplate {
  key: string;
  name: string;
  language: string;
  parameters: number;
  category: string;
}

export interface WhatsAppChannelStatus {
  gateway: string;
  configured: boolean;
  simulator: boolean;
  webhookReady: boolean;
  notificationsEnabled: boolean;
  waitingForPerson: number;
  withOperator: number;
  templates: WhatsAppTemplate[];
}

export const whatsappKeys = {
  status: () => ['backoffice', 'whatsapp', 'status'] as const,
  list: (filter: string, page: number) => ['backoffice', 'whatsapp', 'conversations', filter, page] as const,
  conversation: (id: Uuid) => ['backoffice', 'whatsapp', 'conversation', id] as const,
};

/** Maximo de una respuesta de texto (limite de WhatsApp). */
export const WHATSAPP_MAX_TEXT = 4096;

/** Ruta del backoffice del objeto enlazado a la conversacion. */
export function whatsappLinkPath(link: Pick<WhatsAppLink, 'kind' | 'refId'>): string {
  const id = encodeURIComponent(link.refId);
  switch (link.kind) {
    case 'VERIFICATION_ORDER':
      return '/verifications/' + id;
    case 'PARTNER_REQUEST':
      return '/coverage/requests/' + id;
    case 'CLAIM':
      return '/coverage/claims/' + id;
    case 'LISTING':
      return '/listings/' + id;
  }
}

/** Por que el operador no puede escribir texto libre ahora; null si puede. Mismas reglas que el backend. */
export type WhatsAppReplyBlock = 'closed' | 'windowClosed' | 'otherOperator' | null;

export function whatsappReplyBlock(
  conversation: Pick<WhatsAppConversation, 'state' | 'windowOpen' | 'assignedTo' | 'assignedToMe'>,
): WhatsAppReplyBlock {
  if (conversation.state === 'CLOSED') return 'closed';
  if (conversation.assignedTo && !conversation.assignedToMe) return 'otherOperator';
  if (!conversation.windowOpen) return 'windowClosed';
  return null;
}

/** Acciones de la conversacion segun su estado (las mismas reglas que el backend). */
export function whatsappActions(
  conversation: Pick<WhatsAppConversation, 'state' | 'windowOpen' | 'assignedToMe'>,
) {
  return {
    takeOver: conversation.state === 'BOT' || (conversation.state === 'HUMAN' && !conversation.assignedToMe),
    returnToBot: conversation.state === 'HUMAN',
    close: conversation.state !== 'CLOSED',
    reopenTemplate: conversation.state !== 'CLOSED' && !conversation.windowOpen,
  };
}

/** Tiempo que le queda a la ventana de 24 h, en horas y minutos; null si esta cerrada. */
export function windowRemaining(
  closesAt: IsoDateTime | null | undefined,
  now: number = Date.now(),
): { hours: number; minutes: number } | null {
  if (!closesAt) return null;
  const end = Date.parse(closesAt);
  if (Number.isNaN(end) || end <= now) return null;
  const totalMinutes = Math.floor((end - now) / 60_000);
  return { hours: Math.floor(totalMinutes / 60), minutes: totalMinutes % 60 };
}

/** Telefono del simulador: 8 digitos locales o con codigo de pais (8 a 15 digitos). */
export function isSimulatorPhone(value: string): boolean {
  const digits = value.replace(/\D/g, '');
  return digits.length >= 8 && digits.length <= 15;
}

export function useWhatsAppStatus() {
  const client = useApiClient();
  return useQuery({
    queryKey: whatsappKeys.status(),
    queryFn: () => client.get<WhatsAppChannelStatus>('/backoffice/whatsapp/status'),
    refetchInterval: 30_000,
  });
}

export function useWhatsAppConversations(filter: WhatsAppFilter, page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: whatsappKeys.list(filter, page),
    queryFn: () =>
      client.get<Page<WhatsAppConversationSummary>>('/backoffice/whatsapp/conversations', {
        filter: filter || undefined,
        page,
        size: DEFAULT_PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
    refetchInterval: 15_000,
  });
}

export function useWhatsAppConversation(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: whatsappKeys.conversation(id ?? ''),
    queryFn: () => client.get<WhatsAppConversation>('/backoffice/whatsapp/conversations/' + seg(id ?? '')),
    enabled: Boolean(id),
    refetchInterval: 10_000,
  });
}

export type WhatsAppAction =
  | { kind: 'takeOver' }
  | { kind: 'returnToBot' }
  | { kind: 'close' }
  | { kind: 'reopenTemplate' }
  | { kind: 'reply'; text: string };

const ACTION_PATHS: Record<Exclude<WhatsAppAction['kind'], 'reply'>, string> = {
  takeOver: '/take-over',
  returnToBot: '/return-to-bot',
  close: '/close',
  reopenTemplate: '/reopen-template',
};

export function useWhatsAppAction(id: Uuid) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (action: WhatsAppAction) => {
      const base = '/backoffice/whatsapp/conversations/' + seg(id);
      return action.kind === 'reply'
        ? client.post<WhatsAppConversation>(base + '/messages', { text: action.text })
        : client.post<WhatsAppConversation>(base + ACTION_PATHS[action.kind]);
    },
    onSuccess: (conversation) => {
      queryClient.setQueryData(whatsappKeys.conversation(conversation.id), conversation);
      void queryClient.invalidateQueries({ queryKey: ['backoffice', 'whatsapp', 'conversations'] });
      void queryClient.invalidateQueries({ queryKey: whatsappKeys.status() });
    },
  });
}

/** Simulador (solo con el gateway stub): un mensaje como si lo escribiera un cliente desde ese telefono. */
export function useWhatsAppSimulator() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: { phone: string; name?: string; text: string }) =>
      client.post<WhatsAppConversation>('/backoffice/whatsapp/simulator/messages', input),
    onSuccess: (conversation) => {
      queryClient.setQueryData(whatsappKeys.conversation(conversation.id), conversation);
      void queryClient.invalidateQueries({ queryKey: ['backoffice', 'whatsapp'] });
    },
  });
}
