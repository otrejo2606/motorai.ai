import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import { useApiClient, useCreateVehicle, type ApiClient, type ListingSummary, type Page } from '@motoria/api';
import { Alert, BodyTypeIcon, Button, Card, ErrorAlert, TextField, useFieldError } from '@motoria/ui';
import { appConfig } from '../../config';
import type { WizardProps } from './wizard';
import { ImportTextPanel } from './ImportTextPanel';

const plateSchema = z.object({
  plate: z
    .string()
    .trim()
    .min(1, 'validation.required')
    .max(12, 'validation.tooLong')
    .regex(/^[A-Za-z0-9 -]+$/, 'validation.plateFormat'),
});

type PlateValues = z.infer<typeof plateSchema>;

/** Placa del parametro ?placa= (Mi Garaje): solo letras, numeros, espacios y guiones, hasta 12. */
export function prefilledPlate(value: string | null): string {
  return (value ?? '').toUpperCase().replace(/[^A-Z0-9 -]/g, '').trim().slice(0, 12);
}

/**
 * Tras la placa siempre siguen los datos declarados y las fotos; el estado registral del vehiculo (que puede existir
 * ya) se resuelve despues, en la consulta al registro (add-consulta-credid-vehiculos).
 */

/**
 * Tipos que el vendedor elige (add-motos-cuadraciclos, add-casas-rodantes); camiones y vans entran como carro.
 */
export const SELL_CATEGORIES = ['CAR', 'MOTORCYCLE', 'ATV', 'RV'] as const;
const CATEGORY_ICON = { CAR: 'SEDAN', MOTORCYCLE: 'MOTORCYCLE', ATV: 'QUAD', RV: 'MOTORHOME' } as const;

/** Estados en los que el backend no deja abrir otro anuncio del mismo vehículo. */
const OPEN_STATUSES: readonly string[] = ['DRAFT', 'PENDING_REVIEW', 'PUBLISHED', 'PAUSED'];
const MINE_PAGE_SIZE = 50;
const MINE_MAX_PAGES = 10;

/**
 * Anuncio abierto que el vendedor ya tiene de este vehículo, si hay uno. Sin esto, quien vuelve a escribir la placa de
 * un borrador llenaba todo el formulario otra vez y recién al guardar se enteraba de que el anuncio ya existía.
 */
export async function findOpenListingOfVehicle(client: ApiClient, vehicleId: string): Promise<ListingSummary | null> {
  for (let page = 0; page < MINE_MAX_PAGES; page += 1) {
    const result = await client.get<Page<ListingSummary>>('/me/listings', { page, size: MINE_PAGE_SIZE });
    const items = result.items ?? [];
    const found = items.find((listing) => listing.vehicleId === vehicleId && OPEN_STATUSES.includes(listing.status));
    if (found) return found;
    if (items.length < MINE_PAGE_SIZE) return null;
  }
  return null;
}

export function PlateStep({ go, category: initialCategory }: WizardProps) {
  const { t } = useTranslation();
  const [category, setCategory] = useState<string>(
    initialCategory && (SELL_CATEGORIES as readonly string[]).includes(initialCategory) ? initialCategory : 'CAR',
  );
  const fieldError = useFieldError();
  // add-mi-garaje: «Publicarlo» desde Mi Garaje llega con ?placa= prellenada.
  const [searchParams] = useSearchParams();
  const createVehicle = useCreateVehicle();
  const client = useApiClient();
  const [checking, setChecking] = useState(false);
  // Anuncio ya enviado o publicado de esta placa: no se abre otro, se le lleva a «Mis anuncios».
  const [existing, setExisting] = useState<ListingSummary | null>(null);
  const { register, handleSubmit, formState } = useForm<PlateValues>({
    resolver: zodResolver(plateSchema),
    defaultValues: { plate: prefilledPlate(searchParams.get('placa')) },
  });

  const onSubmit = (values: PlateValues) => {
    setExisting(null);
    createVehicle.mutate(
      { countryCode: appConfig.country, plate: values.plate.toUpperCase() },
      {
        onSuccess: async (vehicle) => {
          setChecking(true);
          // Si la consulta falla se sigue como antes: el backend igual impide un segundo anuncio al guardar.
          const open = await findOpenListingOfVehicle(client, vehicle.id).catch(() => null);
          setChecking(false);
          if (!open) return go('data', { vehicleId: vehicle.id, category });
          if (open.status === 'DRAFT') {
            return go('data', { vehicleId: vehicle.id, listingId: open.id, category: open.category ?? category });
          }
          setExisting(open);
        },
      },
    );
  };

  return (
    <>
      <Card title={t('sell.plate.title')}>
        <form className="m-form" onSubmit={handleSubmit(onSubmit)} noValidate>
          <fieldset className="m-choice">
            <legend className="m-choice__legend">{t('sell.category.question')}</legend>
            <div className="m-choice__list">
              {SELL_CATEGORIES.map((option) => (
                <button
                  key={option}
                  type="button"
                  className={category === option ? 'm-chip m-chip--on' : 'm-chip'}
                  aria-pressed={category === option}
                  onClick={() => setCategory(option)}
                >
                  <span className="m-chip__icon">
                    <BodyTypeIcon value={CATEGORY_ICON[option]} size={22} />
                  </span>
                  {t('sell.category.options.' + option)}
                </button>
              ))}
            </div>
          </fieldset>
          <p>{t('sell.plate.body')}</p>
          <TextField
            label={t('sell.plate.label')}
            hint={t('sell.plate.hint')}
            autoComplete="off"
            autoCapitalize="characters"
            required
            error={fieldError(formState.errors.plate)}
            {...register('plate')}
          />
          <ErrorAlert error={createVehicle.error} />
          {existing ? (
            <Alert tone="info" title={t('sell.plate.existingTitle')}>
              <p>{t('sell.plate.existingBody', { status: t('listingStatus.' + existing.status) })}</p>
              <p>
                <Link to="/my-listings">{t('sell.plate.existingLink')}</Link>
              </p>
            </Alert>
          ) : null}
          <div className="m-actions">
            <Button type="submit" loading={createVehicle.isPending || checking}>
              {t('common.continue')}
            </Button>
          </div>
        </form>
      </Card>
      <ImportTextPanel />
    </>
  );
}
