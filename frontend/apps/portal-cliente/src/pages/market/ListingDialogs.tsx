import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useChangeListingPrice, useSellListing, type ListingSummary, type SoldVia } from '@motoria/api';
import { Alert, Button, Dialog, ErrorAlert, TextField, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { SoldViaChoice } from './SoldViaChoice';

type DialogListing = Pick<ListingSummary, 'id' | 'price' | 'currency'> & { name: string };

/** «Marcar vendido»: pregunta si fue por Motoria (respuesta opcional) y llama POST /listings/{id}/sold. */
export function SoldDialog({ listing, onClose }: { listing: DialogListing | null; onClose: () => void }) {
  const { t } = useTranslation();
  const sell = useSellListing();
  const [soldVia, setSoldVia] = useState<SoldVia | ''>('');
  return (
    <Dialog
      open={listing !== null}
      title={t('market.sold.title', { name: listing?.name ?? '' })}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button
            loading={sell.isPending}
            onClick={() =>
              listing && sell.mutate({ listingId: listing.id, soldVia: soldVia || undefined }, { onSuccess: onClose })
            }
          >
            {t('market.sold.confirm')}
          </Button>
        </>
      }
    >
      <p>{t('market.sold.body')}</p>
      <SoldViaChoice name="sold-via" value={soldVia} onChange={setSoldVia} />
      <ErrorAlert error={sell.error} />
    </Dialog>
  );
}

/** Precio nuevo valido: entero positivo, a lo sumo 10 000 millones y distinto del actual. */
export function parsePriceInput(raw: string, current: number): { price: number | null; error: 'required' | 'invalid' | 'same' | null } {
  const cleaned = raw.replace(/[\s.,_]/g, '');
  if (cleaned === '') return { price: null, error: 'required' };
  if (!/^\d+$/.test(cleaned)) return { price: null, error: 'invalid' };
  const price = Number(cleaned);
  if (!Number.isSafeInteger(price) || price <= 0 || price > 10_000_000_000) return { price: null, error: 'invalid' };
  if (price === current) return { price: null, error: 'same' };
  return { price, error: null };
}

/** «Cambiar precio» (PUBLISHED o PAUSED). Bajar avisa a quienes lo guardaron y activa el rotulo «Bajó de precio». */
export function PriceDialog({ listing, onClose }: { listing: DialogListing | null; onClose: () => void }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const change = useChangeListingPrice();
  const [raw, setRaw] = useState(listing ? String(listing.price) : '');
  const [touched, setTouched] = useState(false);
  const current = listing?.price ?? 0;
  const parsed = parsePriceInput(raw, current);
  const lowering = parsed.price !== null && parsed.price < current;
  const fieldError = touched && parsed.error ? t('market.price.error.' + parsed.error) : undefined;

  return (
    <Dialog
      open={listing !== null}
      title={t('market.price.title', { name: listing?.name ?? '' })}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" form="change-price-form" loading={change.isPending}>
            {t('market.price.save')}
          </Button>
        </>
      }
    >
      <form
        id="change-price-form"
        className="m-form"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          setTouched(true);
          if (!listing || parsed.price === null) return;
          change.mutate({ listingId: listing.id, price: parsed.price }, { onSuccess: onClose });
        }}
      >
        <p>{t('market.price.current', { price: listing ? format.price(listing.price, listing.currency) : '' })}</p>
        <TextField
          label={t('market.price.newPrice', { currency: listing?.currency ?? '' })}
          inputMode="numeric"
          autoComplete="off"
          required
          value={raw}
          error={fieldError}
          hint={t('market.price.hint')}
          onChange={(event) => setRaw(event.target.value)}
          onBlur={() => setTouched(true)}
        />
        <Alert tone={lowering ? 'success' : 'info'} title={lowering ? t('market.price.lowerTitle') : t('market.price.explainTitle')}>
          <p>{t('market.price.explain')}</p>
        </Alert>
        <ErrorAlert error={change.error} />
      </form>
    </Dialog>
  );
}
