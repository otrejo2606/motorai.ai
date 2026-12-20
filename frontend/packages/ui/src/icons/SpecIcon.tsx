import type { ReactNode } from 'react';
import type { BodyType, CabType, CargoBodyType, Drivetrain, VehicleUsage } from '@motoria/api';
import { Glyph, SEAT, SIDE_WHEELS } from './Glyph';

// Iconos de la ficha tecnica (add-caracteristicas-vehiculo, design D7): silueta de cada carroceria, esquema de traccion,
// uso, tipo de cajon y cabina, y un icono por dato de la ficha. Records tipados: un codigo sin icono no compila.

const LOW_WHEELS = SIDE_WHEELS;
const TALL_WHEELS = (
  <>
    <circle cx="7" cy="17" r="2" />
    <circle cx="17" cy="17" r="2" />
  </>
);

const BODY_GLYPHS: Record<BodyType, ReactNode> = {
  SEDAN: (
    <>
      <path d="M5 16H2v-3l3-1 3-4h7l4 4 3 1v3h-3M9 16h6M8 12h11" />
      {LOW_WHEELS}
    </>
  ),
  HATCHBACK: (
    <>
      <path d="M5 16H2v-3l3-1 3-4h9l3 5v3h-1M9 16h6" />
      {LOW_WHEELS}
    </>
  ),
  SUV: (
    <>
      <path d="M5 17H2v-5l2-1 2-5h12l2 5h2v6h-3M9 17h6M6 11h14" />
      {TALL_WHEELS}
    </>
  ),
  CROSSOVER: (
    <>
      <path d="M5 16H2v-3l2-1 3-4h9l3 4 3 1v3h-3M9 16h6M8 6h8" />
      {LOW_WHEELS}
    </>
  ),
  PICKUP: (
    <>
      <path d="M5 17H2v-4l2-1 2-4h6v5h10v4h-3M9 17h6M12 13H4" />
      {TALL_WHEELS}
    </>
  ),
  COUPE: (
    <>
      <path d="M5 16H2v-2l4-1 4-4h5l5 4 2 1v2h-3M9 16h6" />
      {LOW_WHEELS}
    </>
  ),
  CONVERTIBLE: (
    <>
      <path d="M5 16H2v-3l5-1h15v4h-3M9 16h6M9 12l2-4M14 12V9" />
      {LOW_WHEELS}
    </>
  ),
  WAGON: (
    <>
      <path d="M5 16H2v-3l3-1 3-4h12l2 4v4h-3M9 16h6M14 8v4" />
      {LOW_WHEELS}
    </>
  ),
  VAN: (
    <>
      <path d="M5 17H2V8l3-3h15l2 3v9h-3M9 17h6M2 9h6M13 5v12" />
      {TALL_WHEELS}
    </>
  ),
  MINIVAN: (
    <>
      <path d="M5 16H2v-4l4-5h12l3 4 1 1v4h-3M9 16h6M6 11h15" />
      {LOW_WHEELS}
    </>
  ),
  MICROBUS: (
    <>
      <path d="M5 17H2V5h20v12h-3M9 17h6M2 10h20M7 5v5M12 5v5M17 5v5" />
      {TALL_WHEELS}
    </>
  ),
  TRUCK: (
    <>
      <path d="M4 17H2V5h13v12H8M15 8h4l3 4v5h-1M15 17h1" />
      <circle cx="6" cy="17" r="2" />
      <circle cx="18" cy="17" r="2" />
    </>
  ),
  MOTORCYCLE: (
    <>
      <circle cx="5" cy="16" r="3.5" />
      <circle cx="19" cy="16" r="3.5" />
      <path d="M5 16l4-6h5l5 6M10 12h5M14 10l2-4h2" />
    </>
  ),
  OTHER: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .8-1 1.5v.7M12 17v.01" />
    </>
  ),
  // Motos y cuadraciclos (add-motos-cuadraciclos)
  SCOOTER: (
    <>
      <circle cx="5" cy="17" r="2.5" />
      <circle cx="19" cy="17" r="2.5" />
      <path d="M7.5 17h7l3-7h-3M15 6h3l-1.5 4M8 13h6" />
    </>
  ),
  NAKED: (
    <>
      <circle cx="5" cy="16" r="3.5" />
      <circle cx="19" cy="16" r="3.5" />
      <path d="M5 16l4-5h6l4 5M9 11l1-2h4M15 11l2-4" />
    </>
  ),
  SPORT_BIKE: (
    <>
      <circle cx="5" cy="16" r="3.5" />
      <circle cx="19" cy="16" r="3.5" />
      <path d="M5 16l3-6 8-2 3 3-2 5M8 10h5" />
    </>
  ),
  TOURING: (
    <>
      <circle cx="5" cy="16" r="3.5" />
      <circle cx="19" cy="16" r="3.5" />
      <path d="M5 16l4-6h6l4 6M15 10l2-5M3 10h5v3H3z" />
    </>
  ),
  CRUISER: (
    <>
      <circle cx="5" cy="17" r="3" />
      <circle cx="19" cy="17" r="3" />
      <path d="M5 17l5-4h4l5 4M8 13V9M15 13l2-6h2" />
    </>
  ),
  DUAL_SPORT: (
    <>
      <circle cx="5" cy="16" r="3.5" />
      <circle cx="19" cy="16" r="3.5" />
      <path d="M5 16l4-7h5l5 7M14 9l1-4M3 9l3 0" />
    </>
  ),
  ENDURO: (
    <>
      <circle cx="5" cy="17" r="3" />
      <circle cx="19" cy="17" r="3" />
      <path d="M5 17l3-8h7l4 8M15 9l2-4M2 21l3-1 3 1 3-1 3 1 3-1 3 1" />
    </>
  ),
  QUAD: (
    <>
      <circle cx="5" cy="17" r="3" />
      <circle cx="19" cy="17" r="3" />
      <path d="M8 17h8M4 13h16l-2-4H6zM10 9V6h4" />
    </>
  ),
  UTV: (
    <>
      <circle cx="5" cy="17" r="3" />
      <circle cx="19" cy="17" r="3" />
      <path d="M8 17h8M3 13h18M5 13l2-8h10l2 8M12 5v8" />
    </>
  ),
  // Casas rodantes (add-casas-rodantes): autocaravana con capuchina, van con techo elevable y caravana remolcable.
  MOTORHOME: (
    <>
      <path d="M4 17H2V5h18v4M8 17h8M20 17h2v-4l-3-4h-3v8M5 8h4v3H5z" />
      <circle cx="6" cy="17" r="2" />
      <circle cx="18" cy="17" r="2" />
    </>
  ),
  CAMPER_VAN: (
    <>
      <path d="M5 17H2V8l3-3h15l2 3v9h-3M9 17h6M2 10h5M7 5l2-3h7l2 3" />
      {TALL_WHEELS}
    </>
  ),
  CARAVAN: (
    <>
      <path d="M10 16H4V8a3 3 0 0 1 3-3h10a3 3 0 0 1 3 3v8h-6M20 14h3M7 8h4v3H7zM15 8h2v8" />
      <circle cx="12" cy="16" r="2" />
    </>
  ),
};

/** Chasis visto desde arriba; las ruedas con traccion van rellenas. */
function chassis(driven: { front: boolean; rear: boolean }, extra?: ReactNode): ReactNode {
  return (
    <>
      <path d="M6 6h12M6 18h12M12 6v12" />
      <rect x="3" y="4" width="3" height="4" rx="1" fill={driven.front ? 'currentColor' : 'none'} />
      <rect x="18" y="4" width="3" height="4" rx="1" fill={driven.front ? 'currentColor' : 'none'} />
      <rect x="3" y="16" width="3" height="4" rx="1" fill={driven.rear ? 'currentColor' : 'none'} />
      <rect x="18" y="16" width="3" height="4" rx="1" fill={driven.rear ? 'currentColor' : 'none'} />
      {extra}
    </>
  );
}

const DRIVETRAIN_GLYPHS: Record<Drivetrain, ReactNode> = {
  FWD: chassis({ front: true, rear: false }),
  RWD: chassis({ front: false, rear: true }),
  AWD: chassis({ front: true, rear: true }, <circle cx="12" cy="12" r="2.2" />),
  FOUR_WD: chassis({ front: true, rear: true }, <rect x="9.5" y="9.5" width="5" height="5" rx="1" />),
  FOUR_WD_NO_LOW: chassis({ front: true, rear: true }),
};

const USAGE_GLYPHS: Record<VehicleUsage, ReactNode> = {
  PRIVATE: <path d="M3 11l9-7 9 7v9H3zM9 20v-6h6v6" />,
  COMMERCIAL_LIGHT_CARGO: <path d="M3 7l9-4 9 4v10l-9 4-9-4zM3 7l9 4 9-4M12 11v10M7.5 5l9 4" />,
  COMMERCIAL_HEAVY_CARGO: (
    <>
      <rect x="2" y="12" width="9" height="8" rx="1" />
      <rect x="13" y="12" width="9" height="8" rx="1" />
      <rect x="7.5" y="4" width="9" height="8" rx="1" />
    </>
  ),
  PASSENGER_TRANSPORT: (
    <>
      <circle cx="8" cy="7" r="3" />
      <circle cx="17" cy="8" r="2.5" />
      <path d="M2 20a6 6 0 0 1 12 0M14 20a5 5 0 0 1 8-4" />
    </>
  ),
  RENTAL: (
    <>
      <circle cx="7.5" cy="14" r="4" />
      <path d="M11 12l8-8M16 7l2 2M19 4l2 2M5 3h6v4" />
    </>
  ),
};

const CARGO_GLYPHS: Record<CargoBodyType, ReactNode> = {
  OPEN_BED: (
    <>
      <path d="M2 16V9h12v7M14 16V11h4l3 3v2h-2M4 16h1M9 16h6" />
      <circle cx="7" cy="16" r="2" />
      <circle cx="17" cy="16" r="2" />
    </>
  ),
  CLOSED_BOX: (
    <>
      <path d="M4 17H2V4h12v13H9M14 9h4l3 4v4h-2M14 17h1" />
      <circle cx="7" cy="17" r="2" />
      <circle cx="17" cy="17" r="2" />
    </>
  ),
  REFRIGERATED: (
    <>
      <path d="M4 17H2V4h12v13H9M14 9h4l3 4v4h-2M14 17h1M8 6.5v7M5 8.3l6 3.4M5 11.7l6-3.4" />
      <circle cx="7" cy="17" r="2" />
      <circle cx="17" cy="17" r="2" />
    </>
  ),
  INSULATED: (
    <>
      <path d="M4 17H2V4h12v13H9M14 9h4l3 4v4h-2M14 17h1M7 11V7a1 1 0 0 1 2 0v4" />
      <circle cx="8" cy="12.5" r="1.5" />
      <circle cx="7" cy="17" r="2" />
      <circle cx="17" cy="17" r="2" />
    </>
  ),
  FLATBED: (
    <>
      <path d="M2 13h12M2 13v2M14 15V9h4l3 3v3h-2M4 15h1M9 15h5" />
      <circle cx="7" cy="16" r="2" />
      <circle cx="17" cy="16" r="2" />
    </>
  ),
  DUMP: (
    <>
      <path d="M2 11l10-6 2 4-10 6zM6 15l8-3M14 15V9h4l3 3v3h-2" />
      <circle cx="7" cy="17" r="2" />
      <circle cx="17" cy="17" r="2" />
    </>
  ),
  TANKER: (
    <>
      <rect x="2" y="6" width="12" height="8" rx="4" />
      <path d="M14 9h4l3 3v4h-2M4 16h1M9 16h6M8 6V4" />
      <circle cx="7" cy="16.5" r="2" />
      <circle cx="17" cy="16.5" r="2" />
    </>
  ),
  TOW: (
    <>
      <path d="M2 15h11V9h5l3 3v3h-2M4 9l9-5M4 9v6M13 4v4" />
      <path d="M13 8a1.5 1.5 0 1 1-1.5 1.5" />
      <circle cx="6" cy="17" r="2" />
      <circle cx="17" cy="17" r="2" />
    </>
  ),
  CRANE: (
    <>
      <path d="M2 15h12V10h4l3 3v2h-2M5 10l4-7 7 3M16 6v4" />
      <circle cx="5" cy="10" r="1" />
      <circle cx="7" cy="17" r="2" />
      <circle cx="17" cy="17" r="2" />
    </>
  ),
  CHASSIS_CAB: (
    <>
      <path d="M2 14h10M14 16V8h4l3 3v5h-2M2 14v2M14 16h1" />
      <circle cx="7" cy="16" r="2" />
      <circle cx="17" cy="16" r="2" />
    </>
  ),
  NONE: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M5.6 5.6l12.8 12.8" />
    </>
  ),
};

const CAB_GLYPHS: Record<CabType, ReactNode> = {
  SINGLE: (
    <>
      <path d="M4 16H2V9l2-4h6v11h5M10 10H2" />
      <path d="M10 13h12v3h-3" />
      <circle cx="6" cy="16" r="2" />
      <circle cx="17" cy="16" r="2" />
    </>
  ),
  EXTENDED: (
    <>
      <path d="M4 16H2V9l2-4h9v11h2M2 10h11M10 5v5" />
      <path d="M13 13h9v3h-3" />
      <circle cx="6" cy="16" r="2" />
      <circle cx="17" cy="16" r="2" />
    </>
  ),
  DOUBLE: (
    <>
      <path d="M4 16H2V9l2-4h12v11h-1M2 10h14M9 5v11" />
      <path d="M16 13h6v3h-3" />
      <circle cx="6" cy="16" r="2" />
      <circle cx="17" cy="16" r="2" />
    </>
  ),
};

export type SpecField =
  | 'bodyType'
  | 'drivetrain'
  | 'usage'
  | 'cargoBodyType'
  | 'cargoCapacityKg'
  | 'axles'
  | 'cabType'
  | 'doors'
  | 'seats'
  | 'exteriorColor'
  | 'interiorColor'
  | 'engineDisplacementCc'
  | 'cylinders'
  | 'origin'
  | 'electricRangeKm'
  | 'fuel'
  | 'transmission'
  | 'mileage';

const FIELD_GLYPHS: Record<SpecField, ReactNode> = {
  bodyType: BODY_GLYPHS.SEDAN,
  drivetrain: DRIVETRAIN_GLYPHS.FOUR_WD_NO_LOW,
  usage: USAGE_GLYPHS.COMMERCIAL_LIGHT_CARGO,
  cargoBodyType: CARGO_GLYPHS.CLOSED_BOX,
  cargoCapacityKg: <path d="M7 8h10l3 12H4zM9.5 8a2.5 2.5 0 1 1 5 0M9 15h6" />,
  axles: (
    <>
      <path d="M5 8h14M5 16h14M12 8v8" />
      <rect x="2" y="5.5" width="3" height="5" rx="1" />
      <rect x="19" y="5.5" width="3" height="5" rx="1" />
      <rect x="2" y="13.5" width="3" height="5" rx="1" />
      <rect x="19" y="13.5" width="3" height="5" rx="1" />
    </>
  ),
  cabType: CAB_GLYPHS.DOUBLE,
  doors: <path d="M4 21V10l6-7h10v18zM7 11l4-5h6v5zM14 15h2" />,
  seats: SEAT,
  exteriorColor: <path d="M12 3s-6 6.5-6 11a6 6 0 0 0 12 0c0-4.5-6-11-6-11zM9 15a3 3 0 0 0 3 3" />,
  interiorColor: (
    <>
      {SEAT}
      <circle cx="19" cy="5" r="2.5" />
    </>
  ),
  engineDisplacementCc: <path d="M3 10h3V8h4V6h4v2h3l2 2h2v6h-2l-2 2H9l-3-3H3zM6 10v5" />,
  cylinders: (
    <>
      <rect x="7" y="3" width="10" height="9" rx="1.5" />
      <path d="M7 6h10M7 9h10M12 12v4M9 21l3-5 3 5" />
    </>
  ),
  origin: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M3 12h18M12 3a14 14 0 0 1 0 18M12 3a14 14 0 0 0 0 18" />
    </>
  ),
  electricRangeKm: (
    <>
      <rect x="2" y="6" width="16" height="10" rx="2" />
      <path d="M18 9.5h2v3h-2M11 8l-3 4h3l-1 3M2 20h20" />
    </>
  ),
  fuel: <path d="M4 21V5a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v16zM3 21h12M7 7h4M14 10h2a2 2 0 0 1 2 2v4a1.5 1.5 0 0 0 3 0V8l-3-3" />,
  // Odometro: tablero con aguja y el contador de kilometros abajo.
  mileage: (
    <>
      <path d="M3 15a9 9 0 1 1 18 0M12 15l4-5M6.5 9.5l1 1M17.5 9.5l-1 1M12 6v1.5" />
      <rect x="7.5" y="17" width="9" height="4" rx="1" />
      <path d="M10.5 17v4M13.5 17v4" />
    </>
  ),
  transmission: (
    <>
      <path d="M6 5v14M12 5v14M18 5v7H6" />
      <circle cx="6" cy="4" r="1.5" />
      <circle cx="12" cy="4" r="1.5" />
      <circle cx="18" cy="4" r="1.5" />
    </>
  ),
};

interface IconBase {
  size?: number;
  className?: string;
}

export function BodyTypeIcon({ value, size, className }: IconBase & { value: BodyType }) {
  return <Glyph size={size} className={className}>{BODY_GLYPHS[value]}</Glyph>;
}

export function DrivetrainIcon({ value, size, className }: IconBase & { value: Drivetrain }) {
  return <Glyph size={size} className={className}>{DRIVETRAIN_GLYPHS[value]}</Glyph>;
}

export function UsageIcon({ value, size, className }: IconBase & { value: VehicleUsage }) {
  return <Glyph size={size} className={className}>{USAGE_GLYPHS[value]}</Glyph>;
}

export function CargoBodyIcon({ value, size, className }: IconBase & { value: CargoBodyType }) {
  return <Glyph size={size} className={className}>{CARGO_GLYPHS[value]}</Glyph>;
}

export function CabTypeIcon({ value, size, className }: IconBase & { value: CabType }) {
  return <Glyph size={size} className={className}>{CAB_GLYPHS[value]}</Glyph>;
}

/** Icono de un dato de la ficha tecnica (detalle del anuncio y encabezados del formulario). */
export function SpecFieldIcon({ field, size, className }: IconBase & { field: SpecField }) {
  return <Glyph size={size} className={className}>{FIELD_GLYPHS[field]}</Glyph>;
}
