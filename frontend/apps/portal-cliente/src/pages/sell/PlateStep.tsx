import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import { useCreateVehicle } from '@motoria/api';
import { BodyTypeIcon, Button, Card, ErrorAlert, TextField, useFieldError } from '@motoria/ui';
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

export function PlateStep({ go, category: initialCategory }: WizardProps) {
  const { t } = useTranslation();
  const [category, setCategory] = useState<string>(
    initialCategory && (SELL_CATEGORIES as readonly string[]).includes(initialCategory) ? initialCategory : 'CAR',
  );
  const fieldError = useFieldError();
  // add-mi-garaje: «Publicarlo» desde Mi Garaje llega con ?placa= prellenada.
  const [searchParams] = useSearchParams();
  const createVehicle = useCreateVehicle();
  const { register, handleSubmit, formState } = useForm<PlateValues>({
    resolver: zodResolver(plateSchema),
    defaultValues: { plate: prefilledPlate(searchParams.get('placa')) },
  });

  const onSubmit = (values: PlateValues) => {
    createVehicle.mutate(
      { countryCode: appConfig.country, plate: values.plate.toUpperCase() },
      { onSuccess: (vehicle) => go('data', { vehicleId: vehicle.id, category }) },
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
          <div className="m-actions">
            <Button type="submit" loading={createVehicle.isPending}>
              {t('common.continue')}
            </Button>
          </div>
        </form>
      </Card>
      <ImportTextPanel />
    </>
  );
}
