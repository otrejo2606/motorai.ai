import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  useReferenceRates,
  useSaveReferenceRate,
  useSaveTransferTariff,
  useTransferTariffs,
  type ReferenceRate,
  type TransferTariff,
  type TransferTariffBracket,
} from '@motoria/api';
import { Badge, Button, Card, ErrorAlert, Loading, TextAreaField, TextField, useFormat } from '@motoria/ui';

// add-comparador-credito: tasas de referencia (fase variable) y tarifa del traspaso que usa el comparador.

function number(text: string): number | null {
  const trimmed = text.trim().replace(/\s/g, '').replace(',', '.');
  if (trimmed === '') return null;
  const value = Number(trimmed);
  return Number.isFinite(value) ? value : Number.NaN;
}

function ReferenceRow({ rate, canEdit }: { rate: ReferenceRate; canEdit: boolean }) {
  const { t } = useTranslation();
  const save = useSaveReferenceRate();
  const [value, setValue] = useState(String(rate.rate));
  const [asOf, setAsOf] = useState(rate.asOf);
  const [source, setSource] = useState(rate.source ?? '');
  const parsed = number(value);
  const invalid = parsed === null || Number.isNaN(parsed) || parsed < 0 || parsed > 60 || asOf === '';
  return (
    <tr>
      <th scope="row">{t('creditCompare.reference.' + rate.code)}</th>
      <td>
        <TextField label={t('creditCompare.backoffice.rate')} inputMode="decimal" value={value} disabled={!canEdit} error={invalid && value !== '' ? t('creditCompare.backoffice.invalid') : undefined} onChange={(event) => setValue(event.target.value)} />
      </td>
      <td>
        <TextField label={t('creditCompare.backoffice.asOf')} type="date" value={asOf} disabled={!canEdit} onChange={(event) => setAsOf(event.target.value)} />
      </td>
      <td>
        <TextField label={t('creditCompare.backoffice.source')} maxLength={200} value={source} disabled={!canEdit} onChange={(event) => setSource(event.target.value)} />
      </td>
      <td>
        {canEdit ? (
          <Button
            variant="secondary"
            loading={save.isPending}
            disabled={invalid}
            onClick={() => save.mutate({ code: rate.code, body: { rate: parsed ?? 0, asOf, source: source.trim() || null } })}
          >
            {t('creditCompare.backoffice.save')}
          </Button>
        ) : null}
        {save.isSuccess ? <span className="m-text-muted"> {t('creditCompare.backoffice.saved')}</span> : null}
        <ErrorAlert error={save.error} />
      </td>
    </tr>
  );
}

function ReferenceRatesCard({ canEdit }: { canEdit: boolean }) {
  const { t } = useTranslation();
  const rates = useReferenceRates();
  return (
    <Card title={t('creditCompare.backoffice.referencesTitle')}>
      <p className="m-text-muted">{t('creditCompare.backoffice.referencesHint')}</p>
      {rates.isLoading ? <Loading /> : null}
      <ErrorAlert error={rates.error} />
      {rates.data ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th scope="col">{t('creditCompare.backoffice.code')}</th>
                <th scope="col">{t('creditCompare.backoffice.rate')}</th>
                <th scope="col">{t('creditCompare.backoffice.asOf')}</th>
                <th scope="col">{t('creditCompare.backoffice.source')}</th>
                <th scope="col">
                  <span className="m-visually-hidden">{t('creditCompare.backoffice.save')}</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {rates.data.map((rate) => (
                <ReferenceRow key={rate.code + rate.updatedAt} rate={rate} canEdit={canEdit} />
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
    </Card>
  );
}

interface BracketDraft {
  upTo: string;
  pct: string;
}

function TariffForm({ base, onDone }: { base: TransferTariff | null; onDone: () => void }) {
  const { t } = useTranslation();
  const save = useSaveTransferTariff();
  const [validFrom, setValidFrom] = useState(new Date().toISOString().slice(0, 10));
  const [source, setSource] = useState(base?.source ?? '');
  const [brackets, setBrackets] = useState<BracketDraft[]>(
    (base?.brackets ?? [{ upTo: null, pct: 1 }]).map((b) => ({ upTo: b.upTo === null ? '' : String(b.upTo), pct: String(b.pct) })),
  );
  const [minFee, setMinFee] = useState(String(base?.minFee ?? 0));
  const [vatPct, setVatPct] = useState(String(base?.vatPct ?? 13));
  const [taxPct, setTaxPct] = useState(String(base?.transferTaxPct ?? 2.5));
  const [registryPct, setRegistryPct] = useState(String(base?.registryPct ?? 0));
  const [registryFixed, setRegistryFixed] = useState(String(base?.registryFixed ?? 0));
  const [stampsFixed, setStampsFixed] = useState(String(base?.stampsFixed ?? 0));
  const [notes, setNotes] = useState(base?.notes ?? '');
  const [invalid, setInvalid] = useState(false);

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const parsed: TransferTariffBracket[] = brackets.map((b, index) => ({
      upTo: index === brackets.length - 1 ? null : number(b.upTo),
      pct: number(b.pct) ?? Number.NaN,
    }));
    const values = [minFee, vatPct, taxPct, registryPct, registryFixed, stampsFixed].map(number);
    const bad =
      source.trim() === '' ||
      validFrom === '' ||
      values.some((value) => value === null || Number.isNaN(value) || value < 0) ||
      parsed.some((b, index) => Number.isNaN(b.pct) || (index < parsed.length - 1 && (b.upTo === null || Number.isNaN(b.upTo))));
    setInvalid(bad);
    if (bad) return;
    save.mutate(
      {
        validFrom,
        source: source.trim(),
        brackets: parsed,
        minFee: values[0] ?? 0,
        vatPct: values[1] ?? 0,
        transferTaxPct: values[2] ?? 0,
        registryPct: values[3],
        registryFixed: values[4],
        stampsFixed: values[5],
        notes: notes.trim() || null,
      },
      { onSuccess: onDone },
    );
  };

  const setBracket = (index: number, patch: Partial<BracketDraft>) =>
    setBrackets((list) => list.map((b, i) => (i === index ? { ...b, ...patch } : b)));

  return (
    <form className="m-form" noValidate onSubmit={submit}>
      <div className="m-form-grid">
        <TextField label={t('creditCompare.backoffice.validFrom')} type="date" required value={validFrom} onChange={(event) => setValidFrom(event.target.value)} />
        <TextField label={t('creditCompare.backoffice.source')} required maxLength={500} value={source} onChange={(event) => setSource(event.target.value)} />
      </div>
      <fieldset className="m-fieldset">
        <legend>{t('creditCompare.backoffice.brackets')}</legend>
        {brackets.map((bracket, index) => {
          const last = index === brackets.length - 1;
          return (
            <div key={index} className="m-form-grid">
              {last ? (
                <p className="m-text-muted">{t('creditCompare.backoffice.lastBracket')}</p>
              ) : (
                <TextField label={t('creditCompare.backoffice.upTo')} inputMode="numeric" value={bracket.upTo} onChange={(event) => setBracket(index, { upTo: event.target.value })} />
              )}
              <TextField label={t('creditCompare.backoffice.pct')} inputMode="decimal" value={bracket.pct} onChange={(event) => setBracket(index, { pct: event.target.value })} />
              {brackets.length > 1 ? (
                <Button variant="secondary" onClick={() => setBrackets((list) => list.filter((_, i) => i !== index))}>
                  {t('creditCompare.backoffice.removeBracket')}
                </Button>
              ) : null}
            </div>
          );
        })}
        <Button variant="secondary" onClick={() => setBrackets((list) => [{ upTo: '', pct: '' }, ...list])}>
          {t('creditCompare.backoffice.addBracket')}
        </Button>
      </fieldset>
      <div className="m-form-grid">
        <TextField label={t('creditCompare.backoffice.minFee')} inputMode="numeric" value={minFee} onChange={(event) => setMinFee(event.target.value)} />
        <TextField label={t('creditCompare.backoffice.vatPct')} inputMode="decimal" value={vatPct} onChange={(event) => setVatPct(event.target.value)} />
        <TextField label={t('creditCompare.backoffice.transferTaxPct')} inputMode="decimal" value={taxPct} onChange={(event) => setTaxPct(event.target.value)} />
        <TextField label={t('creditCompare.backoffice.registryPct')} inputMode="decimal" value={registryPct} onChange={(event) => setRegistryPct(event.target.value)} />
        <TextField label={t('creditCompare.backoffice.registryFixed')} inputMode="numeric" value={registryFixed} onChange={(event) => setRegistryFixed(event.target.value)} />
        <TextField label={t('creditCompare.backoffice.stampsFixed')} inputMode="numeric" value={stampsFixed} onChange={(event) => setStampsFixed(event.target.value)} />
      </div>
      <TextAreaField label={t('creditCompare.backoffice.notes')} rows={2} maxLength={1000} value={notes} onChange={(event) => setNotes(event.target.value)} />
      {invalid ? <p className="m-field__error">{t('creditCompare.backoffice.invalid')}</p> : null}
      <ErrorAlert error={save.error} />
      <div className="m-actions">
        <Button type="submit" loading={save.isPending}>
          {t('creditCompare.backoffice.saveTariff')}
        </Button>
        <Button variant="secondary" onClick={onDone}>
          {t('common.cancel')}
        </Button>
      </div>
    </form>
  );
}

function TransferTariffCard({ canEdit }: { canEdit: boolean }) {
  const { t } = useTranslation();
  const tariffs = useTransferTariffs();
  const format = useFormat('CRC');
  const [editing, setEditing] = useState(false);
  const current = tariffs.data?.find((tariff) => tariff.current) ?? tariffs.data?.[0] ?? null;
  return (
    <Card title={t('creditCompare.backoffice.tariffTitle')}>
      <p className="m-text-muted">{t('creditCompare.backoffice.tariffHint')}</p>
      {tariffs.isLoading ? <Loading /> : null}
      <ErrorAlert error={tariffs.error} />
      {tariffs.data && tariffs.data.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('creditCompare.backoffice.versions')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('creditCompare.backoffice.validFrom')}</th>
                <th scope="col">{t('creditCompare.backoffice.brackets')}</th>
                <th scope="col">{t('creditCompare.backoffice.minFee')}</th>
                <th scope="col">{t('creditCompare.backoffice.vatPct')}</th>
                <th scope="col">{t('creditCompare.backoffice.transferTaxPct')}</th>
                <th scope="col">{t('creditCompare.backoffice.stampsFixed')}</th>
                <th scope="col">{t('creditCompare.backoffice.source')}</th>
              </tr>
            </thead>
            <tbody>
              {tariffs.data.map((tariff) => (
                <tr key={tariff.id}>
                  <td>
                    {format.date(tariff.validFrom)} {tariff.current ? <Badge tone="success">{t('creditCompare.backoffice.current')}</Badge> : null}
                  </td>
                  <td>
                    {tariff.brackets
                      .map((b) => (b.upTo === null ? t('creditCompare.backoffice.lastBracket') : format.price(b.upTo, 'CRC')) + ': ' + format.rate(b.pct))
                      .join(' · ')}
                  </td>
                  <td>{format.price(tariff.minFee, 'CRC')}</td>
                  <td>{format.rate(tariff.vatPct)}</td>
                  <td>{format.rate(tariff.transferTaxPct)}</td>
                  <td>
                    {format.price(tariff.registryFixed, 'CRC')} + {format.price(tariff.stampsFixed, 'CRC')}
                  </td>
                  <td>
                    {tariff.source}
                    {tariff.notes ? (
                      <>
                        <br />
                        <span className="m-text-muted">{tariff.notes}</span>
                      </>
                    ) : null}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {canEdit && !editing ? (
        <p>
          <Button variant="secondary" onClick={() => setEditing(true)}>
            {t('creditCompare.backoffice.saveTariff')}
          </Button>
        </p>
      ) : null}
      {editing ? <TariffForm base={current} onDone={() => setEditing(false)} /> : null}
    </Card>
  );
}

/** Lo que el comparador de credito necesita del backoffice. BACKOFFICE lee; ADMIN cambia. */
export function ComparisonSettingsSection({ canEdit }: { canEdit: boolean }) {
  return (
    <>
      <ReferenceRatesCard canEdit={canEdit} />
      <TransferTariffCard canEdit={canEdit} />
    </>
  );
}
