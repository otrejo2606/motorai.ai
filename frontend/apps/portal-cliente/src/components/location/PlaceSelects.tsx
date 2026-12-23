import { useTranslation } from 'react-i18next';
import { PROVINCES, useGeoPlaces, type Province } from '@motoria/api';
import { ComboboxField, SelectField, useEnumOptions } from '@motoria/ui';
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
 * canton limpia el distrito. Canton y distrito son listas con autocompletar; cada una queda deshabilitada, con una
 * ayuda, hasta elegir la anterior. El distrito se oculta si la tabla no tiene distritos de ese canton.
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
      <ComboboxField
        label={t('location.canton')}
        placeholder={places.isLoading ? t('common.loading') : t('location.cantonPlaceholder')}
        options={cantons.map((item) => ({ value: item.code, label: item.name }))}
        value={value.cantonCode}
        loading={places.isLoading}
        disabled={!value.province || cantons.length === 0}
        disabledHint={!value.province ? t('combobox.provinceFirst') : undefined}
        required={cantonRequired}
        error={cantonError}
        hint={cantonHint}
        onChange={(event) => onChange({ ...value, cantonCode: event.target.value, districtCode: '' })}
      />
      {!canton || districts.length > 0 ? (
        <ComboboxField
          label={t('location.district')}
          placeholder={t('location.anyDistrict')}
          options={districts.map((item) => ({ value: item.code, label: item.name }))}
          value={value.districtCode}
          disabled={!canton}
          disabledHint={t('combobox.cantonFirst')}
          onChange={(event) => onChange({ ...value, districtCode: event.target.value })}
        />
      ) : null}
    </>
  );
}
