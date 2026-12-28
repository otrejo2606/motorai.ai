/**
 * Ilustración propia (trazo) para clásicos sin fotos todavía. No reemplaza fotos reales: solo evita un hueco vacío.
 * Dos siluetas genéricas: todo terreno y sedán de época.
 */
export function ClassicIllustration({ kind = 'offroad', className }: { kind?: 'offroad' | 'sedan'; className?: string }) {
  return (
    <svg className={className} viewBox="0 0 620 300" role="img" aria-hidden="true" focusable="false">
      <g fill="none" stroke="currentColor" strokeWidth="5" strokeLinejoin="round" strokeLinecap="round">
        {kind === 'offroad' ? (
          <>
            <path d="M40 215 L40 150 L120 150 L150 95 L330 95 L345 150 L560 150 L580 175 L580 215" />
            <path d="M175 110 L170 150 M245 100 L245 150 M320 105 L330 150" />
            <path d="M560 160 L590 160 M40 175 L20 175" />
            <rect x="470" y="120" width="60" height="18" rx="4" />
          </>
        ) : (
          <>
            <path d="M30 210 L30 170 Q40 150 110 145 L170 100 Q190 90 300 90 Q360 90 400 140 L540 150 Q590 158 590 185 L590 210" />
            <path d="M190 105 L180 145 M300 92 L300 145 M395 140 L300 140" />
            <path d="M560 175 L590 175 M30 185 L15 185" />
          </>
        )}
        <path d="M40 215 L95 215 M205 215 L445 215 M555 215 L580 215" />
        <circle cx="150" cy="215" r="52" />
        <circle cx="500" cy="215" r="52" />
        <circle cx="150" cy="215" r="20" />
        <circle cx="500" cy="215" r="20" />
      </g>
    </svg>
  );
}
