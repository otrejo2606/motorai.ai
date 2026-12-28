import { useTranslation } from 'react-i18next';
import { useGeoPlaces } from '@motoria/api';
import { ComboboxField } from '@motoria/ui';

// Cantón donde está el carro (add-servicios-carro): con él se eligen los talleres cercanos; nunca pedimos la dirección.
// Se propone el cantón de «Cerca de» si el comprador ya lo eligió.

export function PlacePicker({ label, hint, value, onChange }: { label: string; hint?: string; value: string | null; onChange: (code: string | null) => void }) {
  const { t } = useTranslation();
  const places = useGeoPlaces();
  const cantons = [...(places.data?.cantons ?? [])].sort((a, b) => a.name.localeCompare(b.name, 'es'));
  // Un distrito (5 dígitos) se muestra por su cantón (3 dígitos); el backend acepta los dos.
  const selected = value ? value.slice(0, 3) : '';
  return (
    <ComboboxField
      label={label}
      hint={hint}
      value={selected}
      placeholder={t('combobox.placeholder')}
      options={cantons.map((canton) => ({ value: canton.code, label: canton.name + ' (' + t('province.' + canton.province) + ')' }))}
      onChange={(event) => onChange(event.target.value || null)}
    />
  );
}
