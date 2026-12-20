/** Hasta dos iniciales para el avatar: nombre y primer apellido, o las dos primeras letras de un correo. */
export function initialsOf(value: string): string {
  const clean = value.trim();
  if (!clean) return '?';
  const base = clean.includes('@') ? clean.split('@')[0] : clean;
  const words = base.split(/[\s._-]+/).filter(Boolean);
  if (words.length >= 2) return (words[0][0] + words[1][0]).toUpperCase();
  return base.slice(0, 2).toUpperCase();
}
