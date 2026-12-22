import { useTranslation } from 'react-i18next';
import { PROVINCES, useGeoPlaces, type Province } from '@motoria/api';
import { SelectField, useEnumOptions } from '@motoria/ui';
import { cantonsOf } from './places';

export interface PlaceValue {
  province: Province | '';
  cantonCode: string;
  districtCode: string;
}

export interface PlaceSelectsProps {
  value: PlaceValue;
  onChange: (value: PlaceValue) => void;
  /** Sin el selector de provincia: el formulario ya la pide (asistente de venta). */
  hideProvince?: boolean;
  cantonRequired?: boolean;
  cantonError?: string;
  cantonHint?: string;
}

/**
 * Provincia → canton → distrito (opcional), add-ubicacion-cercania. Cambiar la provincia limpia el canton y cambiar el
 * canton limpia el distrito. El distrito solo aparece si la tabla tiene distritos de ese canton.
 */
export function PlaceSelects({ value, onChange, hideProvince, cantonRequired, cantonError, cantonHint }: PlaceSelectsProps) {
  const { t } = useTranslation();
  const places = useGeoPlaces();
  const provinceOptions = useEnumOptions(PROVINCES, 'province');
  const cantons = cantonsOf(places.data, value.province);
  const canton = cantons.find((item) => item.code === value.cantonCode);
  const districts = canton ? [...canton.districts].sort((a, b) => a.name.localeCompare(b.name, 'es')) : [];
  return (
    <>
      {hideProvince ? null : (
        <SelectField
          label={t('location.province')}
          placeholder={t('common.select')}
          options={provinceOptions}
          value={value.province}
          onChange={(event) => onChange({ province: event.target.value as Province | '', cantonCode: '', districtCode: '' })}
        />
      )}
      <SelectField
        label={t('location.canton')}
        placeholder={places.isLoading ? t('common.loading') : t('location.cantonPlaceholder')}
        options={cantons.map((item) => ({ value: item.code, label: item.name }))}
        value={value.cantonCode}
        disabled={!value.province || cantons.length === 0}
        required={cantonRequired}
        error={cantonError}
        hint={cantonHint}
        onChange={(event) => onChange({ ...value, cantonCode: event.target.value, districtCode: '' })}
      />
      {districts.length > 0 ? (
        <SelectField
          label={t('location.district')}
          options={[{ value: '', label: t('location.anyDistrict') }, ...districts.map((item) => ({ value: item.code, label: item.name }))]}
          value={value.districtCode}
          onChange={(event) => onChange({ ...value, districtCode: event.target.value })}
        />
      ) : null}
    </>
  );
}
