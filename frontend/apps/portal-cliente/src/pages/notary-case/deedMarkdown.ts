// Markdown restringido de los borradores (add-modulo-notarios D8), igual que DeedText del backend: «# » titulo,
// «## » subtitulo, «- » punto, **negrita** y *cursiva*. Nunca se interpreta HTML: todo se pinta como texto.

import type { DiffPart } from '@motoria/api';

export type BlockKind = 'HEADING' | 'SUBHEADING' | 'PARAGRAPH' | 'ITEM' | 'SPACE';

export interface DeedBlock {
  kind: BlockKind;
  text: string;
}

export interface DeedSpan {
  text: string;
  bold: boolean;
  italic: boolean;
}

export function deedBlocks(body: string): DeedBlock[] {
  return body
    .replace(/\r\n/g, '\n')
    .split('\n')
    .map((raw): DeedBlock => {
      const line = raw.trim();
      if (line === '') return { kind: 'SPACE', text: '' };
      if (line.startsWith('## ')) return { kind: 'SUBHEADING', text: line.slice(3).trim() };
      if (line.startsWith('# ')) return { kind: 'HEADING', text: line.slice(2).trim() };
      if (line.startsWith('- ')) return { kind: 'ITEM', text: line.slice(2).trim() };
      return { kind: 'PARAGRAPH', text: line };
    })
    .filter((block, index, all) => block.kind !== 'SPACE' || (index > 0 && all[index - 1].kind !== 'SPACE'));
}

export function deedSpans(line: string): DeedSpan[] {
  const spans: DeedSpan[] = [];
  let current = '';
  let bold = false;
  let italic = false;
  const flush = () => {
    if (current) spans.push({ text: current, bold, italic });
    current = '';
  };
  for (let index = 0; index < line.length; ) {
    if (line.startsWith('**', index)) {
      flush();
      bold = !bold;
      index += 2;
    } else if (line[index] === '*') {
      flush();
      italic = !italic;
      index += 1;
    } else {
      current += line[index];
      index += 1;
    }
  }
  flush();
  return spans;
}

/** Texto sin marcas para comparar versiones: se quitan «#», «- », «**» y «*» al inicio de linea y en el texto. */
export function plainText(body: string): string {
  return deedBlocks(body)
    .map((block) => block.text.replace(/\*\*|\*/g, ''))
    .join('\n');
}

/** Variables sin dato que el servidor dejo como «[clave pendiente]». */
export function pendingMarkers(body: string): string[] {
  const found = new Set<string>();
  for (const match of body.matchAll(/\[([a-z_]+(?:\.[a-z_]+)?) pendiente\]/g)) {
    found.add(match[1]);
  }
  return [...found];
}

/** Partes de una diferencia sin marcas de Markdown, para mostrar en linea. */
export function cleanDiff(parts: DiffPart[]): DiffPart[] {
  return parts
    .map((part) => ({
      op: part.op,
      text: part.text
        .replace(/\*\*|\*/g, '')
        .replace(/(^|\n)#{1,2} /g, '$1')
        .replace(/(^|\n)- /g, '$1• '),
    }))
    .filter((part) => part.text !== '');
}

/** Cuenta los cambios (palabras agregadas o quitadas) para el resumen «3 cambios». */
export function changeCount(parts: DiffPart[]): number {
  return parts.filter((part) => part.op !== 'SAME' && part.text.trim() !== '').length;
}
