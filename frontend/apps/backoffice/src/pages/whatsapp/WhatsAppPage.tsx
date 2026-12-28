import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  WHATSAPP_FILTERS,
  WHATSAPP_MAX_TEXT,
  isSimulatorPhone,
  useWhatsAppAction,
  useWhatsAppConversation,
  useWhatsAppConversations,
  useWhatsAppSimulator,
  useWhatsAppStatus,
  whatsappActions,
  whatsappLinkPath,
  whatsappReplyBlock,
  windowRemaining,
  type WhatsAppChannelStatus,
  type WhatsAppConversation,
  type WhatsAppFilter,
  type WhatsAppMessage,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TextAreaField,
  TextField,
  useFormat,
} from '@motoria/ui';
import { pageFrom } from '../params';
import './whatsapp.css';

// Canal oficial de WhatsApp (add-whatsapp-asistente): bandeja de conversaciones, detalle con la linea de tiempo,
// respuesta del operador (solo dentro de la ventana de 24 h) y simulador cuando no hay conexion con Meta.

function filterFrom(params: URLSearchParams): WhatsAppFilter {
  const requested = params.get('filter') ?? '';
  return (WHATSAPP_FILTERS as readonly string[]).includes(requested) ? (requested as WhatsAppFilter) : '';
}

export function WhatsAppPage() {
  const { t } = useTranslation();
  const { id } = useParams();
  const [searchParams, setSearchParams] = useSearchParams();
  const filter = filterFrom(searchParams);
  const page = pageFrom(searchParams);
  const status = useWhatsAppStatus();
  const list = useWhatsAppConversations(filter, page);
  const items = list.data?.items ?? [];
  const query = searchParams.toString();

  return (
    <>
      <PageTitle subtitle={t('whatsapp.intro')}>{t('whatsapp.title')}</PageTitle>
      {status.data ? <ChannelBanner status={status.data} /> : null}
      <div className="m-wa-layout">
        <section aria-label={t('whatsapp.title')}>
          <SelectField
            label={t('whatsapp.filter.label')}
            placeholder={t('whatsapp.filter.all')}
            options={WHATSAPP_FILTERS.filter(Boolean).map((value) => ({ value, label: t('whatsapp.filter.' + value) }))}
            value={filter}
            onChange={(event) => setSearchParams(event.target.value ? { filter: event.target.value } : {})}
          />
          <ErrorAlert error={list.error} />
          {list.isLoading ? <Loading /> : null}
          {!list.isLoading && items.length === 0 ? <EmptyState>{t('whatsapp.empty')}</EmptyState> : null}
          <ul className="m-wa-list">
            {items.map((item) => (
              <li key={item.id}>
                <Link
                  to={'/whatsapp/' + encodeURIComponent(item.id) + (query ? '?' + query : '')}
                  aria-current={item.id === id ? 'page' : undefined}
                >
                  <strong>{item.profileName ?? t('whatsapp.noName')}</strong> · {item.phoneMasked}
                  <br />
                  <Badge tone={item.state === 'HUMAN' ? (item.assignedTo ? 'info' : 'warning') : 'neutral'}>
                    {t('whatsapp.state.' + item.state)}
                  </Badge>{' '}
                  {item.state === 'HUMAN' && !item.assignedTo ? <Badge tone="warning">{t('whatsapp.unassigned')}</Badge> : null}{' '}
                  {item.windowOpen ? <Badge tone="success">{t('whatsapp.filter.WINDOW_OPEN')}</Badge> : null}
                  {item.lastMessagePreview ? <div className="m-wa-list__meta">{item.lastMessagePreview}</div> : null}
                </Link>
              </li>
            ))}
          </ul>
          {list.data && list.data.total > list.data.size ? (
            <Pagination
              page={page}
              size={list.data.size}
              total={list.data.total}
              onChange={(next) => setSearchParams({ ...(filter ? { filter } : {}), page: String(next) })}
            />
          ) : null}
          {status.data?.simulator ? <SimulatorPanel /> : null}
        </section>
        <section>{id ? <ConversationDetail id={id} /> : <EmptyState>{t('whatsapp.select')}</EmptyState>}</section>
      </div>
    </>
  );
}

function ChannelBanner({ status }: { status: WhatsAppChannelStatus }) {
  const { t } = useTranslation();
  return (
    <>
      {status.simulator ? <Alert tone="info">{t('whatsapp.channel.simulator')}</Alert> : null}
      {!status.simulator && !status.configured ? <Alert tone="error">{t('whatsapp.channel.notConfigured')}</Alert> : null}
      {!status.simulator && status.configured ? <Alert tone="success">{t('whatsapp.channel.cloud')}</Alert> : null}
      {!status.simulator && !status.webhookReady ? <Alert tone="warning">{t('whatsapp.channel.webhookMissing')}</Alert> : null}
      <p className="m-wa-meta">
        {t('whatsapp.channel.waiting', { count: status.waitingForPerson })} ·{' '}
        {t('whatsapp.channel.withOperator', { count: status.withOperator })} ·{' '}
        {t(status.notificationsEnabled ? 'whatsapp.channel.notificationsOn' : 'whatsapp.channel.notificationsOff')}
      </p>
      <details>
        <summary>{t('whatsapp.channel.templates')}</summary>
        <p className="m-wa-meta">{t('whatsapp.channel.templatesHint')}</p>
        <ul>
          {status.templates.map((template) => (
            <li key={template.key}>
              {t('whatsapp.channel.templateLine', {
                name: template.name,
                parameters: template.parameters,
                category: template.category,
              })}
            </li>
          ))}
        </ul>
      </details>
    </>
  );
}

function ConversationDetail({ id }: { id: string }) {
  const { t } = useTranslation();
  const format = useFormat('USD');
  const detail = useWhatsAppConversation(id);
  const action = useWhatsAppAction(id);
  const [text, setText] = useState('');
  const bottom = useRef<HTMLLIElement>(null);
  const count = detail.data?.messages.length ?? 0;

  useEffect(() => {
    bottom.current?.scrollIntoView?.({ block: 'nearest' });
  }, [count]);

  if (detail.isLoading) return <Loading />;
  if (!detail.data) return <ErrorAlert error={detail.error} />;
  const conversation = detail.data;
  const actions = whatsappActions(conversation);
  const block = whatsappReplyBlock(conversation);
  const remaining = windowRemaining(conversation.windowClosesAt);

  const send = (event: FormEvent) => {
    event.preventDefault();
    const value = text.trim();
    if (!value || block) return;
    action.mutate({ kind: 'reply', text: value }, { onSuccess: () => setText('') });
  };

  return (
    <Card title={(conversation.profileName ?? t('whatsapp.noName')) + ' · ' + conversation.phone}>
      <p>
        <Badge tone={conversation.state === 'HUMAN' ? 'info' : 'neutral'}>{t('whatsapp.state.' + conversation.state)}</Badge>{' '}
        {remaining ? (
          <Badge tone="success">{t('whatsapp.windowOpen', remaining)}</Badge>
        ) : (
          <Badge tone="warning">{t('whatsapp.windowClosed')}</Badge>
        )}{' '}
        <Badge tone={conversation.optIn ? 'success' : 'neutral'}>{t(conversation.optIn ? 'whatsapp.optIn' : 'whatsapp.optOut')}</Badge>{' '}
        {conversation.userId ? <Badge tone="info">{t('whatsapp.linkedUser')}</Badge> : null}
      </p>
      <p className="m-wa-meta">
        {conversation.assignedToMe
          ? t('whatsapp.assignedToMe')
          : conversation.assignedTo
            ? t('whatsapp.assignedTo', { name: conversation.assignedTo })
            : t('whatsapp.unassigned')}
        {conversation.lastInboundAt ? ' · ' + t('whatsapp.lastInbound', { date: format.dateTime(conversation.lastInboundAt) }) : null}
        {conversation.handoffReason && conversation.state === 'HUMAN' ? (
          <>
            <br />
            {t('whatsapp.handoff', { reason: conversation.handoffReason })}
          </>
        ) : null}
        {conversation.botFlow ? (
          <>
            <br />
            {t('whatsapp.botFlow', { flow: conversation.botFlow })}
          </>
        ) : null}
      </p>
      {conversation.links.length > 0 ? (
        <p>
          <strong>{t('whatsapp.related')}:</strong>{' '}
          {conversation.links.map((link, index) => (
            <span key={link.kind + link.refId}>
              {index > 0 ? ' · ' : ''}
              <Link to={whatsappLinkPath(link)}>
                {t('whatsapp.linkKind.' + link.kind)} {link.code}
              </Link>
            </span>
          ))}
        </p>
      ) : null}
      <div className="m-wa-actions">
        {actions.takeOver ? (
          <Button variant="secondary" loading={action.isPending} onClick={() => action.mutate({ kind: 'takeOver' })}>
            {t('whatsapp.actions.takeOver')}
          </Button>
        ) : null}
        {actions.returnToBot ? (
          <Button variant="secondary" loading={action.isPending} onClick={() => action.mutate({ kind: 'returnToBot' })}>
            {t('whatsapp.actions.returnToBot')}
          </Button>
        ) : null}
        {actions.reopenTemplate ? (
          <Button variant="secondary" loading={action.isPending} onClick={() => action.mutate({ kind: 'reopenTemplate' })}>
            {t('whatsapp.actions.reopenTemplate')}
          </Button>
        ) : null}
        {actions.close ? (
          <Button variant="danger" loading={action.isPending} onClick={() => action.mutate({ kind: 'close' })}>
            {t('whatsapp.actions.close')}
          </Button>
        ) : null}
      </div>
      <ErrorAlert error={action.error} />
      <h3>{t('whatsapp.timeline')}</h3>
      <ol className="m-wa-timeline">
        {conversation.messages.map((message) => (
          <MessageBubble key={message.id} message={message} />
        ))}
        <li ref={bottom} aria-hidden="true" />
      </ol>
      <form onSubmit={send}>
        {block ? <Alert tone="warning">{t('whatsapp.reply.blocked.' + block)}</Alert> : null}
        <TextAreaField
          label={t('whatsapp.reply.label')}
          placeholder={t('whatsapp.reply.placeholder')}
          value={text}
          maxLength={WHATSAPP_MAX_TEXT}
          disabled={Boolean(block)}
          hint={t('whatsapp.reply.count', { count: text.length, max: WHATSAPP_MAX_TEXT })}
          onChange={(event) => setText(event.target.value)}
          rows={3}
        />
        <Button type="submit" disabled={Boolean(block) || !text.trim()} loading={action.isPending}>
          {t('whatsapp.reply.send')}
        </Button>
      </form>
    </Card>
  );
}

function MessageBubble({ message }: { message: WhatsAppMessage }) {
  const { t } = useTranslation();
  const format = useFormat('USD');
  return (
    <li className={'m-wa-bubble' + (message.direction === 'OUT' ? ' m-wa-bubble--out' : '')}>
      <div className="m-wa-bubble__head">
        {t('whatsapp.author.' + message.author)}
        {message.operator && message.author === 'OPERATOR' ? ' (' + message.operator + ')' : ''} ·{' '}
        {format.dateTime(message.sentAt)}
        {message.direction === 'OUT' ? ' · ' + t('whatsapp.messageStatus.' + message.status) : ''}
      </div>
      {message.type === 'TEMPLATE' ? <em>{t('whatsapp.template', { name: message.templateName })}: </em> : null}
      {message.body ?? <em>{t('whatsapp.noText')}</em>}
      {message.status === 'FAILED' ? (
        <div className="m-wa-bubble__head">{t('whatsapp.failed', { code: message.errorCode ?? '-' })}</div>
      ) : null}
    </li>
  );
}

function SimulatorPanel() {
  const { t } = useTranslation();
  const simulate = useWhatsAppSimulator();
  const [phone, setPhone] = useState('8888-7777');
  const [name, setName] = useState('');
  const [text, setText] = useState('');
  const [submitted, setSubmitted] = useState(false);
  const phoneError = submitted && !isSimulatorPhone(phone) ? t('whatsapp.simulator.invalidPhone') : undefined;

  const send = (event: FormEvent) => {
    event.preventDefault();
    setSubmitted(true);
    if (!isSimulatorPhone(phone) || !text.trim()) return;
    simulate.mutate(
      { phone, name: name.trim() || undefined, text: text.trim() },
      { onSuccess: () => setText('') },
    );
  };

  return (
    <Card title={t('whatsapp.simulator.title')}>
      <p className="m-wa-meta">{t('whatsapp.simulator.intro')}</p>
      <form onSubmit={send}>
        <TextField
          label={t('whatsapp.simulator.phone')}
          hint={t('whatsapp.simulator.phoneHint')}
          value={phone}
          error={phoneError}
          inputMode="tel"
          onChange={(event) => setPhone(event.target.value)}
        />
        <TextField label={t('whatsapp.simulator.name')} value={name} maxLength={120} onChange={(event) => setName(event.target.value)} />
        <TextAreaField
          label={t('whatsapp.simulator.text')}
          hint={t('whatsapp.simulator.suggestions')}
          value={text}
          maxLength={WHATSAPP_MAX_TEXT}
          rows={2}
          onChange={(event) => setText(event.target.value)}
        />
        <ErrorAlert error={simulate.error} />
        <Button type="submit" loading={simulate.isPending} disabled={!text.trim()}>
          {t('whatsapp.simulator.send')}
        </Button>
        {simulate.data ? <SimulatorResult conversation={simulate.data} /> : null}
      </form>
    </Card>
  );
}

function SimulatorResult({ conversation }: { conversation: WhatsAppConversation }) {
  const { t } = useTranslation();
  return (
    <p className="m-wa-meta">
      <Link to={'/whatsapp/' + encodeURIComponent(conversation.id)}>
        {(conversation.profileName ?? t('whatsapp.noName')) + ' · ' + conversation.phone}
      </Link>
    </p>
  );
}
