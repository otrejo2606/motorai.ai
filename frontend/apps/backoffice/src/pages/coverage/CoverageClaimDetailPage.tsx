import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { claimTone, isClaimDelayed, useBackofficeClaim, useMoveClaim, type ClaimStatus } from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  TextAreaField,
  TextField,
  useFormat,
} from '@motoria/ui';
import { optionalNumber, optionalText } from './shared';
import './coverage.css';

/** Detalle de un caso de averia y su avance por la maquina de estados D4. */
export function CoverageClaimDetailPage() {
  const { id } = useParams();
  const { t } = useTranslation();
  const format = useFormat('USD');
  const detail = useBackofficeClaim(id);
  const move = useMoveClaim(id ?? '');
  const [to, setTo] = useState<ClaimStatus | ''>('');
  const [note, setNote] = useState('');
  const [clause, setClause] = useState('');
  const [amount, setAmount] = useState('');
  const [deductible, setDeductible] = useState('');
  const [workshop, setWorkshop] = useState('');
  const [preexisting, setPreexisting] = useState('');
  if (detail.isLoading) return <Loading />;
  if (!detail.data) return <ErrorAlert error={detail.error} />;
  const data = detail.data;
  const claim = data.claim;
  const late = isClaimDelayed(claim);
  const authorizing = to === 'AUTHORIZED' || to === 'PARTIALLY_AUTHORIZED';

  return (
    <>
      <p>
        <Link to="/coverage/claims">{t('coverage.bo.claimsTitle')}</Link>
      </p>
      <PageTitle subtitle={data.vehicleLabel}>{claim.code}</PageTitle>
      {late ? <Alert tone="warning">{t('coverage.mine.delayed')}</Alert> : null}
      <Card title={t('coverage.claimStatus.' + claim.status)}>
        <p>
          <Badge tone={claimTone(claim.status)}>{t('coverage.claimStatus.' + claim.status)}</Badge>{' '}
          {claim.statusDueAt ? t('coverage.mine.dueAt', { date: format.dateTime(claim.statusDueAt) }) : null}
        </p>
        <p>
          {t('coverage.component.' + claim.component)} · {format.number(claim.mileage)} km · {claim.contractNumber}
        </p>
        <p>{claim.description}</p>
        <p>
          {data.buyer.name ?? ''} · {data.buyer.phone ?? ''} · {data.buyer.email ?? ''}
        </p>
        {data.photoIds.length > 0 ? <p>{t('coverage.bo.photos', { count: data.photoIds.length })}</p> : null}
        {claim.preexisting ? (
          <Alert tone="warning">{t('coverage.bo.preexistingNote', { note: data.preexistingNote ?? '' })}</Alert>
        ) : null}
        {claim.coverageWarnings.length > 0 ? (
          <ul>
            {claim.coverageWarnings.map((warning) => (
              <li key={warning}>{t('coverage.warning.' + warning)}</li>
            ))}
          </ul>
        ) : null}
        {claim.decisionNote ? <p>{t('coverage.mine.decision', { note: claim.decisionNote })}</p> : null}
        {claim.reviewRequestedAt ? <p>{t('coverage.mine.reviewRequested', { date: format.date(claim.reviewRequestedAt) })}</p> : null}
        {claim.timeline.length > 0 ? (
          <ol className="m-coverage-timeline">
            {claim.timeline.map((entry, index) => (
              <li key={index}>
                {format.dateTime(entry.at)} · {entry.kind}
                {entry.toStatus ? ' → ' + t('coverage.claimStatus.' + entry.toStatus) : ''}
                {entry.note ? ' · ' + entry.note : ''}
              </li>
            ))}
          </ol>
        ) : null}
      </Card>
      {data.nextStatuses.length > 0 ? (
        <Card title={t('coverage.bo.moveClaim')}>
          <SelectField
            label={t('coverage.bo.transition')}
            placeholder="—"
            options={data.nextStatuses.map((status) => ({ value: status, label: t('coverage.claimStatus.' + status) }))}
            value={to}
            onChange={(event) => setTo(event.target.value as ClaimStatus)}
          />
          <TextAreaField label={t('coverage.bo.note')} value={note} maxLength={1000} onChange={(event) => setNote(event.target.value)} />
          {to === 'REJECTED' ? (
            <TextField label={t('coverage.bo.clause')} value={clause} maxLength={200} onChange={(event) => setClause(event.target.value)} />
          ) : null}
          {authorizing ? (
            <div className="m-grid">
              <TextField label={t('coverage.bo.authorizedAmount')} inputMode="decimal" value={amount} onChange={(event) => setAmount(event.target.value)} />
              <TextField label={t('coverage.bo.deductible')} inputMode="decimal" value={deductible} onChange={(event) => setDeductible(event.target.value)} />
            </div>
          ) : null}
          {authorizing && claim.preexisting ? (
            <TextAreaField
              label={t('coverage.bo.preexistingAuthorization')}
              value={preexisting}
              maxLength={1000}
              onChange={(event) => setPreexisting(event.target.value)}
            />
          ) : null}
          {to === 'IN_REPAIR' || authorizing ? (
            <TextField label={t('coverage.bo.workshop')} value={workshop} maxLength={160} onChange={(event) => setWorkshop(event.target.value)} />
          ) : null}
          <ErrorAlert error={move.error} />
          <Button
            loading={move.isPending}
            disabled={!to}
            onClick={() => {
              if (!to) return;
              move.mutate(
                {
                  to,
                  note: optionalText(note),
                  clause: optionalText(clause),
                  authorizedAmount: optionalNumber(amount),
                  deductible: optionalNumber(deductible),
                  workshop: optionalText(workshop),
                  preexistingAuthorization: optionalText(preexisting),
                },
                { onSuccess: () => setTo('') },
              );
            }}
          >
            {t('coverage.bo.move')}
          </Button>
        </Card>
      ) : null}
    </>
  );
}
