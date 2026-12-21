import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  CLAIM_COMPONENTS,
  canReportClaim,
  claimTone,
  coverageRequestActions,
  coverageStatusTone,
  isClaimDelayed,
  isCovered,
  safePartnerUrl,
  useAcceptCoverageOffer,
  useMyCoverage,
  useReportClaim,
  useRequestClaimReview,
  useWithdrawCoverageRequest,
  validateClaimForm,
  type ClaimCaseView,
  type ClaimComponent,
  type CoverageContract,
  type CoverageRequest,
  type CoverageTimelineEntry,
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
  SelectField,
  TextAreaField,
  TextField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { CoverageRequestDialog } from './CoverageRequestDialog';
import { MyInsuranceQuotesCard } from './MyInsuranceQuotes';
import './coverage.css';

/** «Mis respaldos» (add-respaldo-aliados): cotizaciones de seguro en línea (D14), solicitudes, coberturas y casos de avería. */
export function MyCoveragePage() {
  const { t } = useTranslation();
  usePageMeta({ title: t('coverage.mine.title'), noindex: true });
  const mine = useMyCoverage();
  const data = mine.data;
  const empty = data && data.requests.length === 0 && data.contracts.length === 0 && data.claims.length === 0;
  return (
    <>
      <PageTitle subtitle={t('coverage.mine.intro')}>{t('coverage.mine.title')}</PageTitle>
      <ErrorAlert error={mine.error} />
      {mine.isLoading ? <Loading /> : null}
      {empty ? <EmptyState>{t('coverage.mine.empty')}</EmptyState> : null}
      <MyInsuranceQuotesCard />
      {data && data.contracts.length > 0 ? (
        <Card title={t('coverage.mine.contracts')}>
          <ul className="m-coverage-list">
            {data.contracts.map((contract) => (
              <ContractItem key={contract.id} contract={contract} />
            ))}
          </ul>
        </Card>
      ) : null}
      {data && data.claims.length > 0 ? (
        <Card title={t('coverage.mine.claims')}>
          <ul className="m-coverage-list">
            {data.claims.map((claim) => (
              <ClaimItem key={claim.id} claim={claim} />
            ))}
          </ul>
        </Card>
      ) : null}
      {data && data.requests.length > 0 ? (
        <Card title={t('coverage.mine.requests')}>
          <ul className="m-coverage-list">
            {data.requests.map((request) => (
              <RequestItem key={request.id} request={request} />
            ))}
          </ul>
        </Card>
      ) : null}
    </>
  );
}

function Timeline({ entries, labels }: { entries: CoverageTimelineEntry[]; labels: string }) {
  const { t } = useTranslation();
  const format = useFormat('USD');
  const shown = entries.filter((entry) => entry.kind === 'STATUS' && entry.toStatus);
  if (shown.length === 0) return null;
  return (
    <details>
      <summary>{t('coverage.mine.timeline')}</summary>
      <ol className="m-coverage-timeline">
        {shown.map((entry, index) => (
          <li key={index}>
            {format.dateTime(entry.at)} · {t(labels + '.' + entry.toStatus)}
            {entry.note ? ' · ' + entry.note : ''}
          </li>
        ))}
      </ol>
    </details>
  );
}

function RequestItem({ request }: { request: CoverageRequest }) {
  const { t } = useTranslation();
  const format = useFormat(request.closingCurrency ?? 'USD');
  const accept = useAcceptCoverageOffer();
  const withdraw = useWithdrawCoverageRequest();
  const actions = coverageRequestActions(request);
  const covered = isCovered(request);
  const whatsapp = safePartnerUrl(request.handoff?.whatsappUrl);
  return (
    <li className="m-coverage-item">
      <div className="m-coverage-item__head">
        <strong>
          {request.code} · {t('coverage.product.' + request.product)}
        </strong>
        <Badge tone={coverageStatusTone(request)}>{t('coverage.status.' + request.status)}</Badge>
      </div>
      <p>
        {t('coverage.mine.partner')}: {request.partnerName} · {t('coverage.mine.vehicle')}: {request.vehicle.label}
      </p>
      {request.partnerType === 'INSURANCE_BROKER' ? (
        <p className="m-field__hint">
          {t('coverage.mine.advisor', { broker: request.partnerName })}
          {request.partnerLicense ? ' · ' + t('coverage.mine.license', { license: request.partnerLicense }) : ''}
        </p>
      ) : null}
      {request.requestedPlanMonths !== null ? (
        <p>
          {t('coverage.mine.plan', {
            months: request.requestedPlanMonths,
            price: request.requestedPrice !== null ? format.price(request.requestedPrice, request.requestedCurrency ?? 'USD') : '-',
          })}
        </p>
      ) : null}
      {request.rvScope ? <p>{t('coverage.mine.rvScope', { scope: t('coverage.rvScope.' + request.rvScope) })}</p> : null}
      {request.origin ? (
        <p className="m-field__hint">{t('coverage.mine.origin', { origin: t('coverage.origin.' + request.origin) })}</p>
      ) : null}
      {request.product === 'WARRANTY' && (request.status === 'REQUESTED' || request.status === 'ELIGIBILITY_CHECK') ? (
        <p className="m-field__hint">{t('coverage.mine.quoting')}</p>
      ) : null}
      <p>
        <Badge tone={covered ? 'success' : 'neutral'}>{covered ? t('coverage.mine.covered') : t('coverage.mine.notCovered')}</Badge>
      </p>
      {request.statusNote ? <p>{request.statusNote}</p> : null}
      {request.product === 'FINANCING' ? (
        <p className="m-field__hint">
          <Link to="/credit/applications">{t('coverage.mine.financingNote')}</Link>
        </p>
      ) : null}
      {request.offers.length > 0 ? (
        <>
          <h3>{t('coverage.mine.offers')}</h3>
          <ul>
            {request.offers.map((offer) => {
              const doc = safePartnerUrl(offer.documentUrl);
              return (
                <li key={offer.id}>
                  <strong>{offer.label}</strong> · {t('coverage.mine.offerPrice', { price: format.price(offer.price, offer.currency) })}
                  {offer.deductible !== null
                    ? ' · ' + t('coverage.mine.deductible', { price: format.price(offer.deductible, offer.currency) })
                    : ''}
                  {offer.validUntil ? ' · ' + t('coverage.mine.validUntil', { date: format.date(offer.validUntil) }) : ''}
                  {offer.coverages ? <p>{offer.coverages}</p> : null}
                  {doc ? (
                    <p>
                      <a href={doc} target="_blank" rel="noopener noreferrer">
                        {t('coverage.mine.document')}
                      </a>
                    </p>
                  ) : null}
                  {actions.acceptOffer && offer.status === 'PENDING' ? (
                    <p>
                      <Button
                        loading={accept.isPending}
                        onClick={() => accept.mutate({ requestId: request.id, offerId: offer.id })}
                      >
                        {t('coverage.mine.acceptOffer')}
                      </Button>{' '}
                      <span className="m-field__hint">{t('coverage.mine.acceptNote')}</span>
                    </p>
                  ) : null}
                </li>
              );
            })}
          </ul>
        </>
      ) : null}
      <div className="m-coverage-actions">
        {whatsapp && actions.withdraw ? (
          <a className="m-btn m-btn--secondary" href={whatsapp} target="_blank" rel="noopener noreferrer">
            {t('coverage.mine.continue')}
          </a>
        ) : null}
        {actions.withdraw ? (
          <Button variant="secondary" loading={withdraw.isPending} onClick={() => withdraw.mutate(request.id)}>
            {t('coverage.mine.withdraw')}
          </Button>
        ) : null}
      </div>
      <ErrorAlert error={accept.error ?? withdraw.error} />
      <Timeline entries={request.timeline} labels="coverage.status" />
    </li>
  );
}

function ContractItem({ contract }: { contract: CoverageContract }) {
  const { t } = useTranslation();
  const format = useFormat(contract.currency);
  const [reporting, setReporting] = useState(false);
  const [upgrading, setUpgrading] = useState(false);
  const reportable = canReportClaim(contract);
  return (
    <li className="m-coverage-item">
      <div className="m-coverage-item__head">
        <strong>
          {t('coverage.product.' + contract.product)} · {contract.partnerName}
        </strong>
        <Badge tone={contract.active ? 'success' : 'neutral'}>
          {contract.active ? t('coverage.mine.covered') : t('coverage.mine.notCovered')}
        </Badge>
      </div>
      <p>{contract.vehicleLabel}</p>
      {contract.included ? <p>{t('coverage.mine.included')}</p> : null}
      <p>
        {t('coverage.mine.number', { number: contract.number })} ·{' '}
        {t('coverage.mine.period', { from: format.date(contract.startsAt), to: format.date(contract.endsAt) })}
      </p>
      <p>{t('coverage.mine.claimsChannel', { channel: contract.claimsChannel })}</p>
      {safePartnerUrl(contract.documentUrl) ? (
        <p>
          <a href={safePartnerUrl(contract.documentUrl) ?? undefined} target="_blank" rel="noopener noreferrer">
            {t('coverage.mine.document')}
          </a>
        </p>
      ) : null}
      {contract.product === 'INSURANCE' && contract.status === 'ACTIVE' && (!contract.documentUrl || !contract.datesVerified) ? (
        <p className="m-field__hint">{t('coverage.mine.policyPending')}</p>
      ) : null}
      {contract.components.length > 0 ? (
        <p>
          {t('coverage.mine.components', {
            list: contract.components.map((component) => t('coverage.component.' + component)).join(', '),
          })}
        </p>
      ) : null}
      {contract.waitingDays > 0 || contract.waitingKm > 0 ? (
        <p className="m-field__hint">
          {t('coverage.mine.waiting', { days: contract.waitingDays, km: format.number(contract.waitingKm) })}
        </p>
      ) : null}
      <div className="m-coverage-actions">
        {reportable ? <Button onClick={() => setReporting((value) => !value)}>{t('coverage.mine.reportClaim')}</Button> : null}
        {contract.upgradeOffered && contract.active ? (
          <Button variant="secondary" onClick={() => setUpgrading(true)}>
            {t('coverage.mine.upgradeCta')}
          </Button>
        ) : null}
      </div>
      {contract.upgradeOffered && contract.active ? <p className="m-field__hint">{t('coverage.mine.upgrade')}</p> : null}
      {reporting ? <ClaimForm contract={contract} onDone={() => setReporting(false)} /> : null}
      {upgrading ? (
        <CoverageRequestDialog
          product="WARRANTY"
          target={{ upgradeContractId: contract.id }}
          open
          onClose={() => setUpgrading(false)}
        />
      ) : null}
    </li>
  );
}

function ClaimForm({ contract, onDone }: { contract: CoverageContract; onDone: () => void }) {
  const { t } = useTranslation();
  const report = useReportClaim();
  const components = contract.components.length > 0 ? contract.components : [...CLAIM_COMPONENTS];
  const options = useEnumOptions(components, 'coverage.component');
  const [component, setComponent] = useState<ClaimComponent>(components[0]);
  const [description, setDescription] = useState('');
  const [mileage, setMileage] = useState('');
  const [touched, setTouched] = useState(false);
  const errors = validateClaimForm({ description, mileage });
  const valid = Object.keys(errors).length === 0;
  const created = report.data;

  if (created) {
    return (
      <Alert tone="success" title={t('coverage.claimForm.done', { code: created.code })}>
        {created.coverageWarnings.length > 0 ? (
          <>
            <p>{t('coverage.claimForm.warnings')}</p>
            <ul>
              {created.coverageWarnings.map((warning) => (
                <li key={warning}>{t('coverage.warning.' + warning)}</li>
              ))}
            </ul>
          </>
        ) : null}
        <Button variant="secondary" onClick={onDone}>
          {t('common.close')}
        </Button>
      </Alert>
    );
  }

  return (
    <form
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        setTouched(true);
        if (!valid) return;
        report.mutate({ contractId: contract.id, component, description: description.trim(), mileage: Number(mileage) });
      }}
    >
      <h3>{t('coverage.claimForm.title')}</h3>
      <SelectField
        label={t('coverage.claimForm.component')}
        options={options}
        value={component}
        onChange={(event) => setComponent(event.target.value as ClaimComponent)}
      />
      <TextAreaField
        label={t('coverage.claimForm.description')}
        hint={t('coverage.claimForm.descriptionHint')}
        value={description}
        maxLength={2000}
        required
        onChange={(event) => setDescription(event.target.value)}
        error={touched && errors.description ? t('coverage.claimForm.' + errors.description) : undefined}
      />
      <TextField
        label={t('coverage.claimForm.mileage')}
        inputMode="numeric"
        value={mileage}
        required
        onChange={(event) => setMileage(event.target.value)}
        error={touched && errors.mileage ? t('coverage.claimForm.' + errors.mileage) : undefined}
      />
      <ErrorAlert error={report.error} />
      <Button type="submit" loading={report.isPending}>
        {t('coverage.claimForm.submit')}
      </Button>
    </form>
  );
}

function ClaimItem({ claim }: { claim: ClaimCaseView }) {
  const { t } = useTranslation();
  const format = useFormat('USD');
  const review = useRequestClaimReview();
  const late = isClaimDelayed(claim);
  return (
    <li className={'m-coverage-item' + (late ? ' m-coverage-item--late' : '')}>
      <div className="m-coverage-item__head">
        <strong>
          {claim.code} · {t('coverage.component.' + claim.component)}
        </strong>
        <Badge tone={claimTone(claim.status)}>{t('coverage.claimStatus.' + claim.status)}</Badge>
      </div>
      <p>{claim.description}</p>
      <p className="m-field__hint">
        {t('coverage.mine.number', { number: claim.contractNumber })} · {format.number(claim.mileage)} km
      </p>
      {late ? <Alert tone="warning">{t('coverage.mine.delayed')}</Alert> : null}
      {!late && claim.statusDueAt && claim.status !== 'CLOSED' ? (
        <p className="m-field__hint">{t('coverage.mine.dueAt', { date: format.dateTime(claim.statusDueAt) })}</p>
      ) : null}
      {claim.preexisting ? <p>{t('coverage.mine.preexisting')}</p> : null}
      {claim.coverageWarnings.length > 0 ? (
        <ul>
          {claim.coverageWarnings.map((warning) => (
            <li key={warning}>{t('coverage.warning.' + warning)}</li>
          ))}
        </ul>
      ) : null}
      {claim.decisionNote ? <p>{t('coverage.mine.decision', { note: claim.decisionNote })}</p> : null}
      {claim.decisionClause ? <p>{t('coverage.mine.clause', { clause: claim.decisionClause })}</p> : null}
      {claim.authorizedAmount !== null ? (
        <p>{t('coverage.mine.authorized', { price: format.price(claim.authorizedAmount) })}</p>
      ) : null}
      {claim.reviewRequestedAt ? (
        <p className="m-field__hint">{t('coverage.mine.reviewRequested', { date: format.date(claim.reviewRequestedAt) })}</p>
      ) : null}
      {claim.reviewAvailable ? (
        <p>
          <Button variant="secondary" loading={review.isPending} onClick={() => review.mutate(claim.id)}>
            {t('coverage.mine.review')}
          </Button>{' '}
          <span className="m-field__hint">{t('coverage.mine.reviewHint')}</span>
        </p>
      ) : null}
      <ErrorAlert error={review.error} />
      <Timeline entries={claim.timeline} labels="coverage.claimStatus" />
    </li>
  );
}
