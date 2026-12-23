// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { initI18n } from '@motoria/i18n';
import { ComboboxField, filterComboboxOptions, foldSearchText, type ComboboxOption } from './combobox';
import { Dialog } from './dialog';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});
afterEach(() => cleanup());

const CANTONS: ComboboxOption[] = [
  { value: '101', label: 'San José' },
  { value: '119', label: 'Pérez Zeledón' },
  { value: '201', label: 'Alajuela' },
  { value: '210', label: 'San Carlos' },
  { value: '301', label: 'Cartago' },
  { value: '308', label: 'El Guarco' },
  { value: '603', label: 'Buenos Aires' },
];

function Harness({
  initial = '',
  options = CANTONS,
  onChange,
  ...props
}: Partial<Parameters<typeof ComboboxField>[0]> & { initial?: string; onChange?: (value: string) => void }) {
  const [value, setValue] = useState(initial);
  return (
    <form aria-label="formulario" onSubmit={(event) => event.preventDefault()}>
      <ComboboxField
        label="Cantón"
        placeholder="Escriba para buscar"
        {...props}
        options={options}
        value={value}
        onChange={(event) => {
          setValue(event.target.value);
          onChange?.(event.target.value);
        }}
      />
      <button type="button">otro</button>
    </form>
  );
}

const box = () => screen.getByRole('combobox', { name: /Cantón/ }) as HTMLInputElement;
const optionTexts = () => screen.queryAllByRole('option').map((option) => option.textContent);
const activeText = () => {
  const id = box().getAttribute('aria-activedescendant');
  return id ? document.getElementById(id)?.textContent : null;
};

describe('filterComboboxOptions', () => {
  it('ignora mayúsculas y tildes', () => {
    expect(foldSearchText('Pérez Zeledón')).toBe('perez zeledon');
    expect(filterComboboxOptions(CANTONS, 'PEREZ').map((match) => match.option.value)).toEqual(['119']);
    expect(filterComboboxOptions(CANTONS, 'zeledón').map((match) => match.option.value)).toEqual(['119']);
    expect(filterComboboxOptions(CANTONS, 'jose').map((match) => match.option.value)).toEqual(['101']);
  });

  it('ordena: empieza igual, luego inicio de palabra, luego contiene', () => {
    const options = [
      { value: 'a', label: 'Escazú' },
      { value: 'b', label: 'San Carlos' },
      { value: 'c', label: 'Cartago' },
      { value: 'd', label: 'Buenos Aires' },
    ];
    // «ca»: Cartago (empieza), San Carlos (palabra), Escazú (contiene).
    expect(filterComboboxOptions(options, 'ca').map((match) => match.option.label)).toEqual(['Cartago', 'San Carlos', 'Escazú']);
  });

  it('marca el tramo que coincide sobre el texto original, con tildes', () => {
    const [match] = filterComboboxOptions(CANTONS, 'zeledon');
    expect(match.range).toEqual([6, 13]);
    expect(match.option.label.slice(6, 13)).toBe('Zeledón');
  });

  it('busca también en descripción y sinónimos, y deja al final las opciones fijas', () => {
    const options = [
      { value: 'vw', label: 'Volkswagen', keywords: 'VW' },
      { value: 'bmw', label: 'BMW', description: 'Alemania' },
      { value: 'otra', label: 'No está en la lista', pinned: true },
    ];
    expect(filterComboboxOptions(options, 'vw').map((match) => match.option.value)).toEqual(['vw', 'otra']);
    expect(filterComboboxOptions(options, 'alem').map((match) => match.option.value)).toEqual(['bmw', 'otra']);
    expect(filterComboboxOptions(options, 'zzz').map((match) => match.option.value)).toEqual(['otra']);
  });

  it('sin texto devuelve todo en el orden original', () => {
    expect(filterComboboxOptions(CANTONS, '  ').map((match) => match.option.value)).toEqual(CANTONS.map((option) => option.value));
  });
});

describe('ComboboxField', () => {
  it('expone el patrón combobox: cerrado, con etiqueta y sin lista', () => {
    render(<Harness required />);
    const input = box();
    expect(input.getAttribute('aria-expanded')).toBe('false');
    expect(input.getAttribute('aria-autocomplete')).toBe('list');
    expect(input.getAttribute('autocomplete')).toBe('off');
    expect(input.hasAttribute('aria-controls')).toBe(false);
    expect(input.hasAttribute('aria-activedescendant')).toBe(false);
    expect(input.required).toBe(true);
    expect(screen.queryByRole('listbox')).toBeNull();
  });

  it('al escribir abre la lista, filtra sin tildes y resalta la coincidencia', () => {
    render(<Harness />);
    fireEvent.change(box(), { target: { value: 'perez' } });
    const input = box();
    expect(input.getAttribute('aria-expanded')).toBe('true');
    const list = screen.getByRole('listbox');
    expect(input.getAttribute('aria-controls')).toBe(list.id);
    expect(list.getAttribute('aria-labelledby')).toBe(input.getAttribute('aria-labelledby'));
    expect(optionTexts()).toEqual(['Pérez Zeledón']);
    expect(list.querySelector('mark')?.textContent).toBe('Pérez');
    // La primera coincidencia queda activa y es la única con aria-selected.
    expect(activeText()).toBe('Pérez Zeledón');
    expect(screen.getByRole('option', { selected: true }).textContent).toBe('Pérez Zeledón');
    expect(screen.getByRole('status').textContent).toBe('1 resultado');
  });

  it('Enter elige la opción activa, cierra la lista y entrega el código', () => {
    const onChange = vi.fn();
    render(<Harness onChange={onChange} />);
    fireEvent.change(box(), { target: { value: 'san c' } });
    fireEvent.keyDown(box(), { key: 'Enter' });
    expect(onChange).toHaveBeenCalledWith('210');
    expect(box().value).toBe('San Carlos');
    expect(box().getAttribute('aria-expanded')).toBe('false');
    expect(screen.queryByRole('listbox')).toBeNull();
  });

  it('flechas, Inicio y Fin mueven la opción activa; las flechas dan la vuelta', () => {
    render(<Harness />);
    const input = box();
    fireEvent.keyDown(input, { key: 'ArrowDown' });
    expect(screen.getAllByRole('option')).toHaveLength(CANTONS.length);
    expect(activeText()).toBe('San José');
    fireEvent.keyDown(input, { key: 'ArrowDown' });
    expect(activeText()).toBe('Pérez Zeledón');
    fireEvent.keyDown(input, { key: 'End' });
    expect(activeText()).toBe('Buenos Aires');
    fireEvent.keyDown(input, { key: 'ArrowDown' });
    expect(activeText()).toBe('San José');
    fireEvent.keyDown(input, { key: 'ArrowUp' });
    expect(activeText()).toBe('Buenos Aires');
    fireEvent.keyDown(input, { key: 'Home' });
    expect(activeText()).toBe('San José');
  });

  it('flecha abajo con un valor elegido abre la lista sobre ese valor', () => {
    render(<Harness initial="301" />);
    expect(box().value).toBe('Cartago');
    fireEvent.keyDown(box(), { key: 'ArrowDown' });
    expect(activeText()).toBe('Cartago');
  });

  it('Escape cierra la lista, devuelve el texto al valor elegido y no cierra el diálogo que lo contiene', () => {
    const onClose = vi.fn();
    render(
      <Dialog open title="Mi carro" onClose={onClose}>
        <Harness initial="201" />
      </Dialog>,
    );
    fireEvent.change(box(), { target: { value: 'car' } });
    expect(screen.getByRole('listbox')).toBeTruthy();
    fireEvent.keyDown(box(), { key: 'Escape' });
    expect(screen.queryByRole('listbox')).toBeNull();
    expect(box().value).toBe('Alajuela');
    expect(onClose).not.toHaveBeenCalled();
    // Con la lista ya cerrada, Escape sí llega al diálogo.
    fireEvent.keyDown(box(), { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('«Sin resultados» cuando nada coincide; Enter no elige nada ni envía el formulario', () => {
    const onChange = vi.fn();
    const onSubmit = vi.fn();
    render(<Harness onChange={onChange} />);
    screen.getByRole('form').addEventListener('submit', onSubmit);
    fireEvent.change(box(), { target: { value: 'xyz' } });
    expect(screen.queryAllByRole('option')).toHaveLength(0);
    expect(screen.getByText('Sin resultados', { selector: 'p' })).toBeTruthy();
    expect(screen.getByRole('status').textContent).toBe('Sin resultados');
    const enter = fireEvent.keyDown(box(), { key: 'Enter' });
    expect(enter).toBe(false);
    expect(onChange).not.toHaveBeenCalled();
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('no admite texto libre: al salir del campo vuelve al valor elegido', () => {
    const onChange = vi.fn();
    render(<Harness initial="101" onChange={onChange} />);
    fireEvent.change(box(), { target: { value: 'Limón centro' } });
    fireEvent.blur(box());
    expect(box().value).toBe('San José');
    expect(onChange).not.toHaveBeenCalled();
  });

  it('al salir del campo, un texto que coincide exactamente con una opción la elige', () => {
    const onChange = vi.fn();
    render(<Harness onChange={onChange} />);
    fireEvent.change(box(), { target: { value: 'perez zeledon' } });
    fireEvent.blur(box());
    expect(onChange).toHaveBeenCalledWith('119');
    expect(box().value).toBe('Pérez Zeledón');
  });

  it('el botón «Limpiar» borra el valor y deja el foco en el campo', () => {
    const onChange = vi.fn();
    render(<Harness initial="301" onChange={onChange} />);
    fireEvent.click(screen.getByRole('button', { name: 'Limpiar' }));
    expect(onChange).toHaveBeenCalledWith('');
    expect(box().value).toBe('');
    expect(document.activeElement).toBe(box());
    expect(screen.queryByRole('button', { name: 'Limpiar' })).toBeNull();
  });

  it('borrar todo el texto también limpia el valor', () => {
    const onChange = vi.fn();
    render(<Harness initial="301" onChange={onChange} />);
    fireEvent.change(box(), { target: { value: '' } });
    expect(onChange).toHaveBeenCalledWith('');
  });

  it('sin placeholder no se puede dejar vacío (como un select sin opción vacía)', () => {
    const onChange = vi.fn();
    render(<Harness initial="301" placeholder={undefined} onChange={onChange} />);
    expect(screen.queryByRole('button', { name: 'Limpiar' })).toBeNull();
    fireEvent.change(box(), { target: { value: '' } });
    fireEvent.blur(box());
    expect(onChange).not.toHaveBeenCalled();
    expect(box().value).toBe('Cartago');
  });

  it('clic en una opción la elige; clic fuera cierra sin cambiar nada', () => {
    const onChange = vi.fn();
    render(<Harness onChange={onChange} />);
    fireEvent.click(box());
    fireEvent.click(screen.getByRole('option', { name: 'El Guarco' }));
    expect(onChange).toHaveBeenLastCalledWith('308');
    expect(box().value).toBe('El Guarco');
    fireEvent.click(box());
    expect(screen.getByRole('listbox')).toBeTruthy();
    fireEvent.mouseDown(screen.getByRole('button', { name: 'otro' }));
    expect(screen.queryByRole('listbox')).toBeNull();
    expect(onChange).toHaveBeenCalledTimes(1);
  });

  it('muestra conteo y texto secundario; en el campo queda solo el nombre', () => {
    const options = [
      { value: 'toyota', label: 'Toyota', count: 13 },
      { value: 'hyundai', label: 'Hyundai', count: 7, description: 'Corea del Sur' },
    ];
    render(<Harness options={options} />);
    fireEvent.click(box());
    expect(optionTexts()).toEqual(['Toyota (13)', 'HyundaiCorea del Sur (7)']);
    fireEvent.click(screen.getByRole('option', { name: /Toyota/ }));
    expect(box().value).toBe('Toyota');
  });

  it('listas muy largas: dibuja como máximo 50 y avisa cuántas hay', () => {
    const many = Array.from({ length: 300 }, (_, index) => ({ value: String(index), label: 'Modelo ' + index }));
    render(<Harness options={[...many, { value: 'otra', label: 'No está en la lista', pinned: true }]} />);
    fireEvent.click(box());
    // 50 coincidencias más la opción fija, que nunca se recorta.
    expect(screen.getAllByRole('option')).toHaveLength(51);
    expect(screen.getByText('Se muestran 51 de 301. Siga escribiendo para acotar.')).toBeTruthy();
    fireEvent.change(box(), { target: { value: 'modelo 29' } });
    expect(optionTexts()).toEqual([...['29', ...Array.from({ length: 10 }, (_, index) => '29' + index)].map((n) => 'Modelo ' + n), 'No está en la lista']);
  });

  it('deshabilitado por depender de otro campo: no abre y la ayuda queda como descripción', () => {
    render(<Harness disabled disabledHint="Elija primero la provincia" />);
    const input = box();
    expect(input.disabled).toBe(true);
    expect(input.placeholder).toBe('Elija primero la provincia');
    const described = input.getAttribute('aria-describedby') ?? '';
    expect(document.getElementById(described)?.textContent).toBe('Elija primero la provincia');
    fireEvent.click(input);
    expect(screen.queryByRole('listbox')).toBeNull();
  });

  it('cargando: aria-busy y «Cargando…» en la lista vacía', () => {
    render(<Harness options={[]} loading />);
    expect(box().getAttribute('aria-busy')).toBe('true');
    fireEvent.click(box());
    expect(screen.getByText('Cargando…', { selector: 'p' })).toBeTruthy();
  });

  it('error: aria-invalid y el mensaje enlazado, igual que los demás campos', () => {
    render(<Harness error="Elija un cantón" hint="Solo se muestra el cantón" />);
    const input = box();
    expect(input.getAttribute('aria-invalid')).toBe('true');
    const ids = (input.getAttribute('aria-describedby') ?? '').split(' ');
    expect(ids.map((id) => document.getElementById(id)?.textContent)).toEqual(['Solo se muestra el cantón', 'Elija un cantón']);
    expect(screen.getByRole('alert').textContent).toBe('Elija un cantón');
  });

  it('con name, el código viaja en un campo oculto del formulario', () => {
    render(<Harness initial="603" name="cantonCode" />);
    const data = new FormData(screen.getByRole('form') as HTMLFormElement);
    expect(data.get('cantonCode')).toBe('603');
  });

  it('obligatorio con texto que no es de la lista: el campo queda inválido con un mensaje propio', () => {
    render(<Harness required />);
    fireEvent.change(box(), { target: { value: 'xyz' } });
    expect(box().validationMessage).toBe('Elija una opción de la lista.');
    fireEvent.change(box(), { target: { value: 'cartago' } });
    fireEvent.keyDown(box(), { key: 'Enter' });
    expect(box().validity.valid).toBe(true);
  });

  it('no elige opciones deshabilitadas ni con el teclado ni con el ratón', () => {
    const onChange = vi.fn();
    const options = [
      { value: 'a', label: 'Alfa', disabled: true },
      { value: 'b', label: 'Beta' },
    ];
    render(<Harness options={options} onChange={onChange} />);
    fireEvent.keyDown(box(), { key: 'ArrowDown' });
    expect(activeText()).toBe('Beta');
    fireEvent.click(screen.getByRole('option', { name: 'Alfa' }));
    expect(onChange).not.toHaveBeenCalled();
    expect(screen.getByRole('option', { name: 'Alfa' }).getAttribute('aria-disabled')).toBe('true');
  });
});
