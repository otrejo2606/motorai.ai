// Declaración mínima para las pruebas que leen hojas de estilo del disco (el proyecto no instala @types/node y
// Vitest entrega vacías las importaciones de CSS, incluso con ?raw).
declare module 'node:fs' {
  export function readFileSync(path: URL, encoding: 'utf8'): string;
}
