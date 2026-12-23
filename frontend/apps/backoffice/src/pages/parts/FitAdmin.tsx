import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  DRIVE_REQUIREMENTS,
  DRIVETRAINS,
  FIT_BODY_TYPES,
  useAdminKits,
  useBoServiceCatalog,
  useCatalogMakes,
  useCatalogModels,
  useDeleteKit,
  useDeleteWheelSpec,
  useSaveKit,
  useSaveWheelSpec,
  useWheelSpecs,
  type DriveRequirement,
  type KitAdmin,
  type SaveKitRequest,
  type SaveWheelSpecRequest,
  type WheelSpecView,
} from '@motoria/api';
import {
  Badge,
  Button,
  CheckboxField,
  ComboboxField,
  Dialog,
  EmptyState,
  ErrorAlert,
  Loading,
  SelectField,
  TextAreaField,
  TextField,
  useFormat,
} from '@motoria/ui';

// Backoffice de «Accesorios compatibles» (add-accesorios-compatibles): datos de aros por modelo (patrón de pernos,
// centro, offset, tracción y llanta de fábrica) y los kits que arma Motoria. BACKOFFICE arma los kits; solo un
// administrador fija o cambia el descuento (lo asume Motoria de su comisión).

const num = (value: string) => (value.trim() === '' ? null : Number(value));
const text = (value: number | null | undefined) => (value === null || value === undefined ? '' : String(value));

function emptySpec(): SaveWheelSpecRequest {
  return { make: '', model: '', yearFrom: 2010, yearTo: 2026, boltPattern: '', centerBoreMm: null, offsetMin: null, offsetMax: null, drivetrain: null, bodyType: null, tireSize: null };
}

function WheelSpecDialog({ spec, onClose }: { spec: WheelSpecView | null; onClose: () => void }) {
  const { t } = useTranslation();
  const save = useSaveWheelSpec();
  const makes = useCatalogMakes();
  const [draft, setDraft] = useState<SaveWheelSpecRequest>(() => (spec ? { ...spec } : emptySpec()));
  const models = useCatalogModels(draft.make || null);
  const change = (patch: Partial<SaveWheelSpecRequest>) => setDraft((current) => ({ ...current, ...patch }));
  const submit = () => save.mutate({ id: spec?.id, body: draft }, { onSuccess: onClose });
  return (
    <Dialog
      open
      title={spec ? t('parts.fit.admin.edit') : t('parts.fit.admin.newSpec')}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('parts.fit.admin.cancel')}
          </Button>
          <Button loading={save.isPending} disabled={!draft.make || !draft.model || !draft.boltPattern.trim()} onClick={submit}>
            {t('parts.fit.admin.save')}
          </Button>
        </>
      }
    >
      <div className="m-form-grid">
        <ComboboxField
          label={t('parts.fit.admin.make')}
          value={draft.make}
          placeholder={t('combobox.placeholder')}
          options={(makes.data ?? []).map((make) => ({ value: make.code, label: make.name }))}
          onChange={(event) => change({ make: event.target.value, model: '' })}
        />
        <ComboboxField
          label={t('parts.fit.admin.model')}
          value={draft.model}
          placeholder={t('combobox.placeholder')}
          options={(models.data ?? []).map((model) => ({ value: model.code, label: model.name }))}
          disabled={!draft.make}
          disabledHint={t('combobox.makeFirst')}
          onChange={(event) => change({ model: event.target.value })}
        />
        <TextField label={t('parts.fit.admin.yearFrom')} inputMode="numeric" value={text(draft.yearFrom)} onChange={(event) => change({ yearFrom: Number(event.target.value) || 0 })} />
        <TextField label={t('parts.fit.admin.yearTo')} inputMode="numeric" value={text(draft.yearTo)} onChange={(event) => change({ yearTo: Number(event.target.value) || 0 })} />
        <TextField label={t('parts.fit.admin.boltPattern')} hint={t('parts.fit.admin.boltPatternHint')} maxLength={12} value={draft.boltPattern} onChange={(event) => change({ boltPattern: event.target.value })} />
        <TextField label={t('parts.fit.admin.centerBore')} inputMode="decimal" value={text(draft.centerBoreMm)} onChange={(event) => change({ centerBoreMm: num(event.target.value) })} />
        <TextField label={t('parts.fit.admin.offsetMin')} inputMode="numeric" value={text(draft.offsetMin)} onChange={(event) => change({ offsetMin: num(event.target.value) })} />
        <TextField label={t('parts.fit.admin.offsetMax')} inputMode="numeric" value={text(draft.offsetMax)} onChange={(event) => change({ offsetMax: num(event.target.value) })} />
        <SelectField
          label={t('parts.fit.admin.drivetrain')}
          value={draft.drivetrain ?? ''}
          placeholder={t('parts.fit.admin.any')}
          options={DRIVETRAINS.map((value) => ({ value, label: t('specs.drivetrain.' + value) }))}
          onChange={(event) => change({ drivetrain: event.target.value || null })}
        />
        <SelectField
          label={t('parts.fit.admin.bodyType')}
          value={draft.bodyType ?? ''}
          placeholder={t('parts.fit.admin.any')}
          options={FIT_BODY_TYPES.map((value) => ({ value, label: t('specs.bodyType.' + value) }))}
          onChange={(event) => change({ bodyType: event.target.value || null })}
        />
        <TextField label={t('parts.fit.admin.tireSize')} maxLength={12} value={draft.tireSize ?? ''} onChange={(event) => change({ tireSize: event.target.value || null })} />
      </div>
      <ErrorAlert error={save.error} />
    </Dialog>
  );
}

function kitRequestOf(kit: KitAdmin | null): SaveKitRequest {
  return kit
    ? {
        name: kit.name,
        description: kit.description,
        discountPct: kit.discountPct,
        active: kit.active,
        targetDrive: kit.targetDrive,
        targetBodyTypes: kit.targetBodyTypes,
        targetMake: kit.targetMake,
        targetModel: kit.targetModel,
        yearFrom: kit.yearFrom,
        yearTo: kit.yearTo,
        items: kit.items.map((item) => ({ offerId: item.offerId, quantity: item.quantity })),
        sortOrder: kit.sortOrder,
        services: (kit.services ?? []).map((service) => service.serviceId),
      }
    : { name: '', description: null, discountPct: 0, active: true, targetDrive: null, targetBodyTypes: [], targetMake: null, targetModel: null, yearFrom: null, yearTo: null, items: [], sortOrder: 100, services: [] };
}

function KitDialog({ kit, isAdmin, onClose }: { kit: KitAdmin | null; isAdmin: boolean; onClose: () => void }) {
  const { t } = useTranslation();
  const save = useSaveKit();
  const [draft, setDraft] = useState<SaveKitRequest>(() => kitRequestOf(kit));
  const [offerId, setOfferId] = useState('');
  const [quantity, setQuantity] = useState('1');
  const change = (patch: Partial<SaveKitRequest>) => setDraft((current) => ({ ...current, ...patch }));
  const validId = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(offerId.trim());
  return (
    <Dialog
      open
      title={kit ? t('parts.fit.admin.edit') : t('parts.fit.admin.newKit')}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('parts.fit.admin.cancel')}
          </Button>
          <Button loading={save.isPending} disabled={!draft.name.trim() || (draft.items.length === 0 && (draft.services ?? []).length === 0)} onClick={() => save.mutate({ id: kit?.id, body: draft }, { onSuccess: onClose })}>
            {t('parts.fit.admin.save')}
          </Button>
        </>
      }
    >
      <div className="m-form-grid">
        <TextField label={t('parts.fit.admin.name')} maxLength={80} value={draft.name} onChange={(event) => change({ name: event.target.value })} />
        <TextField
          label={t('parts.fit.admin.discountPct')}
          hint={t('parts.fit.admin.discountHint')}
          inputMode="decimal"
          disabled={!isAdmin}
          value={text(draft.discountPct)}
          onChange={(event) => change({ discountPct: Number(event.target.value) || 0 })}
        />
        <SelectField
          label={t('parts.fit.admin.targetDrive')}
          value={draft.targetDrive ?? ''}
          placeholder={t('parts.fit.admin.any')}
          options={DRIVE_REQUIREMENTS.map((value) => ({ value, label: t('parts.fit.drive.' + value) }))}
          onChange={(event) => change({ targetDrive: (event.target.value || null) as DriveRequirement | null })}
        />
        <TextField label={t('parts.fit.admin.targetMake')} hint="MITSUBISHI" maxLength={120} value={draft.targetMake ?? ''} onChange={(event) => change({ targetMake: event.target.value.trim() || null })} />
        <TextField label={t('parts.fit.admin.targetModel')} hint="MITSUBISHI.MONTERO-SPORT" maxLength={160} value={draft.targetModel ?? ''} onChange={(event) => change({ targetModel: event.target.value.trim() || null })} />
        <TextField label={t('parts.fit.admin.yearFrom')} inputMode="numeric" value={text(draft.yearFrom)} onChange={(event) => change({ yearFrom: num(event.target.value) })} />
        <TextField label={t('parts.fit.admin.yearTo')} inputMode="numeric" value={text(draft.yearTo)} onChange={(event) => change({ yearTo: num(event.target.value) })} />
        <TextField label={t('parts.fit.admin.sortOrder')} inputMode="numeric" value={text(draft.sortOrder)} onChange={(event) => change({ sortOrder: Number(event.target.value) || 0 })} />
        <CheckboxField label={t('parts.fit.admin.active')} checked={draft.active} onChange={() => change({ active: !draft.active })} />
      </div>
      <TextAreaField label={t('parts.fit.admin.description')} maxLength={300} rows={2} value={draft.description ?? ''} onChange={(event) => change({ description: event.target.value || null })} />
      <fieldset>
        <legend>{t('parts.fit.admin.targetBodies')}</legend>
        {FIT_BODY_TYPES.map((body) => (
          <CheckboxField
            key={body}
            label={t('specs.bodyType.' + body)}
            checked={draft.targetBodyTypes.includes(body)}
            onChange={() =>
              change({ targetBodyTypes: draft.targetBodyTypes.includes(body) ? draft.targetBodyTypes.filter((item) => item !== body) : [...draft.targetBodyTypes, body] })
            }
          />
        ))}
      </fieldset>
      <fieldset>
        <legend>{t('parts.fit.admin.items')}</legend>
        <ul>
          {draft.items.map((item) => {
            const known = kit?.items.find((one) => one.offerId === item.offerId);
            return (
              <li key={item.offerId}>
                {item.quantity} × {known?.title ?? item.offerId}{' '}
                <Button variant="link" onClick={() => change({ items: draft.items.filter((one) => one.offerId !== item.offerId) })}>
                  {t('parts.fit.admin.remove')}
                </Button>
              </li>
            );
          })}
        </ul>
        <div className="m-actions">
          <TextField label={t('parts.fit.admin.offerId')} maxLength={36} value={offerId} onChange={(event) => setOfferId(event.target.value)} />
          <TextField label={t('parts.fit.admin.quantity')} inputMode="numeric" maxLength={2} value={quantity} onChange={(event) => setQuantity(event.target.value.replace(/\D/g, ''))} />
          <Button
            variant="secondary"
            disabled={!validId || draft.items.length >= 12 || draft.items.some((item) => item.offerId === offerId.trim())}
            onClick={() => {
              change({ items: [...draft.items, { offerId: offerId.trim(), quantity: Math.min(20, Math.max(1, Number(quantity) || 1)) }] });
              setOfferId('');
              setQuantity('1');
            }}
          >
            {t('parts.fit.admin.addItem')}
          </Button>
        </div>
      </fieldset>
      <KitServicesPicker selected={draft.services ?? []} onChange={(services) => change({ services })} />
      <ErrorAlert error={save.error} />
    </Dialog>
  );
}

/** add-servicios-carro: servicios activos de los aliados para armar un pack mixto (máximo 6). */
function KitServicesPicker({ selected, onChange }: { selected: string[]; onChange: (services: string[]) => void }) {
  const { t } = useTranslation();
  const catalog = useBoServiceCatalog();
  const options = (catalog.data ?? []).filter((service) => service.status === 'ACTIVE' && service.mode === 'BOOK');
  return (
    <fieldset>
      <legend>{t('carServices.bo.kitServices')}</legend>
      <p className="m-field__hint">{t('carServices.bo.kitServicesHint')}</p>
      {options.map((service) => (
        <CheckboxField
          key={service.id}
          label={service.title + ' · ' + (service.partner?.name ?? '') + ' (' + t('carServices.category.' + service.category) + ')'}
          checked={selected.includes(service.id)}
          disabled={!selected.includes(service.id) && selected.length >= 6}
          onChange={() => onChange(selected.includes(service.id) ? selected.filter((id) => id !== service.id) : [...selected, service.id])}
        />
      ))}
    </fieldset>
  );
}

export function FitAdmin({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const specs = useWheelSpecs();
  const kits = useAdminKits();
  const removeSpec = useDeleteWheelSpec();
  const removeKit = useDeleteKit();
  const [spec, setSpec] = useState<WheelSpecView | null | undefined>(undefined);
  const [kit, setKit] = useState<KitAdmin | null | undefined>(undefined);
  const confirm = () => window.confirm(t('parts.fit.admin.removeConfirm'));
  return (
    <>
      <section aria-labelledby="fit-kits">
        <h2 id="fit-kits">{t('parts.fit.admin.kits')}</h2>
        <p className="m-text-muted">{t('parts.fit.admin.kitsHint')}</p>
        <Button onClick={() => setKit(null)}>{t('parts.fit.admin.newKit')}</Button>
        <ErrorAlert error={kits.error ?? removeKit.error} />
        {kits.isLoading ? <Loading /> : null}
        {kits.data && kits.data.length === 0 ? <EmptyState>{t('parts.fit.admin.none')}</EmptyState> : null}
        {kits.data && kits.data.length > 0 ? (
          <div className="m-table-wrap">
            <table className="m-table">
              <thead>
                <tr>
                  <th>{t('parts.fit.admin.name')}</th>
                  <th>{t('parts.fit.admin.items')}</th>
                  <th>{t('parts.fit.admin.listTotal')}</th>
                  <th>{t('parts.fit.admin.discountPct')}</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {kits.data.map((item) => (
                  <tr key={item.id}>
                    <td>
                      {item.name}{' '}
                      {item.available && item.active ? <Badge tone="success">{t('parts.fit.admin.available')}</Badge> : <Badge tone="warning">{t('parts.fit.admin.unavailable')}</Badge>}
                    </td>
                    <td>{item.items.map((line) => line.quantity + ' × ' + (line.title ?? line.offerId)).join(', ')}</td>
                    <td>{format.price(item.listTotal)}</td>
                    <td>{item.discountPct} %</td>
                    <td>
                      <Button variant="link" onClick={() => setKit(item)}>
                        {t('parts.fit.admin.edit')}
                      </Button>
                      <Button variant="link" onClick={() => confirm() && removeKit.mutate(item.id)}>
                        {t('parts.fit.admin.remove')}
                      </Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}
      </section>

      <section aria-labelledby="fit-specs">
        <h2 id="fit-specs">{t('parts.fit.admin.specs')}</h2>
        <p className="m-text-muted">{t('parts.fit.admin.specsHint')}</p>
        <Button onClick={() => setSpec(null)}>{t('parts.fit.admin.newSpec')}</Button>
        <ErrorAlert error={specs.error ?? removeSpec.error} />
        {specs.isLoading ? <Loading /> : null}
        {specs.data && specs.data.length === 0 ? <EmptyState>{t('parts.fit.admin.none')}</EmptyState> : null}
        {specs.data && specs.data.length > 0 ? (
          <div className="m-table-wrap">
            <table className="m-table">
              <thead>
                <tr>
                  <th>{t('parts.fit.admin.model')}</th>
                  <th>{t('parts.fit.admin.years')}</th>
                  <th>{t('parts.fit.admin.boltPattern')}</th>
                  <th>{t('parts.fit.admin.centerBore')}</th>
                  <th>{t('parts.fit.admin.drivetrain')}</th>
                  <th>{t('parts.fit.admin.tireSize')}</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {specs.data.map((item) => (
                  <tr key={item.id}>
                    <td>
                      {item.makeName} {item.modelName}
                    </td>
                    <td>
                      {item.yearFrom}–{item.yearTo}
                    </td>
                    <td>{item.boltPattern}</td>
                    <td>{item.centerBoreMm ?? '—'}</td>
                    <td>{item.drivetrain ? t('specs.drivetrain.' + item.drivetrain) : '—'}</td>
                    <td>{item.tireSize ?? '—'}</td>
                    <td>
                      <Button variant="link" onClick={() => setSpec(item)}>
                        {t('parts.fit.admin.edit')}
                      </Button>
                      <Button variant="link" onClick={() => confirm() && removeSpec.mutate(item.id)}>
                        {t('parts.fit.admin.remove')}
                      </Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}
      </section>

      {spec !== undefined ? <WheelSpecDialog spec={spec} onClose={() => setSpec(undefined)} /> : null}
      {kit !== undefined ? <KitDialog kit={kit} isAdmin={isAdmin} onClose={() => setKit(undefined)} /> : null}
    </>
  );
}
