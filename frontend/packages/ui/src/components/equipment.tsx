import { useEffect, useId, useRef, useState, type KeyboardEvent, type ReactNode } from 'react';
import type { ExteriorColor, InteriorColor, VehicleFeature } from '@motoria/api';
import { FeatureIcon } from '../icons/FeatureIcon';

// Componentes del equipamiento y la ficha tecnica (add-caracteristicas-vehiculo, design D11 y D13). Sin dependencias:
// botones nativos (Espacio y Enter los activan), aria-pressed o role="switch", foco visible del sistema de estilos y
// animaciones solo por CSS, apagadas con prefers-reduced-motion.

function usePrefersReducedMotion(): boolean {
  const [reduced, setReduced] = useState(false);
  useEffect(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return undefined;
    const query = window.matchMedia('(prefers-reduced-motion: reduce)');
    setReduced(query.matches);
    const listener = (event: MediaQueryListEvent) => setReduced(event.matches);
    query.addEventListener('change', listener);
    return () => query.removeEventListener('change', listener);
  }, []);
  return reduced;
}

/** Numero que cuenta hasta el valor nuevo (sin animacion si el usuario pide menos movimiento). */
export function AnimatedCount({ value }: { value: number }) {
  const reduced = usePrefersReducedMotion();
  const [shown, setShown] = useState(value);
  const from = useRef(value);
  useEffect(() => {
    if (reduced || typeof window === 'undefined' || typeof window.requestAnimationFrame !== 'function') {
      setShown(value);
      from.current = value;
      return undefined;
    }
    const start = from.current;
    const began = performance.now();
    const duration = 320;
    let frame = 0;
    const step = (now: number) => {
      const progress = Math.min(1, (now - began) / duration);
      const next = Math.round(start + (value - start) * progress);
      setShown(next);
      if (progress < 1) {
        frame = window.requestAnimationFrame(step);
      } else {
        from.current = value;
      }
    };
    frame = window.requestAnimationFrame(step);
    return () => {
      window.cancelAnimationFrame(frame);
      from.current = value;
    };
  }, [value, reduced]);
  return <span className="m-count">{shown}</span>;
}

export interface MeterProps {
  value: number;
  max: number;
  label: string;
}

/** Barra de progreso suave (role progressbar). */
export function Meter({ value, max, label }: MeterProps) {
  const percent = max <= 0 ? 0 : Math.min(100, Math.round((value / max) * 100));
  return (
    <div className="m-meter" role="progressbar" aria-label={label} aria-valuemin={0} aria-valuemax={max} aria-valuenow={value}>
      <span className="m-meter__fill" style={{ width: percent + '%' }} />
    </div>
  );
}

export interface FeatureTileProps {
  feature: VehicleFeature;
  label: string;
  pressed: boolean;
  /** Marcada por la seleccion rapida y aun sin confirmar por el vendedor. */
  suggested?: boolean;
  suggestedLabel?: string;
  disabled?: boolean;
  onToggle: (feature: VehicleFeature) => void;
}

/** Baldosa de una caracteristica: icono grande arriba, etiqueta abajo y check al activarla. */
export function FeatureTile({ feature, label, pressed, suggested, suggestedLabel, disabled, onToggle }: FeatureTileProps) {
  const classes = ['m-tile', pressed ? 'm-tile--on' : '', suggested && pressed ? 'm-tile--suggested' : '']
    .filter(Boolean)
    .join(' ');
  return (
    <button
      type="button"
      className={classes}
      aria-pressed={pressed}
      disabled={disabled}
      data-tile=""
      title={label.length > 22 ? label : undefined}
      onClick={() => onToggle(feature)}
    >
      <span className="m-tile__icon">
        <FeatureIcon feature={feature} size={36} />
      </span>
      <span className="m-tile__label">{label}</span>
      <span className="m-tile__check" aria-hidden="true">
        <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" strokeWidth={3} strokeLinecap="round" strokeLinejoin="round">
          <path d="M5 12.5l4.5 4.5L19 7.5" />
        </svg>
      </span>
      {suggested && pressed && suggestedLabel ? <span className="m-tile__hint">{suggestedLabel}</span> : null}
    </button>
  );
}

/**
 * Grilla de baldosas navegable con las flechas (ademas de Tab): izquierda y derecha recorren, arriba y abajo saltan
 * una fila, Inicio y Fin van al primero y al ultimo. Las columnas se miden en pantalla, asi que sirve con cualquier
 * cantidad de columnas del CSS.
 */
export function TileGrid({ children, label }: { children: ReactNode; label: string }) {
  const ref = useRef<HTMLDivElement>(null);
  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    const container = ref.current;
    if (!container) return;
    const tiles = Array.from(container.querySelectorAll<HTMLButtonElement>('[data-tile]:not([disabled])'));
    const index = tiles.findIndex((tile) => tile === document.activeElement);
    if (index < 0 || tiles.length === 0) return;
    const firstTop = tiles[0].offsetTop;
    const columns = Math.max(1, tiles.filter((tile) => tile.offsetTop === firstTop).length);
    let next = index;
    if (event.key === 'ArrowRight') next = index + 1;
    else if (event.key === 'ArrowLeft') next = index - 1;
    else if (event.key === 'ArrowDown') next = index + columns;
    else if (event.key === 'ArrowUp') next = index - columns;
    else if (event.key === 'Home') next = 0;
    else if (event.key === 'End') next = tiles.length - 1;
    else return;
    event.preventDefault();
    tiles[Math.min(tiles.length - 1, Math.max(0, next))].focus();
  };
  return (
    <div ref={ref} className="m-tiles" role="group" aria-label={label} onKeyDown={onKeyDown}>
      {children}
    </div>
  );
}

export interface StatusToggleCardProps {
  icon: ReactNode;
  title: string;
  /** true al dia, false no al dia, null sin declarar. */
  value: boolean | null;
  onChange: (value: boolean | null) => void;
  stateLabels: { yes: string; no: string; unset: string };
  note: string;
  clearLabel: string;
  disabled?: boolean;
}

/** Tarjeta grande de estado declarado (marchamo, RTV) con interruptor y un tercer estado «sin declarar». */
export function StatusToggleCard({ icon, title, value, onChange, stateLabels, note, clearLabel, disabled }: StatusToggleCardProps) {
  const id = useId();
  const state = value === true ? 'yes' : value === false ? 'no' : 'unset';
  return (
    <div className={'m-status-card m-status-card--' + state}>
      <span className="m-status-card__icon">{icon}</span>
      <div className="m-status-card__body">
        <p className="m-status-card__title" id={id}>
          {title}
        </p>
        <p className="m-status-card__state" aria-live="polite">
          {stateLabels[state]}
        </p>
        <p className="m-status-card__note">{note}</p>
      </div>
      <div className="m-status-card__controls">
        <button
          type="button"
          role="switch"
          className="m-switch"
          aria-checked={value === true}
          aria-labelledby={id}
          disabled={disabled}
          onClick={() => onChange(value !== true)}
        >
          <span className="m-switch__thumb" />
        </button>
        {value !== null ? (
          <button type="button" className="m-btn m-btn--link m-status-card__clear" disabled={disabled} onClick={() => onChange(null)}>
            {clearLabel}
          </button>
        ) : null}
      </div>
    </div>
  );
}

export interface ChoiceOption<T extends string> {
  value: T;
  label: string;
  icon?: ReactNode;
}

export interface ChoiceChipsProps<T extends string> {
  legend: string;
  options: ChoiceOption<T>[];
  value: T | null;
  onChange: (value: T | null) => void;
  hint?: string;
  disabled?: boolean;
  /** compact: chips en linea; por defecto, chips grandes con icono arriba. */
  compact?: boolean;
}

/** Una sola opcion como chips grandes con icono; pulsar la elegida la quita (vuelve a «no declarado»). */
export function ChoiceChips<T extends string>({ legend, options, value, onChange, hint, disabled, compact }: ChoiceChipsProps<T>) {
  return (
    <fieldset className="m-choice">
      <legend className="m-choice__legend">{legend}</legend>
      {hint ? <p className="m-field__hint">{hint}</p> : null}
      <div className={compact ? 'm-choice__list m-choice__list--compact' : 'm-choice__list'}>
        {options.map((option) => {
          const selected = option.value === value;
          return (
            <button
              key={option.value}
              type="button"
              className={selected ? 'm-chip m-chip--on' : 'm-chip'}
              aria-pressed={selected}
              disabled={disabled}
              title={option.label.length > 18 ? option.label : undefined}
              onClick={() => onChange(selected ? null : option.value)}
            >
              {option.icon ? <span className="m-chip__icon">{option.icon}</span> : null}
              <span className="m-chip__label">{option.label}</span>
            </button>
          );
        })}
      </div>
    </fieldset>
  );
}

export interface NumberStepperProps {
  label: string;
  value: number | null;
  min: number;
  max: number;
  onChange: (value: number | null) => void;
  /** Unidad visible a la derecha (cc, kg, km). */
  unit?: string;
  /** false: solo el campo con unidad, sin botones (cantidades grandes). */
  stepper?: boolean;
  decrementLabel: string;
  incrementLabel: string;
  error?: string;
  hint?: string;
  disabled?: boolean;
}

/** Numero opcional con botones menos y mas (objetivos de 44 px) o con unidad; vacio es «no declarado». */
export function NumberStepper({
  label,
  value,
  min,
  max,
  onChange,
  unit,
  stepper = true,
  decrementLabel,
  incrementLabel,
  error,
  hint,
  disabled,
}: NumberStepperProps) {
  const id = useId();
  const clamp = (next: number) => Math.min(max, Math.max(min, next));
  const describedBy = [hint ? id + '-hint' : '', error ? id + '-error' : ''].filter(Boolean).join(' ') || undefined;
  return (
    <div className={'m-field m-stepper-field' + (error ? ' m-field--error' : '')}>
      <label className="m-field__label" htmlFor={id}>
        {label}
      </label>
      <div className="m-stepper-input">
        {stepper ? (
          <button
            type="button"
            className="m-stepper-input__btn"
            aria-label={decrementLabel}
            disabled={disabled || value === null || value <= min}
            onClick={() => onChange(value === null ? null : clamp(value - 1))}
          >
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth={2.5} strokeLinecap="round" aria-hidden="true">
              <path d="M6 12h12" />
            </svg>
          </button>
        ) : null}
        <input
          id={id}
          className="m-input m-stepper-input__value"
          type="number"
          inputMode="numeric"
          min={min}
          max={max}
          step={1}
          value={value === null ? '' : String(value)}
          disabled={disabled}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy}
          onChange={(event) => {
            const raw = event.target.value;
            if (raw === '') {
              onChange(null);
              return;
            }
            const parsed = Number(raw);
            onChange(Number.isFinite(parsed) ? Math.round(parsed) : null);
          }}
        />
        {unit ? <span className="m-stepper-input__unit">{unit}</span> : null}
        {stepper ? (
          <button
            type="button"
            className="m-stepper-input__btn"
            aria-label={incrementLabel}
            disabled={disabled || (value !== null && value >= max)}
            onClick={() => onChange(value === null ? min : clamp(value + 1))}
          >
            <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth={2.5} strokeLinecap="round" aria-hidden="true">
              <path d="M6 12h12M12 6v12" />
            </svg>
          </button>
        ) : null}
      </div>
      {hint ? (
        <p className="m-field__hint" id={id + '-hint'}>
          {hint}
        </p>
      ) : null}
      {error ? (
        <p className="m-field__error" id={id + '-error'} role="alert">
          {error}
        </p>
      ) : null}
    </div>
  );
}

/** Muestra visual de cada color del catalogo (datos, no tokens del tema: el color del vehiculo es el mismo en claro y oscuro). */
export const EXTERIOR_COLOR_SWATCHES: Record<ExteriorColor, string> = {
  WHITE: '#f8f9fb',
  BLACK: '#15171a',
  SILVER: '#c3c8cf',
  GRAY: '#6b7280',
  RED: '#c62828',
  BURGUNDY: '#6d1a2a',
  BLUE: '#1f4fa3',
  LIGHT_BLUE: '#7fb3e6',
  GREEN: '#2e7d4f',
  BEIGE: '#d9c7a3',
  BROWN: '#6b4a2f',
  YELLOW: '#f2c230',
  ORANGE: '#e8772e',
  GOLD: '#b8963e',
  OTHER: 'conic-gradient(#c62828, #f2c230, #2e7d4f, #1f4fa3, #c62828)',
};

export const INTERIOR_COLOR_SWATCHES: Record<InteriorColor, string> = {
  BLACK: '#1b1c1f',
  GRAY: '#7b8089',
  BEIGE: '#d8c6a2',
  BROWN: '#6f4b30',
  RED: '#9e2a2b',
  WHITE: '#f1f0ec',
  OTHER: 'conic-gradient(#9e2a2b, #d8c6a2, #7b8089, #9e2a2b)',
};

export interface ColorSwatchesProps<T extends string> {
  legend: string;
  options: { value: T; label: string; swatch: string }[];
  value: T | null;
  onChange: (value: T | null) => void;
  disabled?: boolean;
}

/** Colores como muestras con su nombre; pulsar el elegido lo quita. */
export function ColorSwatches<T extends string>({ legend, options, value, onChange, disabled }: ColorSwatchesProps<T>) {
  return (
    <fieldset className="m-choice">
      <legend className="m-choice__legend">{legend}</legend>
      <div className="m-swatches">
        {options.map((option) => {
          const selected = option.value === value;
          return (
            <button
              key={option.value}
              type="button"
              className={selected ? 'm-swatch m-swatch--on' : 'm-swatch'}
              aria-pressed={selected}
              disabled={disabled}
              onClick={() => onChange(selected ? null : option.value)}
            >
              <span className="m-swatch__color" style={{ background: option.swatch }} aria-hidden="true" />
              <span className="m-swatch__label">{option.label}</span>
            </button>
          );
        })}
      </div>
    </fieldset>
  );
}

/** Bloque que aparece con una transicion suave cuando aplica (y se oculta del arbol de accesibilidad cuando no). */
export function Reveal({ open, children }: { open: boolean; children: ReactNode }) {
  return (
    <div className={open ? 'm-reveal m-reveal--open' : 'm-reveal'} aria-hidden={!open} hidden={!open}>
      {open ? <div className="m-reveal__inner">{children}</div> : null}
    </div>
  );
}
