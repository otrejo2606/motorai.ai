import { useTranslation } from 'react-i18next';
import {
  forwardRef,
  useEffect,
  useId,
  useImperativeHandle,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
  type CSSProperties,
  type FocusEvent as ReactFocusEvent,
  type KeyboardEvent as ReactKeyboardEvent,
  type ReactNode,
} from 'react';
import { FieldFrame, describedBy } from './forms';

// Lista de valores con autocompletar (patrón WAI-ARIA «combobox» con «listbox», solo lista: no admite texto libre).
// Se usa en las listas largas o de catálogo (marca, modelo, versión, año, cantón, distrito, banco, notario, aliado,
// tienda, categoría…). Las listas cortas y fijas (provincia, transmisión, combustible, estado, moneda) siguen con
// SelectField: en móvil el selector nativo es más rápido que escribir.

export interface ComboboxOption {
  value: string;
  label: string;
  /** Conteo que acompaña al nombre, p. ej. «Toyota (13)». No forma parte del texto que queda en el campo. */
  count?: number | string;
  /** Texto secundario bajo el nombre (también se busca en él). */
  description?: string;
  /** Sinónimos o códigos por los que también se puede buscar; no se muestran. */
  keywords?: string;
  /** Siempre visible al final de la lista aunque no coincida con lo escrito (p. ej. «Otra marca»). */
  pinned?: boolean;
  disabled?: boolean;
}

/** Misma forma mínima que el evento de un select: `event.target.value` es el código elegido ('' si se limpia). */
export interface ComboboxChangeEvent {
  target: { value: string; name?: string };
}

export interface ComboboxMatch {
  option: ComboboxOption;
  /** Tramo del nombre que coincide con lo escrito, [inicio, fin), o null si coincide por otro texto o no se filtró. */
  range: [number, number] | null;
}

interface Folded {
  text: string;
  /** Posición en el texto original de cada carácter del texto plegado. */
  map: number[];
}

function foldWithMap(value: string): Folded {
  let text = '';
  const map: number[] = [];
  for (let index = 0; index < value.length; index += 1) {
    const folded = value[index]
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .toLowerCase();
    for (let inner = 0; inner < folded.length; inner += 1) {
      text += folded[inner];
      map.push(index);
    }
  }
  return { text, map };
}

/** Minúsculas y sin tildes ni diéresis: «Pérez Zeledón» y «perez zeledon» son lo mismo al buscar. */
export function foldSearchText(value: string): string {
  return foldWithMap(value).text;
}

const WORD_BREAK = /[\s\-/(.,]/;

/**
 * Filtra y ordena las opciones por lo escrito: primero las que empiezan igual, luego las que tienen una palabra que
 * empieza igual, luego las que lo contienen, y al final las que coinciden por descripción, conteo o sinónimos. Dentro
 * de cada grupo se respeta el orden original. Las opciones `pinned` que no coinciden van siempre al final.
 */
export function filterComboboxOptions(options: readonly ComboboxOption[], query: string): ComboboxMatch[] {
  const wanted = foldSearchText(query.trim());
  if (wanted === '') return options.map((option) => ({ option, range: null }));
  const groups: ComboboxMatch[][] = [[], [], [], []];
  const pinned: ComboboxMatch[] = [];
  for (const option of options) {
    const folded = foldWithMap(option.label);
    let at = folded.text.indexOf(wanted);
    let rank = -1;
    if (at === 0) {
      rank = 0;
    } else if (at > 0) {
      rank = 2;
      for (let from = at; from !== -1; from = folded.text.indexOf(wanted, from + 1)) {
        if (WORD_BREAK.test(folded.text[from - 1] ?? '')) {
          rank = 1;
          at = from;
          break;
        }
      }
    }
    if (rank >= 0) {
      const start = folded.map[at];
      const end = folded.map[at + wanted.length - 1] + 1;
      groups[rank].push({ option, range: [start, end] });
      continue;
    }
    const extra = foldSearchText([option.description, option.keywords, option.count].filter((part) => part !== undefined).join(' '));
    if (extra.includes(wanted)) groups[3].push({ option, range: null });
    else if (option.pinned) pinned.push({ option, range: null });
  }
  return [...groups[0], ...groups[1], ...groups[2], ...groups[3], ...pinned];
}

export interface ComboboxProps {
  options: readonly ComboboxOption[];
  /** Código elegido; '' si no hay ninguno. */
  value: string;
  onChange?: (event: ComboboxChangeEvent) => void;
  id?: string;
  /** Con `name`, el código viaja en un campo oculto (formularios nativos). */
  name?: string;
  placeholder?: string;
  required?: boolean;
  disabled?: boolean;
  /** Las opciones aún se están cargando. */
  loading?: boolean;
  invalid?: boolean;
  /** Muestra el botón de limpiar. Por defecto, cuando hay `placeholder` (como la opción vacía de un select). */
  clearable?: boolean;
  /** Máximo de coincidencias dibujadas a la vez (listas muy largas). */
  maxVisible?: number;
  className?: string;
  inputClassName?: string;
  onBlur?: () => void;
  'aria-label'?: string;
  'aria-labelledby'?: string;
  'aria-describedby'?: string;
}

const DEFAULT_MAX_VISIBLE = 50;

function Highlighted({ label, range }: { label: string; range: [number, number] | null }): ReactNode {
  if (!range) return label;
  return (
    <>
      {label.slice(0, range[0])}
      <mark className="m-combobox__mark">{label.slice(range[0], range[1])}</mark>
      {label.slice(range[1])}
    </>
  );
}

export const Combobox = forwardRef<HTMLInputElement, ComboboxProps>(function Combobox(
  {
    options,
    value,
    onChange,
    id,
    name,
    placeholder,
    required,
    disabled,
    loading,
    invalid,
    clearable,
    maxVisible = DEFAULT_MAX_VISIBLE,
    className,
    inputClassName,
    onBlur,
    'aria-label': ariaLabel,
    'aria-labelledby': ariaLabelledBy,
    'aria-describedby': ariaDescribedBy,
  },
  ref,
) {
  const { t } = useTranslation();
  const ownId = useId();
  const inputId = id ?? ownId;
  const listId = inputId + '-list';
  const root = useRef<HTMLDivElement>(null);
  const input = useRef<HTMLInputElement>(null);
  const list = useRef<HTMLUListElement>(null);
  useImperativeHandle(ref, () => input.current as HTMLInputElement);

  const [open, setOpen] = useState(false);
  /** Lo escrito mientras se busca; null cuando el campo muestra el nombre de la opción elegida. */
  const [query, setQuery] = useState<string | null>(null);
  /** Opción activa fijada con el teclado o el ratón; null mientras manda lo escrito (la primera coincidencia). */
  const [pointed, setActive] = useState<number | null>(null);
  const [placement, setPlacement] = useState<CSSProperties>({});
  const [upward, setUpward] = useState(false);
  /** Solo el teclado desplaza la lista hasta la opción activa; el ratón ya está encima de ella. */
  const followActive = useRef(false);

  const selected = useMemo(() => options.find((option) => option.value === value), [options, value]);
  const matches = useMemo(() => filterComboboxOptions(options, query ?? ''), [options, query]);
  const visible = useMemo(() => {
    if (matches.length <= maxVisible) return matches;
    const head = matches.slice(0, maxVisible);
    // Las opciones fijas («Otra marca») no se pierden al recortar la lista.
    const tail = matches.slice(maxVisible).filter((match) => match.option.pinned);
    return [...head, ...tail];
  }, [matches, maxVisible]);
  const text = query ?? selected?.label ?? '';
  // Al filtrar, la primera coincidencia queda activa en el mismo render: Enter la elige sin bajar con la flecha, aunque
  // se pulse justo después de la última letra.
  const firstMatch = useMemo(() => {
    if (query === null || query.trim() === '') return -1;
    const first = visible.findIndex((match) => !match.option.disabled && !(match.option.pinned && match.range === null));
    return first >= 0 ? first : visible.findIndex((match) => !match.option.disabled);
  }, [visible, query]);
  const active = !open ? -1 : pointed === null ? firstMatch : pointed < visible.length ? pointed : -1;
  const mayClear = clearable ?? placeholder !== undefined;
  const canClear = mayClear && !disabled && value !== '';

  const firstEnabled = (from: number, step: 1 | -1): number => {
    for (let index = from; index >= 0 && index < visible.length; index += step) {
      if (!visible[index].option.disabled) return index;
    }
    return -1;
  };

  const emit = (next: string) => {
    if (next !== value) onChange?.({ target: { value: next, name } });
  };

  const close = () => {
    setOpen(false);
    setQuery(null);
    setActive(null);
  };

  const commit = (next: string) => {
    emit(next);
    close();
  };

  const openList = (activate: 'selected' | 'first' | 'last' | 'none') => {
    if (disabled) return;
    setOpen(true);
    followActive.current = true;
    if (activate === 'none') setActive(-1);
    else if (activate === 'selected') setActive(visible.findIndex((match) => match.option.value === value));
    else if (activate === 'first') setActive(firstEnabled(0, 1));
    else if (activate === 'last') setActive(firstEnabled(visible.length - 1, -1));
  };

  // Desplaza solo la lista (no la página) hasta la opción activa.
  useEffect(() => {
    if (!open || active < 0 || !followActive.current) return;
    const box = list.current;
    const item = box?.children[active] as HTMLElement | undefined;
    if (!box || !item) return;
    const top = item.offsetTop;
    const bottom = top + item.offsetHeight;
    if (top < box.scrollTop) box.scrollTop = top;
    else if (bottom > box.scrollTop + box.clientHeight) box.scrollTop = bottom - box.clientHeight;
  }, [active, open]);

  // La lista se abre hacia donde hay sitio y nunca se sale de la pantalla (390 px) ni de un contenedor que recorta
  // (una sección con `overflow: hidden`, el cuerpo de un diálogo con desplazamiento).
  useLayoutEffect(() => {
    if (!open || !root.current) return;
    const rect = root.current.getBoundingClientRect();
    const margin = 8;
    let left = 0;
    let right = document.documentElement.clientWidth || window.innerWidth;
    let top = 0;
    let bottom = window.visualViewport?.height ?? window.innerHeight;
    for (let node = root.current.parentElement; node && node !== document.body; node = node.parentElement) {
      const style = window.getComputedStyle(node);
      if (style.overflowX === 'visible' && style.overflowY === 'visible') continue;
      const box = node.getBoundingClientRect();
      if (style.overflowX !== 'visible') {
        left = Math.max(left, box.left);
        right = Math.min(right, box.right);
      }
      if (style.overflowY !== 'visible') {
        top = Math.max(top, box.top);
        bottom = Math.min(bottom, box.bottom);
      }
    }
    const below = bottom - rect.bottom - margin;
    const above = rect.top - top - margin;
    const goUp = below < 220 && above > below;
    const width = Math.max(Math.min(Math.max(rect.width, 260), right - left - margin * 2), Math.min(rect.width, 160));
    let offset = 0;
    if (rect.left + width > right - margin) offset = right - margin - width - rect.left;
    if (rect.left + offset < left + margin) offset = left + margin - rect.left;
    setUpward(goUp);
    setPlacement({ left: offset, width, maxHeight: Math.max(132, Math.min(340, goUp ? above : below)) });
  }, [open]);

  // Toque o clic fuera: en pantallas táctiles tocar una zona no enfocable no quita el foco del campo.
  useEffect(() => {
    if (!open) return undefined;
    const onPointerDown = (event: Event) => {
      if (root.current && event.target instanceof Node && !root.current.contains(event.target)) close();
    };
    document.addEventListener('pointerdown', onPointerDown);
    document.addEventListener('mousedown', onPointerDown);
    return () => {
      document.removeEventListener('pointerdown', onPointerDown);
      document.removeEventListener('mousedown', onPointerDown);
    };
  }, [open]);

  // Obligatorio y con texto que no es de la lista: el navegador lo dice al enviar, en el idioma del portal.
  useEffect(() => {
    input.current?.setCustomValidity(required && value === '' && text.trim() !== '' ? t('combobox.pickFromList') : '');
  }, [required, value, text, t]);

  const onKeyDown = (event: ReactKeyboardEvent<HTMLInputElement>) => {
    if (disabled) return;
    switch (event.key) {
      case 'ArrowDown':
        event.preventDefault();
        if (!open) {
          openList(event.altKey ? 'none' : value !== '' ? 'selected' : 'first');
        } else {
          followActive.current = true;
          const next = firstEnabled(active + 1, 1);
          setActive(next >= 0 ? next : firstEnabled(0, 1));
        }
        break;
      case 'ArrowUp':
        event.preventDefault();
        if (open && event.altKey) {
          close();
        } else if (!open) {
          openList(value !== '' ? 'selected' : 'last');
        } else {
          followActive.current = true;
          const previous = active < 0 ? -1 : firstEnabled(active - 1, -1);
          setActive(previous >= 0 ? previous : firstEnabled(visible.length - 1, -1));
        }
        break;
      case 'Home':
        if (open) {
          event.preventDefault();
          followActive.current = true;
          setActive(firstEnabled(0, 1));
        }
        break;
      case 'End':
        if (open) {
          event.preventDefault();
          followActive.current = true;
          setActive(firstEnabled(visible.length - 1, -1));
        }
        break;
      case 'Enter':
        if (open) {
          // Con la lista abierta, Enter elige (o cierra); nunca envía el formulario a medias.
          event.preventDefault();
          const match = visible[active];
          if (match && !match.option.disabled) commit(match.option.value);
          else close();
        }
        break;
      case 'Escape':
        if (open || query !== null) {
          // No cierra el diálogo que lo contiene: solo la lista.
          event.preventDefault();
          event.stopPropagation();
          close();
        }
        break;
      default:
        break;
    }
  };

  const onRootBlur = (event: ReactFocusEvent<HTMLDivElement>) => {
    if (event.relatedTarget instanceof Node && root.current?.contains(event.relatedTarget)) return;
    if (query !== null && query.trim() !== '') {
      // Lo escrito coincide exactamente con una sola opción: cuenta como elegida.
      const wanted = foldSearchText(query.trim());
      const exact = options.filter((option) => !option.disabled && foldSearchText(option.label) === wanted);
      if (exact.length === 1) emit(exact[0].value);
    }
    close();
    onBlur?.();
  };

  const total = matches.length;
  const hidden = total - visible.length;
  const status = !open ? '' : total === 0 ? (loading ? t('common.loading') : t('combobox.noResults')) : query !== null ? t('combobox.results', { count: total }) : '';
  const classes = [
    'm-combobox',
    open ? 'm-combobox--open' : '',
    open && upward ? 'm-combobox--up' : '',
    disabled ? 'm-combobox--disabled' : '',
    canClear ? 'm-combobox--clearable' : '',
    className,
  ]
    .filter(Boolean)
    .join(' ');

  return (
    <div ref={root} className={classes} onBlur={onRootBlur}>
      <input
        ref={input}
        id={inputId}
        type="text"
        role="combobox"
        className={inputClassName ?? 'm-input m-combobox__input'}
        value={text}
        placeholder={placeholder}
        required={required}
        disabled={disabled}
        autoComplete="off"
        autoCorrect="off"
        autoCapitalize="none"
        spellCheck={false}
        aria-autocomplete="list"
        aria-expanded={open}
        aria-controls={open ? listId : undefined}
        aria-activedescendant={open && active >= 0 ? listId + '-' + active : undefined}
        aria-invalid={invalid ? true : undefined}
        aria-busy={loading || undefined}
        aria-label={ariaLabel}
        aria-labelledby={ariaLabelledBy}
        aria-describedby={ariaDescribedBy}
        onChange={(event) => {
          const next = event.target.value;
          followActive.current = true;
          setQuery(next);
          setActive(null);
          setOpen(true);
          // Borrar todo el texto quita la opción elegida (igual que volver a la opción vacía de un select).
          if (next === '' && value !== '' && mayClear) emit('');
        }}
        onFocus={(event) => event.target.select()}
        onClick={() => {
          if (!open) openList('selected');
        }}
        onKeyDown={onKeyDown}
      />
      {name ? <input type="hidden" name={name} value={value} /> : null}
      <span className="m-combobox__actions">
        {canClear ? (
          <button
            type="button"
            className="m-combobox__clear"
            aria-label={t('combobox.clear')}
            onMouseDown={(event) => event.preventDefault()}
            onClick={() => {
              commit('');
              input.current?.focus();
            }}
          >
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" aria-hidden="true">
              <path d="M6 6l12 12M18 6L6 18" />
            </svg>
          </button>
        ) : null}
        {loading ? (
          <span className="m-combobox__toggle" aria-hidden="true">
            <span className="m-spinner m-spinner--inline" />
          </span>
        ) : (
          <span
            className="m-combobox__toggle"
            aria-hidden="true"
            onMouseDown={(event) => {
              // Decorativo para el lector de pantalla (el campo ya se abre con flecha abajo); con el ratón abre o cierra.
              event.preventDefault();
              if (disabled) return;
              input.current?.focus();
              if (open) close();
              else openList('selected');
            }}
          >
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
              <path d="M6 9l6 6 6-6" />
            </svg>
          </span>
        )}
      </span>
      {open ? (
        <div className="m-combobox__popup" style={placement}>
          <ul
            ref={list}
            id={listId}
            role="listbox"
            className="m-combobox__list"
            aria-label={ariaLabel}
            aria-labelledby={ariaLabel ? undefined : ariaLabelledBy}
            // Clic en la barra de desplazamiento o en un hueco: el foco no sale del campo.
            onMouseDown={(event) => event.preventDefault()}
          >
            {visible.map((match, index) => {
              const option = match.option;
              const isActive = index === active;
              const isChosen = option.value === value;
              return (
                <li
                  key={option.value}
                  id={listId + '-' + index}
                  role="option"
                  aria-selected={isActive}
                  aria-disabled={option.disabled || undefined}
                  className={
                    'm-combobox__option' +
                    (isActive ? ' m-combobox__option--active' : '') +
                    (isChosen ? ' m-combobox__option--chosen' : '') +
                    (option.disabled ? ' m-combobox__option--disabled' : '') +
                    (option.pinned ? ' m-combobox__option--pinned' : '')
                  }
                  onMouseMove={() => {
                    if (!option.disabled && active !== index) {
                      followActive.current = false;
                      setActive(index);
                    }
                  }}
                  onClick={() => {
                    if (!option.disabled) commit(option.value);
                  }}
                >
                  <span className="m-combobox__option-main">
                    <span className="m-combobox__option-label">
                      <Highlighted label={option.label} range={match.range} />
                    </span>
                    {option.description ? <span className="m-combobox__option-description">{option.description}</span> : null}
                  </span>
                  {option.count !== undefined ? <span className="m-combobox__option-count"> ({option.count})</span> : null}
                  {isChosen ? (
                    <svg className="m-combobox__check" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                      <path d="M5 12l5 5 9-10" />
                    </svg>
                  ) : null}
                </li>
              );
            })}
          </ul>
          {visible.length === 0 ? (
            <p className="m-combobox__empty">{loading ? t('common.loading') : t('combobox.noResults')}</p>
          ) : null}
          {hidden > 0 ? <p className="m-combobox__more">{t('combobox.more', { shown: visible.length, total })}</p> : null}
        </div>
      ) : null}
      <span className="m-visually-hidden" role="status" aria-live="polite">
        {status}
      </span>
    </div>
  );
});

export interface ComboboxFieldProps
  extends Omit<ComboboxProps, 'id' | 'invalid' | 'aria-label' | 'aria-labelledby' | 'aria-describedby' | 'className'> {
  label: ReactNode;
  error?: string;
  hint?: ReactNode;
  /**
   * Ayuda mientras el campo está deshabilitado porque depende de otro (p. ej. «Elija primero la marca»): se ve dentro
   * del campo y el lector de pantalla la lee como descripción.
   */
  disabledHint?: string;
  className?: string;
  /** Se acepta para que sustituir un SelectField sea mecánico; el campo siempre usa `autocomplete="off"`. */
  autoComplete?: string;
}

/** Combobox con etiqueta, ayuda y error, igual que SelectField: sustituirlo es cambiar el nombre del componente. */
export const ComboboxField = forwardRef<HTMLInputElement, ComboboxFieldProps>(function ComboboxField(
  { label, error, hint, disabledHint, className, autoComplete: _autoComplete, placeholder, disabled, clearable, ...rest },
  ref,
) {
  const id = useId();
  const showDisabledHint = Boolean(disabled && disabledHint);
  const described = [describedBy(id, error, hint), showDisabledHint ? id + '-disabled' : ''].filter(Boolean).join(' ') || undefined;
  return (
    <FieldFrame id={id} label={label} error={error} hint={hint} required={rest.required}>
      <Combobox
        {...rest}
        ref={ref}
        id={id}
        className={className}
        disabled={disabled}
        clearable={clearable ?? placeholder !== undefined}
        placeholder={showDisabledHint ? disabledHint : placeholder}
        invalid={Boolean(error)}
        aria-labelledby={id + '-label'}
        aria-describedby={described}
      />
      {showDisabledHint ? (
        <span className="m-visually-hidden" id={id + '-disabled'}>
          {disabledHint}
        </span>
      ) : null}
    </FieldFrame>
  );
});
