import { useTranslation } from 'react-i18next';
import { SOLD_VIA, type SoldVia } from '@motoria/api';

/** «¿Lo vendió por Motoria?»: opciones en radio, con leyenda (add-captacion-mercado, design D1). */
export function SoldViaChoice({
  value,
  onChange,
  name,
}: {
  value: SoldVia | '';
  onChange: (value: SoldVia) => void;
  name: string;
}) {
  const { t } = useTranslation();
  return (
    <fieldset className="m-choice-list">
      <legend className="m-field__label">{t('market.sold.question')}</legend>
      {SOLD_VIA.map((option) => (
        <label key={option}>
          <input type="radio" name={name} value={option} checked={value === option} onChange={() => onChange(option)} />
          <span>{t('soldVia.' + option)}</span>
        </label>
      ))}
    </fieldset>
  );
}
