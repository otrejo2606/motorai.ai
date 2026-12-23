import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  DRIVE_REQUIREMENTS,
  FIT_BODY_TYPES,
  PRODUCT_CONDITIONS,
  PROVINCES,
  SPEED_INDEXES,
  TIRE_USAGES,
  readFileBase64,
  useCatalogMakes,
  useCatalogModels,
  useSaveStoreOffer,
  useStoreBrands,
  useStoreCategories,
  useUploadStorePhoto,
  type AttributeDef,
  type DriveRequirement,
  type FitRequest,
  type PartsCategory,
  type PartsOffer,
  type PartsStore,
  type ProductCondition,
  type SaveOfferRequest,
  type TireUsage,
} from '@motoria/api';
import {
  Button,
  CheckboxField,
  ComboboxField,
  Dialog,
  ErrorAlert,
  SelectField,
  TextAreaField,
  TextField,
} from '@motoria/ui';
import { useCategoryName } from './partsUi';

// Formulario de un producto de la tienda: la categoría decide las condiciones permitidas, si se usa la medida de llanta,
// si se instala y las características propias (esquema de la categoría o de su categoría padre).

interface Draft {
  category: string;
  condition: ProductCondition;
  brandId: string;
  line: string;
  sku: string;
  width: string;
  profile: string;
  rim: string;
  loadIndex: string;
  speedIndex: string;
  usage: TireUsage | '';
  dotYear: string;
  attributes: Record<string, string>;
  universal: boolean;
  compat: FitRequest[];
  photos: string[];
  warrantyMonths: string;
  price: string;
  stock: string;
  installAtStore: boolean;
  pickup: boolean;
  shipping: boolean;
  installPrice: string;
  alignmentPrice: string;
  shippingPrice: string;
  province: string;
  canton: string;
  description: string;
  requiredDrive: DriveRequirement | '';
  bodyTypes: string[];
  fitNote: string;
}

const text = (value: number | null | undefined) => (value === null || value === undefined ? '' : String(value));
const num = (value: string) => (value.trim() === '' ? null : Number(value));

function draftOf(offer: PartsOffer | null, store: PartsStore): Draft {
  const size = offer?.tireSize ? /^(\d+)\/(\d+)R(\d+)$/.exec(offer.tireSize) : null;
  return {
    category: offer?.category ?? '',
    condition: offer?.condition ?? 'NEW',
    brandId: offer?.brandId ?? '',
    line: offer?.line ?? '',
    sku: offer?.sku ?? '',
    width: size?.[1] ?? '',
    profile: size?.[2] ?? '',
    rim: size?.[3] ?? '',
    loadIndex: text(offer?.loadIndex),
    speedIndex: offer?.speedIndex ?? '',
    usage: offer?.usage ?? '',
    dotYear: text(offer?.dotYear),
    attributes: { ...(offer?.attributes ?? {}) },
    universal: offer?.universal ?? true,
    compat: (offer?.compat ?? []).map((fit) => ({ make: fit.make, model: fit.model, from: fit.from, to: fit.to })),
    photos: offer?.photos ?? [],
    warrantyMonths: text(offer?.warrantyMonths),
    price: text(offer?.price),
    stock: text(offer?.stock ?? 1),
    installAtStore: offer?.installAtStore ?? false,
    pickup: offer?.pickup ?? true,
    shipping: offer?.shipping ?? false,
    installPrice: text(offer?.installPrice ?? null),
    alignmentPrice: text(offer?.alignmentPrice ?? null),
    shippingPrice: text(offer?.shippingPrice),
    province: offer?.province ?? store.province,
    canton: offer?.canton ?? store.canton,
    description: offer?.description ?? '',
    requiredDrive: offer?.requiredDrive ?? '',
    bodyTypes: offer?.bodyTypes ?? [],
    fitNote: offer?.fitNote ?? '',
  };
}

function requestOf(draft: Draft, tire: boolean): SaveOfferRequest {
  return {
    category: draft.category,
    condition: draft.condition,
    brandId: draft.brandId,
    line: draft.line.trim(),
    sku: draft.sku.trim() || null,
    width: tire ? num(draft.width) : null,
    profile: tire ? num(draft.profile) : null,
    rim: tire ? num(draft.rim) : null,
    loadIndex: tire ? num(draft.loadIndex) : null,
    speedIndex: tire ? draft.speedIndex || null : null,
    usage: tire && draft.usage ? draft.usage : null,
    dotYear: tire ? num(draft.dotYear) : null,
    attributes: Object.fromEntries(Object.entries(draft.attributes).filter(([, value]) => value.trim() !== '')),
    universal: tire ? true : draft.universal,
    compat: tire || draft.universal ? [] : draft.compat,
    photos: draft.photos,
    warrantyMonths: num(draft.warrantyMonths),
    price: Number(draft.price),
    stock: Number(draft.stock),
    installAtStore: draft.installAtStore,
    pickup: draft.pickup,
    shipping: draft.shipping,
    installPrice: draft.installAtStore ? num(draft.installPrice) : null,
    alignmentPrice: draft.installAtStore && tire ? num(draft.alignmentPrice) : null,
    shippingPrice: draft.shipping ? num(draft.shippingPrice) : null,
    province: draft.province,
    canton: draft.canton.trim(),
    description: draft.description.trim() || null,
    requiredDrive: draft.requiredDrive || null,
    bodyTypes: draft.bodyTypes,
    fitNote: draft.fitNote.trim() || null,
  };
}

function FitEditor({ onAdd }: { onAdd: (fit: FitRequest) => void }) {
  const { t } = useTranslation();
  const makes = useCatalogMakes();
  const [make, setMake] = useState('');
  const models = useCatalogModels(make || null);
  const [model, setModel] = useState('');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  return (
    <div className="m-parts-form__row">
      <ComboboxField
        label={t('parts.store.form.make')}
        value={make}
        placeholder={t('combobox.placeholder')}
        options={(makes.data ?? []).map((item) => ({ value: item.code, label: item.name }))}
        onChange={(event) => {
          setMake(event.target.value);
          setModel('');
        }}
      />
      <ComboboxField
        label={t('parts.store.form.model')}
        value={model}
        placeholder={t('combobox.placeholder')}
        options={(models.data ?? []).map((item) => ({ value: item.code, label: item.name }))}
        disabled={!make}
        disabledHint={t('combobox.makeFirst')}
        onChange={(event) => setModel(event.target.value)}
      />
      <TextField label={t('parts.store.form.from')} inputMode="numeric" maxLength={4} value={from} onChange={(event) => setFrom(event.target.value.replace(/\D/g, ''))} />
      <TextField label={t('parts.store.form.to')} inputMode="numeric" maxLength={4} value={to} onChange={(event) => setTo(event.target.value.replace(/\D/g, ''))} />
      <Button
        variant="secondary"
        disabled={!make}
        onClick={() => {
          onAdd({ make, model: model || null, from: from ? Number(from) : null, to: to ? Number(to) : null });
          setModel('');
          setFrom('');
          setTo('');
        }}
      >
        {t('parts.store.form.addFit')}
      </Button>
    </div>
  );
}

function AttributeField({ def, value, onChange }: { def: AttributeDef; value: string; onChange: (value: string) => void }) {
  const { t, i18n } = useTranslation();
  const label = (i18n.language === 'en' ? def.labelEn : def.labelEs) + (def.unit ? ' (' + def.unit + ')' : '');
  if (def.type === 'ENUM') {
    // Atributos del catálogo: con más de 10 opciones, lista con autocompletar; si no, el selector nativo.
    const Field = def.options.length > 10 ? ComboboxField : SelectField;
    return (
      <Field
        label={label}
        required={def.required}
        value={value}
        placeholder={def.options.length > 10 ? t('combobox.placeholder') : '—'}
        options={def.options.map((option) => ({ value: option, label: option }))}
        onChange={(event) => onChange(event.target.value)}
      />
    );
  }
  if (def.type === 'BOOLEAN') {
    return (
      <SelectField
        label={label}
        required={def.required}
        value={value}
        placeholder="—"
        options={[
          { value: 'true', label: t('parts.filters.yes') },
          { value: 'false', label: t('parts.filters.no') },
        ]}
        onChange={(event) => onChange(event.target.value)}
      />
    );
  }
  return (
    <TextField
      label={label}
      required={def.required}
      inputMode={def.type === 'TEXT' ? undefined : 'decimal'}
      maxLength={120}
      value={value}
      onChange={(event) => onChange(event.target.value)}
    />
  );
}

export function StoreProductForm({ offer, store, onClose }: { offer: PartsOffer | null; store: PartsStore; onClose: () => void }) {
  const { t } = useTranslation();
  const categories = useStoreCategories();
  const brands = useStoreBrands();
  const makes = useCatalogMakes();
  const save = useSaveStoreOffer();
  const upload = useUploadStorePhoto();
  const categoryName = useCategoryName();
  const [draft, setDraft] = useState<Draft>(() => draftOf(offer, store));
  const change = (patch: Partial<Draft>) => setDraft((current) => ({ ...current, ...patch }));
  const all = categories.data ?? [];
  const category: PartsCategory | undefined = all.find((item) => item.code === draft.category);
  const parent = category?.parentCode ? all.find((item) => item.code === category.parentCode) : undefined;
  const tire = Boolean(category?.tireSizing || parent?.tireSizing);
  const installable = Boolean(category?.installable || parent?.installable);
  const conditions = (category?.conditions.length ? category.conditions : parent?.conditions ?? PRODUCT_CONDITIONS) as ProductCondition[];
  const schema = category?.attributes.length ? category.attributes : parent?.attributes ?? [];
  const makeName = (code: string) => makes.data?.find((item) => item.code === code)?.name ?? code;

  const addPhoto = async (file: File | undefined) => {
    if (!file) return;
    const contentBase64 = await readFileBase64(file);
    upload.mutate({ fileName: file.name, contentBase64 }, { onSuccess: ({ url }) => change({ photos: [...draft.photos, url].slice(0, 6) }) });
  };

  return (
    <Dialog
      open
      size="wide"
      title={offer ? t('parts.store.editProduct') : t('parts.store.newProduct')}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('parts.store.form.cancel')}
          </Button>
          <Button
            loading={save.isPending}
            disabled={!draft.category || !draft.brandId || !draft.line.trim() || !draft.price}
            onClick={() => save.mutate({ id: offer?.id, body: requestOf(draft, tire) }, { onSuccess: onClose })}
          >
            {t('parts.store.form.save')}
          </Button>
        </>
      }
    >
      <form className="m-parts-form" onSubmit={(event) => event.preventDefault()}>
        <div className="m-parts-form__row">
          <ComboboxField
            label={t('parts.store.form.category')}
            required
            value={draft.category}
            placeholder={t('parts.store.form.selectCategory')}
            options={all
              .filter((item) => item.active)
              .map((item) => ({ value: item.code, label: (item.parentCode ? '— ' : '') + categoryName(item) }))}
            onChange={(event) => change({ category: event.target.value, attributes: {} })}
          />
          <SelectField
            label={t('parts.store.form.condition')}
            required
            value={draft.condition}
            hint={draft.condition === 'REFURBISHED' ? t('parts.store.form.warrantyRequired') : t('parts.conditionHint.' + draft.condition)}
            options={conditions.map((value) => ({ value, label: t('parts.condition.' + value) }))}
            onChange={(event) => change({ condition: event.target.value as ProductCondition })}
          />
          <ComboboxField
            label={t('parts.store.form.brand')}
            required
            value={draft.brandId}
            hint={t('parts.store.form.noBrand')}
            placeholder={t('parts.store.form.selectBrand')}
            options={(brands.data ?? []).map((brand) => ({ value: brand.id, label: brand.name }))}
            onChange={(event) => change({ brandId: event.target.value })}
          />
        </div>
        <div className="m-parts-form__row">
          <TextField label={t('parts.store.form.line')} required maxLength={80} value={draft.line} onChange={(event) => change({ line: event.target.value })} />
          <TextField label={t('parts.store.form.sku')} maxLength={40} value={draft.sku} onChange={(event) => change({ sku: event.target.value })} />
          <TextField
            label={t('parts.store.form.warrantyMonths')}
            inputMode="numeric"
            maxLength={3}
            value={draft.warrantyMonths}
            onChange={(event) => change({ warrantyMonths: event.target.value.replace(/\D/g, '') })}
          />
        </div>
        {tire ? (
          <div className="m-parts-form__row">
            <TextField label={t('parts.store.form.width')} inputMode="numeric" maxLength={3} value={draft.width} onChange={(event) => change({ width: event.target.value.replace(/\D/g, '') })} />
            <TextField label={t('parts.store.form.profile')} inputMode="numeric" maxLength={2} value={draft.profile} onChange={(event) => change({ profile: event.target.value.replace(/\D/g, '') })} />
            <TextField label={t('parts.store.form.rim')} inputMode="numeric" maxLength={2} value={draft.rim} onChange={(event) => change({ rim: event.target.value.replace(/\D/g, '') })} />
            <TextField label={t('parts.store.form.loadIndex')} inputMode="numeric" maxLength={3} value={draft.loadIndex} onChange={(event) => change({ loadIndex: event.target.value.replace(/\D/g, '') })} />
            <ComboboxField
              label={t('parts.store.form.speedIndex')}
              value={draft.speedIndex}
              placeholder={t('combobox.placeholder')}
              options={SPEED_INDEXES.map((value) => ({ value, label: value }))}
              onChange={(event) => change({ speedIndex: event.target.value })}
            />
            <SelectField
              label={t('parts.store.form.usage')}
              value={draft.usage}
              placeholder="—"
              options={TIRE_USAGES.map((value) => ({ value, label: t('parts.usage.' + value) }))}
              onChange={(event) => change({ usage: event.target.value as TireUsage })}
            />
            <TextField label={t('parts.store.form.dotYear')} inputMode="numeric" maxLength={4} value={draft.dotYear} onChange={(event) => change({ dotYear: event.target.value.replace(/\D/g, '') })} />
          </div>
        ) : null}
        {schema.length > 0 ? (
          <fieldset className="m-parts-form__group">
            <legend>{t('parts.store.form.attributes')}</legend>
            <div className="m-parts-form__row">
              {schema.map((def) => (
                <AttributeField
                  key={def.key}
                  def={def}
                  value={draft.attributes[def.key] ?? ''}
                  onChange={(value) => change({ attributes: { ...draft.attributes, [def.key]: value } })}
                />
              ))}
            </div>
          </fieldset>
        ) : null}
        {!tire && draft.category ? (
          <fieldset className="m-parts-form__group">
            <legend>{t('parts.store.form.compat')}</legend>
            <CheckboxField label={t('parts.store.form.universal')} checked={draft.universal} onChange={() => change({ universal: !draft.universal })} />
            {!draft.universal ? (
              <>
                <p className="m-parts__sub">{t('parts.store.form.compatHint')}</p>
                <ul className="m-parts-fits">
                  {draft.compat.map((fit, index) => (
                    <li key={index}>
                      {makeName(fit.make)} {fit.model ? fit.model.split('.').slice(1).join(' ') : ''} {fit.from ?? ''}
                      {fit.to ? '–' + fit.to : ''}{' '}
                      <button type="button" className="m-btn m-btn--link" onClick={() => change({ compat: draft.compat.filter((_, item) => item !== index) })}>
                        {t('parts.admin.categories.remove')}
                      </button>
                    </li>
                  ))}
                </ul>
                <FitEditor onAdd={(fit) => change({ compat: [...draft.compat, fit].slice(0, 40) })} />
              </>
            ) : null}
          </fieldset>
        ) : null}
        {draft.category ? (
          <fieldset className="m-parts-form__group">
            <legend>{t('parts.fit.form.title')}</legend>
            <p className="m-parts__sub">{t('parts.fit.form.hint')}</p>
            <div className="m-parts-form__row">
              <SelectField
                label={t('parts.fit.form.requiredDrive')}
                value={draft.requiredDrive}
                placeholder={t('parts.fit.form.anyDrive')}
                options={DRIVE_REQUIREMENTS.map((value) => ({ value, label: t('parts.fit.drive.' + value) }))}
                onChange={(event) => change({ requiredDrive: event.target.value as DriveRequirement | '' })}
              />
              <TextField
                label={t('parts.fit.form.fitNote')}
                hint={t('parts.fit.form.fitNoteHint')}
                maxLength={120}
                value={draft.fitNote}
                onChange={(event) => change({ fitNote: event.target.value })}
              />
            </div>
            <p className="m-parts__sub">{t('parts.fit.form.bodyTypes')}</p>
            <div className="m-parts-form__row">
              {FIT_BODY_TYPES.map((body) => (
                <CheckboxField
                  key={body}
                  label={t('specs.bodyType.' + body)}
                  checked={draft.bodyTypes.includes(body)}
                  onChange={() =>
                    change({
                      bodyTypes: draft.bodyTypes.includes(body) ? draft.bodyTypes.filter((item) => item !== body) : [...draft.bodyTypes, body],
                    })
                  }
                />
              ))}
            </div>
          </fieldset>
        ) : null}
        <div className="m-parts-form__row">
          <TextField label={t('parts.store.form.price')} required inputMode="numeric" maxLength={9} value={draft.price} onChange={(event) => change({ price: event.target.value.replace(/\D/g, '') })} />
          <TextField label={t('parts.store.form.stock')} required inputMode="numeric" maxLength={5} value={draft.stock} onChange={(event) => change({ stock: event.target.value.replace(/\D/g, '') })} />
          <SelectField
            label={t('parts.store.form.province')}
            value={draft.province}
            options={PROVINCES.map((value) => ({ value, label: t('province.' + value) }))}
            onChange={(event) => change({ province: event.target.value })}
          />
          <TextField label={t('parts.store.form.canton')} maxLength={60} value={draft.canton} onChange={(event) => change({ canton: event.target.value })} />
        </div>
        <div className="m-parts-form__row">
          <CheckboxField label={t('parts.store.form.pickup')} checked={draft.pickup} onChange={() => change({ pickup: !draft.pickup })} />
          <CheckboxField label={t('parts.store.form.shipping')} checked={draft.shipping} onChange={() => change({ shipping: !draft.shipping })} />
          {installable ? (
            <CheckboxField label={t('parts.store.form.installAtStore')} checked={draft.installAtStore} onChange={() => change({ installAtStore: !draft.installAtStore })} />
          ) : null}
        </div>
        <div className="m-parts-form__row">
          {draft.shipping ? (
            <TextField label={t('parts.store.form.shippingPrice')} inputMode="numeric" value={draft.shippingPrice} onChange={(event) => change({ shippingPrice: event.target.value.replace(/\D/g, '') })} />
          ) : null}
          {installable && draft.installAtStore ? (
            <TextField label={t('parts.store.form.installPrice')} inputMode="numeric" value={draft.installPrice} onChange={(event) => change({ installPrice: event.target.value.replace(/\D/g, '') })} />
          ) : null}
          {tire && draft.installAtStore ? (
            <TextField label={t('parts.store.form.alignmentPrice')} inputMode="numeric" value={draft.alignmentPrice} onChange={(event) => change({ alignmentPrice: event.target.value.replace(/\D/g, '') })} />
          ) : null}
        </div>
        <fieldset className="m-parts-form__group">
          <legend>{t('parts.store.form.photos')}</legend>
          <div className="m-parts-photos">
            {draft.photos.map((url) => (
              <figure key={url}>
                <img src={url} alt="" />
                <button type="button" className="m-btn m-btn--link" onClick={() => change({ photos: draft.photos.filter((item) => item !== url) })}>
                  {t('parts.store.form.removePhoto')}
                </button>
              </figure>
            ))}
            {draft.photos.length < 6 ? (
              <label className="m-btn m-btn--secondary">
                {t('parts.store.form.addPhoto')}
                <input type="file" accept="image/png,image/jpeg" hidden onChange={(event) => void addPhoto(event.target.files?.[0])} />
              </label>
            ) : null}
          </div>
          <ErrorAlert error={upload.error} />
        </fieldset>
        <TextAreaField label={t('parts.store.form.description')} maxLength={1000} rows={3} value={draft.description} onChange={(event) => change({ description: event.target.value })} />
        <ErrorAlert error={save.error} />
      </form>
    </Dialog>
  );
}
