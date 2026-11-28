import type { ReactNode } from 'react';

export interface GlyphProps {
  children: ReactNode;
  size?: number;
  className?: string;
}

/**
 * Marco comun de los iconos propios (add-caracteristicas-vehiculo, design D7): SVG de trazo 24x24 con currentColor,
 * decorativo (aria-hidden): el texto visible al lado es el que nombra la caracteristica.
 */
export function Glyph({ children, size = 24, className }: GlyphProps) {
  return (
    <svg
      className={['m-icon', className].filter(Boolean).join(' ')}
      viewBox="0 0 24 24"
      width={size}
      height={size}
      fill="none"
      stroke="currentColor"
      strokeWidth={1.75}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
    >
      {children}
    </svg>
  );
}

/** Asiento visto de lado (base de varios iconos de confort). */
export const SEAT = <path d="M7 3h3a1 1 0 0 1 1 1v9h5a2 2 0 0 1 2 2v2H8a2 2 0 0 1-2-2V4a1 1 0 0 1 1-1zM9 17v4M16 17v4" />;

/** Volante con cubo y tres radios. */
export const STEERING = (
  <>
    <circle cx="12" cy="12" r="8.5" />
    <circle cx="12" cy="12" r="2.2" />
    <path d="M3.5 11h6.3M14.2 11h6.3M12 14.2v6.3" />
  </>
);

/** Ruedas de una silueta lateral. */
export const SIDE_WHEELS = (
  <>
    <circle cx="7" cy="16" r="2" />
    <circle cx="17" cy="16" r="2" />
  </>
);

/** Faro visto de frente (base de los iconos de luces). */
export const LAMP = <path d="M9 5C5 5 3 8 3 12s2 7 6 7z" />;
