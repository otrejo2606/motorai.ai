import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  COLLECTION_DOCUMENT_KINDS,
  RESTORATION_LEVELS,
  collectionEligible,
  useAddCollectionDocument,
  useListing,
  useMarkCollection,
  useMyHighEnd,
  useRemoveCollectionDocument,
  useUpdateHighEndOptions,
  type CollectionDocumentKind,
  type CollectionMarkRequest,
  type HighEndSeller,
  type RestorationLevel,
} from '@motoria/api';
import {
  Button,
  Card,
  CheckboxField,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  TextAreaField,
  TextField,
} from '@motoria/ui';
import './highEnd.css';

/**
 * Paso opcional del vendedor (add-gama-alta-coleccion): opciones de gama alta («Precio a consultar», «Solo compradores
 * verificados») y la marca de colección con sus datos de originalidad, restauración, historia y documentos.
 * Se muestra en el paso «Venta y citas» del asistente y en /my-listings/:id/gama-alta.
 */
export function SellerHighEndCard({ listingId, modelYear }: { listingId: string; modelYear: number | null }) {
  const { t } = useTranslation();
  const seller = useMyHighEnd(listingId);
  if (seller.isLoading) return <Loading />;
  if (!seller.data) return <ErrorAlert error={seller.error} />;
  return (
    <Card title={t('highEnd.sell.title')}>
      <div className="m-he-seller">
        <p>{t('highEnd.sell.intro')}</p>
        <Options view={seller.data} />
        <CollectionForm view={seller.data} modelYear={modelYear} />
      </div>
    </Card>
  );
}

function Options({ view }: { view: HighEndSeller }) {
  const { t } = useTranslation();
  const update = useUpdateHighEndOptions();
  const [priceOnRequest, setPriceOnRequest] = useState(view.priceOnRequest);
  const [verifiedOnly, setVerifiedOnly] = useState(view.verifiedBuyersOnly);
  const premium = view.highEnd || view.collectionStatus === 'APPROVED';
  return (
    <fieldset className="m-fieldset">
      <legend>{view.highEnd ? t('highEnd.sell.highEnd') : t('highEnd.sell.notHighEnd')}</legend>
      {!premium ? <p className="m-field__hint">{t('highEnd.sell.premiumOnly')}</p> : null}
      <CheckboxField
        label={t('highEnd.sell.priceOnRequest')}
        checked={priceOnRequest}
        onChange={(event) => setPriceOnRequest(event.target.checked)}
      />
      <p className="m-field__hint">{t('highEnd.sell.priceOnRequestHelp')}</p>
      <CheckboxField
        label={t('highEnd.sell.verifiedOnly')}
        checked={verifiedOnly}
        onChange={(event) => setVerifiedOnly(event.target.checked)}
      />
      <p className="m-field__hint">{t('highEnd.sell.verifiedOnlyHelp')}</p>
      <Button
        variant="secondary"
        loading={update.isPending}
        onClick={() => update.mutate({ listingId: view.listingId, priceOnRequest, verifiedBuyersOnly: verifiedOnly })}
      >
        {t('highEnd.sell.saveOptions')}
      </Button>
      {update.isSuccess ? <p role="status">{t('highEnd.sell.saved')}</p> : null}
      <ErrorAlert error={update.error} />
    </fieldset>
  );
}

type Tri = '' | 'yes' | 'no';
const tri = (value: boolean | null | undefined): Tri => (value === true ? 'yes' : value === false ? 'no' : '');
const fromTri = (value: Tri): boolean | null => (value === 'yes' ? true : value === 'no' ? false : null);

interface Draft {
  engineDescription: string;
  engineOriginal: Tri;
  numbersMatching: Tri;
  gearboxDescription: string;
  gearboxOriginal: Tri;
  factoryPaint: Tri;
  paintColor: string;
  restorationLevel: RestorationLevel;
  restorationYear: string;
  conditionSummary: string;
  ownersCount: string;
  ownerStory: string;
}

function draftOf(view: HighEndSeller): Draft {
  const p = view.profile;
  return {
    engineDescription: p?.engineDescription ?? '',
    engineOriginal: tri(p?.engineOriginal),
    numbersMatching: tri(p?.numbersMatching),
    gearboxDescription: p?.gearboxDescription ?? '',
    gearboxOriginal: tri(p?.gearboxOriginal),
    factoryPaint: tri(p?.factoryPaint),
    paintColor: p?.paintColor ?? '',
    restorationLevel: p?.restorationLevel ?? 'ORIGINAL',
    restorationYear: p?.restorationYear ? String(p.restorationYear) : '',
    conditionSummary: p?.conditionSummary ?? '',
    ownersCount: p?.ownersCount ? String(p.ownersCount) : '',
    ownerStory: p?.ownerStory ?? '',
  };
}

export function toCollectionMark(draft: Draft): CollectionMarkRequest {
  const number = (value: string) => (value.trim() ? Number.parseInt(value, 10) || null : null);
  const text = (value: string) => value.trim() || null;
  return {
    collection: true,
    engineDescription: text(draft.engineDescription),
    engineOriginal: fromTri(draft.engineOriginal),
    numbersMatching: fromTri(draft.numbersMatching),
    gearboxDescription: text(draft.gearboxDescription),
    gearboxOriginal: fromTri(draft.gearboxOriginal),
    factoryPaint: fromTri(draft.factoryPaint),
    paintColor: text(draft.paintColor),
    restorationLevel: draft.restorationLevel,
    restorationYear: number(draft.restorationYear),
    conditionSummary: text(draft.conditionSummary),
    ownersCount: number(draft.ownersCount),
    ownerStory: text(draft.ownerStory),
  };
}

function CollectionForm({ view, modelYear }: { view: HighEndSeller; modelYear: number | null }) {
  const { t } = useTranslation();
  const mark = useMarkCollection();
  const [enabled, setEnabled] = useState(view.collectionStatus !== 'NONE');
  const [draft, setDraft] = useState<Draft>(() => draftOf(view));
  useEffect(() => setDraft(draftOf(view)), [view]);
  const eligible = view.collectionEligible || collectionEligible(modelYear, view.collectionMinAgeYears);
  const years = view.collectionMinAgeYears;
  const set = (patch: Partial<Draft>) => setDraft((current) => ({ ...current, ...patch }));
  const triOptions = [
    { value: 'yes', label: t('common.yes') },
    { value: 'no', label: t('common.no') },
  ];
  return (
    <fieldset className="m-fieldset">
      <legend>{t('highEnd.sell.collection')}</legend>
      <CheckboxField
        label={t('highEnd.sell.collection')}
        checked={enabled}
        disabled={!eligible && !enabled}
        onChange={(event) => {
          setEnabled(event.target.checked);
          if (!event.target.checked && view.collectionStatus !== 'NONE') {
            mark.mutate({ listingId: view.listingId, body: { collection: false } });
          }
        }}
      />
      <p className="m-field__hint">{eligible ? t('highEnd.sell.collectionHelp', { years }) : t('highEnd.sell.collectionTooRecent', { years })}</p>
      {view.collectionStatus !== 'NONE' ? (
        <p className="m-he-seller__status" role="status">
          {t('highEnd.sell.status.' + view.collectionStatus, { note: view.collectionNote ?? '' })}
        </p>
      ) : null}
      {enabled && eligible ? (
        <>
          <div className="m-he-seller__grid">
            <TextField
              label={t('highEnd.sell.engineDescription')}
              value={draft.engineDescription}
              maxLength={120}
              onChange={(event) => set({ engineDescription: event.target.value })}
            />
            <SelectField
              label={t('highEnd.sell.engineOriginal')}
              placeholder={t('common.select')}
              options={triOptions}
              value={draft.engineOriginal}
              onChange={(event) => set({ engineOriginal: event.target.value as Tri })}
            />
            <SelectField
              label={t('highEnd.sell.numbersMatching')}
              placeholder={t('common.select')}
              options={triOptions}
              value={draft.numbersMatching}
              onChange={(event) => set({ numbersMatching: event.target.value as Tri })}
            />
            <TextField
              label={t('highEnd.sell.gearboxDescription')}
              value={draft.gearboxDescription}
              maxLength={120}
              onChange={(event) => set({ gearboxDescription: event.target.value })}
            />
            <SelectField
              label={t('highEnd.sell.gearboxOriginal')}
              placeholder={t('common.select')}
              options={triOptions}
              value={draft.gearboxOriginal}
              onChange={(event) => set({ gearboxOriginal: event.target.value as Tri })}
            />
            <SelectField
              label={t('highEnd.sell.factoryPaint')}
              placeholder={t('common.select')}
              options={triOptions}
              value={draft.factoryPaint}
              onChange={(event) => set({ factoryPaint: event.target.value as Tri })}
            />
            <TextField
              label={t('highEnd.sell.paintColor')}
              value={draft.paintColor}
              maxLength={60}
              onChange={(event) => set({ paintColor: event.target.value })}
            />
            <SelectField
              label={t('highEnd.sell.restorationLevel')}
              options={RESTORATION_LEVELS.map((level) => ({ value: level, label: t('highEnd.restoration.' + level) }))}
              value={draft.restorationLevel}
              onChange={(event) => set({ restorationLevel: event.target.value as RestorationLevel })}
            />
            <TextField
              label={t('highEnd.sell.restorationYear')}
              inputMode="numeric"
              value={draft.restorationYear}
              maxLength={4}
              onChange={(event) => set({ restorationYear: event.target.value.replace(/\D/g, '') })}
            />
            <TextField
              label={t('highEnd.sell.ownersCount')}
              inputMode="numeric"
              value={draft.ownersCount}
              maxLength={2}
              onChange={(event) => set({ ownersCount: event.target.value.replace(/\D/g, '') })}
            />
          </div>
          <TextAreaField
            label={t('highEnd.sell.conditionSummary')}
            value={draft.conditionSummary}
            maxLength={500}
            rows={2}
            onChange={(event) => set({ conditionSummary: event.target.value })}
          />
          <TextAreaField
            label={t('highEnd.sell.ownerStory')}
            value={draft.ownerStory}
            maxLength={4000}
            rows={4}
            onChange={(event) => set({ ownerStory: event.target.value })}
          />
          <Button
            variant="secondary"
            loading={mark.isPending}
            onClick={() => mark.mutate({ listingId: view.listingId, body: toCollectionMark(draft) })}
          >
            {t('highEnd.sell.saveCollection')}
          </Button>
          {mark.isSuccess ? <p role="status">{t('highEnd.sell.saved')}</p> : null}
          <ErrorAlert error={mark.error} />
          {view.collectionStatus !== 'NONE' ? <Documents view={view} /> : null}
          <p className="m-field__hint">{t('highEnd.sell.legalPending')}</p>
        </>
      ) : null}
    </fieldset>
  );
}

function Documents({ view }: { view: HighEndSeller }) {
  const { t } = useTranslation();
  const add = useAddCollectionDocument();
  const remove = useRemoveCollectionDocument();
  const [kind, setKind] = useState<CollectionDocumentKind>('RESTORATION_INVOICES');
  const [title, setTitle] = useState('');
  return (
    <div>
      <h3>{t('highEnd.sell.documents')}</h3>
      <p className="m-field__hint">{t('highEnd.sell.documentsHelp')}</p>
      <ul className="m-he-seller__docs">
        {view.documents.map((document) => (
          <li key={document.id}>
            <span>
              {document.title} · {t('highEnd.detail.documentStatus.' + document.status)}
            </span>
            <Button
              variant="link"
              aria-label={t('highEnd.sell.removeDocument', { title: document.title })}
              onClick={() => remove.mutate({ listingId: view.listingId, documentId: document.id })}
            >
              ×
            </Button>
          </li>
        ))}
      </ul>
      <div className="m-he-seller__grid">
        <SelectField
          label={t('highEnd.sell.documentKind')}
          options={COLLECTION_DOCUMENT_KINDS.map((item) => ({ value: item, label: t('highEnd.documentKind.' + item) }))}
          value={kind}
          onChange={(event) => setKind(event.target.value as CollectionDocumentKind)}
        />
        <TextField
          label={t('highEnd.sell.documentTitle')}
          value={title}
          maxLength={160}
          placeholder={t('highEnd.documentKind.' + kind)}
          onChange={(event) => setTitle(event.target.value)}
        />
      </div>
      <Button
        variant="secondary"
        loading={add.isPending}
        onClick={() =>
          add.mutate(
            { listingId: view.listingId, kind, title: title.trim() || t('highEnd.documentKind.' + kind) },
            { onSuccess: () => setTitle('') },
          )
        }
      >
        {t('highEnd.sell.addDocument')}
      </Button>
      <ErrorAlert error={add.error ?? remove.error} />
    </div>
  );
}

/** /my-listings/:id/gama-alta: las mismas opciones fuera del asistente. */
export function SellerHighEndPage() {
  const { t } = useTranslation();
  const { id = '' } = useParams();
  const listing = useListing(id);
  if (listing.isLoading) return <Loading />;
  if (!listing.data) return <ErrorAlert error={listing.error} />;
  const name = listing.data.title || [listing.data.brand, listing.data.model, listing.data.modelYear].filter(Boolean).join(' ');
  return (
    <>
      <p>
        <Link to={'/listings/' + encodeURIComponent(id)}>← {name}</Link>
      </p>
      <PageTitle>{t('highEnd.sell.title')}</PageTitle>
      <SellerHighEndCard listingId={id} modelYear={listing.data.modelYear} />
    </>
  );
}
