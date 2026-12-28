import { useEffect, useId, useRef, useState } from 'react';

// Rango con dos controles y dos campos numericos (add-busqueda-dinamica, design D10). Sin dependencias: dos
// input type="range" nativos superpuestos (teclado, lector de pantalla y tactil vienen del navegador) y dos campos
// numericos para escribir el valor exacto. null significa "sin limite": el control queda en el extremo.

export interface RangeSliderProps {
  legend: string;
  /** Extremos del control; si no hay datos, el rango no se muestra deshabilitado sino con min = max. */
  min: number;
  max: number;
  step: number;
  low: number | null;
  high: number | null;
  onChange: (low: number | null, high: number | null) => void;
  /** Texto de cada valor para el lector de pantalla y la etiqueta visible (precio con moneda, km, anio). */
  format: (value: number) => string;
  /** Numero en los campos, con separador de miles del idioma (el anio va sin separador). */
  formatField: (value: number) => string;
  lowLabel: string;
  highLabel: string;
  /** Texto de los extremos sin limite, por ejemplo «Cualquiera». */
  anyLabel: string;
  hint?: string;
}

function clamp(value: number, min: number, max: number): number {
  return Math.min(Math.max(value, min), max);
}

/** Solo los digitos: asi se aceptan los separadores de miles de cualquier idioma («1.500.000», «1,500,000»). */
function parseWhole(value: string): number | null {
  let digits = '';
  for (const char of value) {
    if (char >= '0' && char <= '9') digits += char;
  }
  if (digits === '' || digits.length > 11) return null;
  return Number(digits);
}

export function RangeSlider({
  legend,
  min,
  max,
  step,
  low,
  high,
  onChange,
  format,
  formatField,
  lowLabel,
  highLabel,
  anyLabel,
  hint,
}: RangeSliderProps) {
  const id = useId();
  const span = Math.max(max, min);
  const lowValue = low === null ? min : clamp(low, min, span);
  const highValue = high === null ? span : clamp(high, min, span);
  const percent = (value: number) => (span === min ? 0 : ((value - min) / (span - min)) * 100);

  // Los campos guardan el texto mientras se escribe; el valor se aplica al salir del campo o con Enter.
  // formatField llega como funcion nueva en cada render: se guarda en una referencia para que un render del padre no
  // borre lo que la persona esta escribiendo; el texto solo se rehace cuando cambia el valor aplicado.
  const formatRef = useRef(formatField);
  formatRef.current = formatField;
  const [lowText, setLowText] = useState(low === null ? '' : formatField(low));
  const [highText, setHighText] = useState(high === null ? '' : formatField(high));
  useEffect(() => setLowText(low === null ? '' : formatRef.current(low)), [low]);
  useEffect(() => setHighText(high === null ? '' : formatRef.current(high)), [high]);

  const commitLow = () => {
    const parsed = parseWhole(lowText);
    if (parsed === null) {
      setLowText('');
      onChange(null, high);
      return;
    }
    const next = high !== null && parsed > high ? high : parsed;
    setLowText(formatField(next));
    onChange(next, high);
  };
  const commitHigh = () => {
    const parsed = parseWhole(highText);
    if (parsed === null) {
      setHighText('');
      onChange(low, null);
      return;
    }
    const next = low !== null && parsed < low ? low : parsed;
    setHighText(formatField(next));
    onChange(low, next);
  };

  // Un control puede empujar al otro: si los dos quedan en el mismo punto, el de arriba no deja atrapado al de abajo.
  const onLowSlider = (value: number) => {
    if (value > highValue) {
      onChange(value, value >= span ? null : value);
      return;
    }
    onChange(value <= min ? null : value, high);
  };
  const onHighSlider = (value: number) => {
    if (value < lowValue) {
      onChange(value <= min ? null : value, value);
      return;
    }
    onChange(low, value >= span ? null : value);
  };

  const summary =
    (low === null ? anyLabel : format(low)) + ' – ' + (high === null ? anyLabel : format(high));

  return (
    <fieldset className="m-range">
      <legend className="m-range__legend">
        {legend}
        <span className="m-range__summary">{summary}</span>
      </legend>
      {hint ? <p className="m-field__hint">{hint}</p> : null}
      <div className="m-range__track">
        <span className="m-range__rail" aria-hidden="true" />
        <span
          className="m-range__fill"
          aria-hidden="true"
          style={{ left: percent(lowValue) + '%', right: 100 - percent(highValue) + '%' }}
        />
        <input
          type="range"
          className="m-range__input"
          min={min}
          max={span}
          step={step}
          value={lowValue}
          aria-label={lowLabel}
          aria-valuetext={low === null ? anyLabel : format(lowValue)}
          disabled={span === min}
          onChange={(event) => onLowSlider(Number(event.target.value))}
        />
        <input
          type="range"
          className="m-range__input"
          min={min}
          max={span}
          step={step}
          value={highValue}
          aria-label={highLabel}
          aria-valuetext={high === null ? anyLabel : format(highValue)}
          disabled={span === min}
          onChange={(event) => onHighSlider(Number(event.target.value))}
        />
      </div>
      <div className="m-range__fields">
        <label className="m-range__field" htmlFor={id + '-low'}>
          <span>{lowLabel}</span>
          <input
            id={id + '-low'}
            className="m-input"
            inputMode="numeric"
            autoComplete="off"
            placeholder={anyLabel}
            value={lowText}
            onChange={(event) => setLowText(event.target.value)}
            onBlur={commitLow}
            onKeyDown={(event) => {
              if (event.key === 'Enter') {
                event.preventDefault();
                commitLow();
              }
            }}
          />
        </label>
        <label className="m-range__field" htmlFor={id + '-high'}>
          <span>{highLabel}</span>
          <input
            id={id + '-high'}
            className="m-input"
            inputMode="numeric"
            autoComplete="off"
            placeholder={anyLabel}
            value={highText}
            onChange={(event) => setHighText(event.target.value)}
            onBlur={commitHigh}
            onKeyDown={(event) => {
              if (event.key === 'Enter') {
                event.preventDefault();
                commitHigh();
              }
            }}
          />
        </label>
      </div>
    </fieldset>
  );
}
