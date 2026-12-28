/**
 * Posicion (0 a 100) del precio en la barra del precio justo. La barra va de low − ancho a high + ancho, asi el rango
 * justo ocupa el tercio central; el marcador se limita a 2–98 para que se vea siempre.
 */
export function fairPricePosition(price: number, low: number, high: number): number {
  const width = Math.max(high - low, Math.abs(high) * 0.02, 1);
  const start = low - width;
  const span = width * 3;
  const percent = ((price - start) / span) * 100;
  return Math.min(98, Math.max(2, Math.round(percent * 10) / 10));
}
