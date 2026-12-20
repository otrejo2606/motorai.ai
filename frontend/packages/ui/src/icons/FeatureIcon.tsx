import type { ReactNode } from 'react';
import type { VehicleFeature, VehicleFeatureCategory } from '@motoria/api';
import { Glyph, LAMP, SEAT, SIDE_WHEELS, STEERING } from './Glyph';

// Un glifo propio por caracteristica (add-caracteristicas-vehiculo, design D7). El Record tipado hace que el typecheck
// falle si se agrega un codigo al catalogo de @motoria/api sin dibujar su icono.

const FEATURE_GLYPHS: Record<VehicleFeature, ReactNode> = {
  // Confort
  AIR_CONDITIONING: <path d="M12 3v18M4.2 7.5l15.6 9M4.2 16.5l15.6-9M9.5 4.5 12 7l2.5-2.5M9.5 19.5 12 17l2.5 2.5" />,
  AUTOMATIC_CLIMATE_CONTROL: (
    <>
      <path d="M8 14V5a2 2 0 0 1 4 0v9" />
      <circle cx="10" cy="17" r="3" />
      <path d="M15 12l2.5-7 2.5 7M15.9 9.8h3.2" />
    </>
  ),
  DUAL_ZONE_CLIMATE_CONTROL: (
    <>
      <path d="M5 13V6a1.5 1.5 0 0 1 3 0v7M16 13V6a1.5 1.5 0 0 1 3 0v7M12 3v18" />
      <circle cx="6.5" cy="15.5" r="2.5" />
      <circle cx="17.5" cy="15.5" r="2.5" />
    </>
  ),
  POWER_WINDOWS: <path d="M3 20V10l6-6h12v16zM6 11l4-4h8v4zM12 14v4M10.5 15.5 12 14l1.5 1.5" />,
  POWER_MIRRORS: <path d="M3 7h9a3 3 0 0 1 3 3v2a3 3 0 0 1-3 3H5a2 2 0 0 1-2-2zM15 11h3v6M9 8.5 7.5 11h3L9 13.5" />,
  POWER_FOLDING_MIRRORS: <path d="M3 8h7a3 3 0 0 1 3 3v1a3 3 0 0 1-3 3H5a2 2 0 0 1-2-2zM16 6a7 7 0 0 1 3.5 7.5M17.5 12.5l2 1.5 1.5-2" />,
  CENTRAL_LOCKING: (
    <>
      <rect x="5" y="11" width="14" height="9" rx="2" />
      <path d="M8 11V8a4 4 0 0 1 8 0v3M12 15v2" />
    </>
  ),
  KEYLESS_ENTRY: (
    <>
      <rect x="3" y="8" width="8" height="13" rx="3" />
      <path d="M7 12v.01M7 16v.01M15 9a4 4 0 0 1 0 6M18 6.5a8 8 0 0 1 0 11" />
    </>
  ),
  PUSH_BUTTON_START: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M12 7v5M8.8 9.2a4.5 4.5 0 1 0 6.4 0" />
    </>
  ),
  REMOTE_START: (
    <>
      <rect x="3" y="3" width="9" height="18" rx="2" />
      <path d="M7 18h1M15.5 9a4 4 0 0 1 0 6M18.5 6a8 8 0 0 1 0 12" />
    </>
  ),
  CRUISE_CONTROL: (
    <>
      <path d="M4 17a8 8 0 1 1 16 0M12 15l4-5M6 17h12" />
      <circle cx="12" cy="15" r="1" />
    </>
  ),
  MULTIFUNCTION_STEERING_WHEEL: (
    <>
      {STEERING}
      <path d="M6.5 14.5v.01M17.5 14.5v.01" />
    </>
  ),
  ADJUSTABLE_STEERING_WHEEL: (
    <>
      <circle cx="10" cy="13" r="7" />
      <circle cx="10" cy="13" r="2" />
      <path d="M3 12h5M12 12h5M10 15v5M20 3v9M18.5 4.5 20 3l1.5 1.5M18.5 10.5 20 12l1.5-1.5" />
    </>
  ),
  POWER_SEATS: (
    <>
      {SEAT}
      <path d="M19 2l-2 4h3l-2 4" />
    </>
  ),
  HEATED_SEATS: (
    <>
      {SEAT}
      <path d="M16 3c1 1 1 2 0 3s-1 2 0 3M19.5 3c1 1 1 2 0 3s-1 2 0 3" />
    </>
  ),
  VENTILATED_SEATS: (
    <>
      {SEAT}
      <path d="M14 5h5a1.5 1.5 0 1 0-1.5-1.5M14 9h7a1.5 1.5 0 1 1-1.5 1.5" />
    </>
  ),
  MEMORY_SEATS: (
    <>
      {SEAT}
      <circle cx="18.5" cy="6" r="3.5" />
      <path d="M17 7.5v-3l1.5 2 1.5-2v3" />
    </>
  ),
  LEATHER_UPHOLSTERY: (
    <>
      {SEAT}
      <path d="M8.5 5v7.5h7" strokeDasharray="1.2 1.8" />
    </>
  ),
  SUNROOF: (
    <>
      <rect x="5" y="2" width="14" height="20" rx="5" />
      <rect x="8.5" y="6.5" width="7" height="5" rx="1" />
      <path d="M12 15v3" />
    </>
  ),
  PANORAMIC_ROOF: (
    <>
      <rect x="5" y="2" width="14" height="20" rx="5" />
      <rect x="8" y="5" width="8" height="14" rx="1.5" />
      <path d="M8 12h8" />
    </>
  ),
  POWER_TAILGATE: <path d="M4 21v-6l2-4h12l2 4v6zM6 11l2-6h8l2 6M12 2v5M10.5 3.5 12 2l1.5 1.5M7 17h2M15 17h2" />,
  SUN_SHADES: (
    <>
      <rect x="4" y="4" width="16" height="16" rx="2" />
      <path d="M4 8h16M4 11h16M4 14h16M12 14v3" />
      <circle cx="12" cy="18" r=".6" />
    </>
  ),
  // Desempanador trasero: luneta con las lineas de la resistencia y tres ondas de calor.
  REAR_DEFROSTER: (
    <>
      <path d="M3 13l2-6h14l2 6z" />
      <path d="M6.5 9.5h11M5.5 11.5h13M8 16c1 1 1 2 0 3M12 16c1 1 1 2 0 3M16 16c1 1 1 2 0 3" />
    </>
  ),
  // Tecnologia
  RADIO: (
    <>
      <rect x="3" y="8" width="18" height="12" rx="2" />
      <circle cx="8.5" cy="14" r="2.5" />
      <path d="M7 8l10-5M14 12h4M14 16h4" />
    </>
  ),
  TOUCHSCREEN: (
    <>
      <rect x="3" y="3" width="18" height="12" rx="2" />
      <path d="M8 21h8M12 15v6M13 7v4l1.5-1 1.5 2" />
    </>
  ),
  APPLE_CARPLAY: (
    <>
      <rect x="3" y="3" width="18" height="14" rx="3" />
      <rect x="7" y="6.5" width="3.5" height="3" rx=".8" />
      <rect x="13.5" y="6.5" width="3.5" height="3" rx=".8" />
      <rect x="7" y="11" width="3.5" height="3" rx=".8" />
      <rect x="13.5" y="11" width="3.5" height="3" rx=".8" />
      <path d="M9 21h6" />
    </>
  ),
  ANDROID_AUTO: (
    <>
      <rect x="3" y="3" width="18" height="14" rx="3" />
      <path d="M12 6l4 8-4-2-4 2zM9 21h6" />
    </>
  ),
  BLUETOOTH: <path d="M7 7l10 10-5 4V3l5 4L7 17" />,
  USB_PORTS: (
    <>
      <path d="M12 3v15M10 6l2-3 2 3M12 14l-4-3V9M12 12l4-3V7" />
      <circle cx="12" cy="19.5" r="1.5" />
      <circle cx="8" cy="8" r="1" />
      <rect x="15" y="5" width="2" height="2" />
    </>
  ),
  GPS_NAVIGATION: (
    <>
      <path d="M12 21s-6-5.5-6-10a6 6 0 0 1 12 0c0 4.5-6 10-6 10z" />
      <circle cx="12" cy="11" r="2" />
    </>
  ),
  PREMIUM_SOUND: <path d="M4 9h4l5-4v14l-5-4H4zM16 9a4 4 0 0 1 0 6M19 6a8 8 0 0 1 0 12" />,
  WIRELESS_CHARGER: (
    <>
      <rect x="8" y="2" width="8" height="12" rx="2" />
      <path d="M4 19h16M6 22h12M8.5 16.5a5 5 0 0 1 7 0" />
    </>
  ),
  DIGITAL_CLUSTER: (
    <>
      <rect x="2" y="6" width="20" height="12" rx="3" />
      <circle cx="8" cy="12" r="3" />
      <circle cx="16" cy="12" r="3" />
      <path d="M8 12l1.5-1.5M16 12l-1.5-1.5" />
    </>
  ),
  HEAD_UP_DISPLAY: <path d="M3 6h18l-2 10H5zM9 10h6M10 12.5h4M12 16v5M9 21h6" />,
  ONBOARD_WIFI: (
    <>
      <path d="M2 9a15 15 0 0 1 20 0M5 12.5a10 10 0 0 1 14 0M8.5 16a5 5 0 0 1 7 0" />
      <circle cx="12" cy="19.5" r="1" />
    </>
  ),
  REAR_SCREENS: (
    <>
      <rect x="4" y="3" width="16" height="12" rx="3" />
      <rect x="7" y="6" width="10" height="6" rx="1" />
      <path d="M9 15v6M15 15v6" />
    </>
  ),
  // Computadora de viaje: pantalla pequena con una barra de consumo y un marcador de distancia.
  TRIP_COMPUTER: (
    <>
      <rect x="3" y="5" width="18" height="12" rx="2" />
      <path d="M6 13h5M6 10h3M14 9h4v5h-4zM9 20h6M12 17v3" />
    </>
  ),
  // Seguridad
  FRONT_AIRBAGS: (
    <>
      <circle cx="6" cy="5" r="2" />
      <path d="M6 8v6l3 6M6 11l4 1" />
      <circle cx="16" cy="11" r="5" />
    </>
  ),
  SIDE_AIRBAGS: (
    <>
      <circle cx="15" cy="5" r="2" />
      <path d="M15 8v6l-2 6M15 11l3 2" />
      <path d="M6 4c-3 4-3 12 0 16M9 4c2 4 2 12 0 16" />
    </>
  ),
  CURTAIN_AIRBAGS: (
    <>
      <path d="M3 9l4-5h14v6H3z" />
      <path d="M4 13c1.5 2 3.5 2 5 0s3.5-2 5 0 3.5 2 5 0" />
      <path d="M4 17c1.5 2 3.5 2 5 0s3.5-2 5 0 3.5 2 5 0" />
    </>
  ),
  ABS_BRAKES: (
    <>
      <circle cx="12" cy="12" r="6.5" />
      <circle cx="12" cy="12" r="2.5" />
      <path d="M3 8a10 10 0 0 0 0 8M21 8a10 10 0 0 1 0 8" />
    </>
  ),
  STABILITY_CONTROL: (
    <>
      <path d="M5 13l2-5h10l2 5v3H5zM8 16v1M16 16v1" />
      <path d="M5 21c1.5-1.5 3 1.5 4.5 0M14.5 21c1.5-1.5 3 1.5 4.5 0" />
    </>
  ),
  TRACTION_CONTROL: (
    <>
      <circle cx="12" cy="10" r="6.5" />
      <circle cx="12" cy="10" r="2" />
      <path d="M3 18h18M6 22l2-3M11 22l2-3M16 22l2-3" />
    </>
  ),
  HILL_START_ASSIST: (
    <>
      <path d="M2 20L22 8v12z" />
      <path d="M7 13.5l8-4.8v-2.4l-2-.6-6 3.6z" />
      <circle cx="8.5" cy="15" r="1.3" />
      <circle cx="14.5" cy="11.4" r="1.3" />
    </>
  ),
  // Control de descenso: pendiente que baja hacia la derecha y flecha de velocidad contenida.
  HILL_DESCENT_CONTROL: (
    <>
      <path d="M2 8l20 12H2z" />
      <path d="M14 5h6M17 5v5M15 8l2 2 2-2" />
    </>
  ),
  ALARM: <path d="M6 16v-5a6 6 0 0 1 12 0v5l2 2H4zM10 21h4M3 6l2 1.5M21 6l-2 1.5M12 2v1" />,
  IMMOBILIZER: (
    <>
      <circle cx="7.5" cy="12" r="3.5" />
      <path d="M11 12h10M18 12v3M21 12v2M3 3l18 18" />
    </>
  ),
  ISOFIX: <path d="M8 3h6a3 3 0 0 1 3 3v8H7V4a1 1 0 0 1 1-1zM5 14h14v4H5zM8 18v3M16 18v3M6 21h4M14 21h4" />,
  TIRE_PRESSURE_MONITOR: <path d="M6 5C3 9 3 15 6 19h12c3-4 3-10 0-14M4 21h2M18 21h2M12 8v5M12 16v.01" />,
  // Asistencia a la conduccion
  REAR_CAMERA: <path d="M3 7h11a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H3zM16 10.5l5-3v9l-5-3M7 12h3" />,
  CAMERA_360: (
    <>
      <path d="M4 12a8 8 0 1 0 2.3-5.7M4 3v4h4" />
      <rect x="8.5" y="10" width="7" height="5" rx="1" />
      <circle cx="12" cy="12.5" r="1.2" />
    </>
  ),
  REAR_PARKING_SENSORS: <path d="M5 3h14v7a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2zM8 8h8M7.5 15.5a6 6 0 0 0 9 0M5 18.5a10 10 0 0 0 14 0" />,
  FRONT_PARKING_SENSORS: <path d="M5 21v-7a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v7M8 16h8M7.5 8.5a6 6 0 0 1 9 0M5 5.5a10 10 0 0 1 14 0" />,
  BLIND_SPOT_MONITOR: (
    <>
      <rect x="3" y="3" width="7" height="11" rx="2" />
      <rect x="14" y="10" width="7" height="11" rx="2" />
      <path d="M11.5 15.5l2-2M10 9.5l1.5 1" strokeDasharray="1 1.5" />
      <path d="M17.5 3l2.5 4h-5z" />
    </>
  ),
  LANE_DEPARTURE_WARNING: <path d="M4 21L8 3M20 21L16 3M12 3v3M12 9v3M10 19l5-6M13 13h2v2" />,
  LANE_KEEP_ASSIST: (
    <>
      <path d="M4 21L8 3M20 21L16 3" />
      <rect x="10" y="12" width="4" height="6" rx="1" />
      <path d="M8.5 8l2 1-2 1M15.5 8l-2 1 2 1" />
    </>
  ),
  AUTOMATIC_EMERGENCY_BRAKING: <path d="M2 19v-4l2-4h8l2 4v4zM5 19v1M11 19v1M19 4v16M22 4v16M8 3v4M8 9v.01" />,
  REAR_CROSS_TRAFFIC_ALERT: (
    <>
      <rect x="9" y="2" width="6" height="10" rx="2" />
      <path d="M3 18h6M5 16l-2 2 2 2M21 18h-6M19 16l2 2-2 2M12 14v2" />
    </>
  ),
  PARK_ASSIST: (
    <>
      <rect x="4" y="4" width="16" height="16" rx="3" />
      <path d="M9 17V7h4a3 3 0 0 1 0 6H9" />
    </>
  ),
  ADAPTIVE_CRUISE_CONTROL: (
    <>
      <path d="M2 20a7 7 0 0 1 14 0M9 20l3-3" />
      <rect x="15" y="3" width="6" height="6" rx="1.5" />
      <path d="M14 12h7M16 14.5h5" />
    </>
  ),
  AUTO_HIGH_BEAMS: (
    <>
      {LAMP}
      <path d="M13 7h8M13 12h8M13 17h8M17 3l-2 2M17 21l-2-2" />
    </>
  ),
  RAIN_SENSOR: (
    <path d="M8 3s-3 4-3 6a3 3 0 0 0 6 0c0-2-3-6-3-6zM16 8s-3 4-3 6a3 3 0 0 0 6 0c0-2-3-6-3-6zM3 21l7-5" />
  ),
  AUTO_HEADLIGHTS: (
    <>
      {LAMP}
      <path d="M13 19l3.5-10 3.5 10M14.2 15.5h4.6" />
    </>
  ),
  // Exterior
  ALLOY_WHEELS: (
    <>
      <circle cx="12" cy="12" r="9" />
      <circle cx="12" cy="12" r="2" />
      <path d="M12 10V3.5M13.9 11.4l6.2-2M13.2 13.6l3.8 5.3M10.8 13.6 7 18.9M10.1 11.4l-6.2-2" />
    </>
  ),
  LED_LIGHTS: <path d="M3 9c4-3 14-3 18 0v4c-4 3-14 3-18 0zM7 11h.01M10 11h.01M14 11h.01M17 11h.01M6 19h12" />,
  XENON_HEADLIGHTS: (
    <>
      <circle cx="12" cy="10" r="4" />
      <path d="M12 2v2M4.9 4.9l1.4 1.4M2 10h2M20 10h2M17.7 6.3l1.4-1.4M10 16h4M10.5 19h3" />
    </>
  ),
  FOG_LIGHTS: (
    <>
      {LAMP}
      <path d="M13 8l7-2M13 12h7M13 16l7 2M16.5 4c-1 2 1 3 0 5s1 3 0 5 1 3 0 5" />
    </>
  ),
  TINTED_WINDOWS: <path d="M3 18V9l5-5h13v14zM8 16l7-7M12 16l6-6M16 16l3-3M6 13l4-4" />,
  ROOF_RAILS: (
    <>
      <path d="M5 16H2v-3l3-4h11l4 4h2v3h-3M9 16h6M5 5h12M7 5v4M15 5v4" />
      {SIDE_WHEELS}
    </>
  ),
  SIDE_STEPS: (
    <>
      <path d="M5 15H2v-3l3-4h11l4 4h2v3h-3M9 15h6M4 20h16M8 17v3M16 17v3" />
      <circle cx="7" cy="15" r="2" />
      <circle cx="17" cy="15" r="2" />
    </>
  ),
  TOW_HITCH: (
    <>
      <circle cx="17" cy="7" r="3" />
      <path d="M17 10v4H4M4 10v8M8 14v4" />
    </>
  ),
  BEDLINER: (
    <>
      <rect x="5" y="3" width="14" height="18" rx="2" />
      <path d="M9 6v12M12 6v12M15 6v12" />
    </>
  ),
  BED_COVER: (
    <>
      <path d="M5 17H2v-4l2-1h4l2-4h4v4h8v5h-3M9 17h6M14 10.5h8" />
      <circle cx="7" cy="17" r="2" />
      <circle cx="17" cy="17" r="2" />
    </>
  ),
  SPOILER: (
    <>
      <path d="M5 17H2v-3l4-4h8l4 4h4v3h-3M9 17h6M14 6h8M18 6v4" />
      <circle cx="7" cy="17" r="2" />
      <circle cx="17" cy="17" r="2" />
    </>
  ),
  SPARE_TIRE: (
    <>
      <rect x="2" y="4" width="9" height="16" rx="2" />
      <circle cx="15.5" cy="12" r="6" />
      <circle cx="15.5" cy="12" r="2.5" />
    </>
  ),
  // Mecanica
  DIFFERENTIAL_LOCK: (
    <>
      <circle cx="12" cy="14" r="3.5" />
      <path d="M2 14h6.5M15.5 14H22M2 10v8M22 10v8M10 6V5a2 2 0 0 1 4 0v1" />
      <rect x="9" y="6" width="6" height="4" rx="1" />
    </>
  ),
  DRIVE_MODES: (
    <>
      <circle cx="12" cy="14" r="5.5" />
      <path d="M12 14v-4M4.5 8v.01M12 4v.01M19.5 8v.01M7 20h10" />
    </>
  ),
  PADDLE_SHIFTERS: (
    <>
      <circle cx="12" cy="12" r="6" />
      <circle cx="12" cy="12" r="1.5" />
      <rect x="1.5" y="8" width="3" height="8" rx="1" />
      <rect x="19.5" y="8" width="3" height="8" rx="1" />
    </>
  ),
  SPORT_SUSPENSION: <path d="M12 2v2M8 4h8M8 4l8 3-8 3 8 3-8 3 8 3M8 19h8M12 19v3" />,
  TURBO: <path d="M14 12a2 2 0 1 1-2-2M12 6a6 6 0 1 0 6 6M18 12V4h3M12 6V3" />,
  POWER_STEERING: (
    <>
      <circle cx="10" cy="12" r="7" />
      <circle cx="10" cy="12" r="2" />
      <path d="M3 12h5M12 12h5M10 14v5M20 3s-2 2.5-2 4a2 2 0 0 0 4 0c0-1.5-2-4-2-4z" />
    </>
  ),
  // Comercial
  REFRIGERATION_UNIT_WORKING: (
    <>
      <rect x="2" y="7" width="14" height="11" rx="1" />
      <path d="M9 9.5v6M6.4 11l5.2 3M6.4 14l5.2-3M16 9h3v6h-3M20.5 10.5v3" />
    </>
  ),
  HYDRAULIC_LIFTGATE: (
    <>
      <rect x="3" y="3" width="13" height="11" rx="1" />
      <path d="M2 20h16M5 14v6M14 14v6M21 11v9M19.5 12.5 21 11l1.5 1.5" />
    </>
  ),
  TACHOGRAPH: (
    <>
      <circle cx="12" cy="12" r="8.5" />
      <path d="M12 7v5h4M12 3.5v1M20.5 12h-1M12 20.5v-1M3.5 12h1M7 16.5l2-2" />
    </>
  ),
  CARGO_TARP: <path d="M2 18h20M4 18v-8c3-3.5 13-3.5 16 0v8M8 18V8M12 18V7M16 18V8" />,
  BRANDING_READY: (
    <>
      <rect x="2" y="6" width="13" height="10" rx="1" />
      <path d="M5 11h7M21 3l-5 5M16 8c-1.6-.6-3 .8-2.2 2.6 1.8.8 3.2-.6 2.2-2.6" />
      <circle cx="5.5" cy="18.5" r="1.5" />
      <circle cx="11.5" cy="18.5" r="1.5" />
    </>
  ),
  // Electrico
  DC_FAST_CHARGING: <path d="M6 3v4M12 3v4M4 7h10v4a5 5 0 0 1-10 0zM9 16v5M20 5l-2 4h3l-2 4M17 17l-1 2h2l-1 2" />,
  HOME_CHARGER_INCLUDED: <path d="M3 11l9-7 9 7v9H3zM13 9l-3 5h4l-3 5" />,
  BATTERY_WARRANTY: (
    <>
      <rect x="2" y="7" width="15" height="10" rx="2" />
      <path d="M17 10h2v4h-2M6 12l2.5 2.5L13 10M21 5v.01M21 19v.01" />
    </>
  ),
  // Extras y accesorios (design D25). SIDE_STEPS, TOW_HITCH, BEDLINER y BED_COVER se pasaron a esta categoria y
  // conservan su glifo de arriba.
  // Todoterreno
  SNORKEL: (
    <>
      <path d="M4 17H2v-4l3-4h9l3 4h1v4h-2M8 17h6" />
      <path d="M18 13V4h3v2" />
      <circle cx="6" cy="17" r="2" />
      <circle cx="16" cy="17" r="2" />
    </>
  ),
  WINCH: (
    <>
      <rect x="3" y="8" width="10" height="8" rx="2" />
      <path d="M6 8v8M10 8v8M13 12h6v3a2 2 0 1 1-3 1.7" />
    </>
  ),
  LIFT_KIT: <path d="M7 20h10M8 17l8-2-8-2 8-2-8-2 8-2M12 2v4M10 4l2-2 2 2" />,
  ALL_TERRAIN_TIRES: (
    <>
      <circle cx="12" cy="12" r="9" />
      <circle cx="12" cy="12" r="4" />
      <path d="M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6 7 7M17 17l1.4 1.4M5.6 18.4 7 17M17 7l1.4-1.4" />
    </>
  ),
  REINFORCED_BUMPER: (
    <>
      <path d="M2 10h20v5H2zM5 15v3M19 15v3M7 10V7h10v3" />
      <circle cx="12" cy="12.5" r="1" />
    </>
  ),
  BULL_BAR: <path d="M5 20V8a3 3 0 0 1 3-3h8a3 3 0 0 1 3 3v12M5 12h14M5 16h14M9 5v15M15 5v15" />,
  SKID_PLATES: <path d="M4 12H2V9l3-4h11l4 4h2v3h-2M8 12h8M3 16h18l-2 4H5z" />,
  ROOF_RACK: (
    <>
      <path d="M5 18H2v-3l3-4h11l4 4h2v3h-3M9 18h6M5 4h14v4H5zM9 4v4M14 4v4" />
      <circle cx="7" cy="18" r="2" />
      <circle cx="17" cy="18" r="2" />
    </>
  ),
  LED_LIGHT_BAR: (
    <>
      <rect x="2" y="9" width="20" height="6" rx="2" />
      <path d="M7 9v6M12 9v6M17 9v6M5 5l1 2M12 4v2M19 5l-1 2" />
    </>
  ),
  AUXILIARY_LIGHTS: (
    <>
      <circle cx="7" cy="11" r="4" />
      <circle cx="17" cy="11" r="4" />
      <path d="M7 15v4M17 15v4M5 19h14" />
    </>
  ),
  ONBOARD_AIR_COMPRESSOR: (
    <>
      <circle cx="9" cy="11" r="6" />
      <path d="M9 11l3-3M15 11h3a3 3 0 0 1 0 6h-2v3" />
    </>
  ),
  AUXILIARY_FUEL_TANK: <path d="M6 5h9l4 4v11H6zM9 5V3h4M10 11l5 5M15 11l-5 5" />,
  SIDE_AWNING: <path d="M3 18v-4l2-3h8l2 3v4M7 18h4M13 6h9l-2 4h-7zM20 10v10" />,
  ROOFTOP_TENT: (
    <>
      <path d="M5 19H2v-3l3-4h11l4 4h2v3h-3M9 19h6M6 10l5-6 5 6zM11 4v6" />
      <circle cx="7" cy="19" r="2" />
      <circle cx="17" cy="19" r="2" />
    </>
  ),
  ROLL_BAR: (
    <>
      <path d="M4 17H2v-4h20v4h-2M8 17h8M9 13V8a3 3 0 0 1 6 0v5" />
      <circle cx="6" cy="17" r="2" />
      <circle cx="18" cy="17" r="2" />
    </>
  ),
  FENDER_FLARES: (
    <>
      <circle cx="12" cy="15" r="4" />
      <path d="M4 15a8 8 0 0 1 16 0M2 15h3M19 15h3" />
    </>
  ),
  BIKE_RACK: (
    <>
      <circle cx="6" cy="16" r="4" />
      <circle cx="18" cy="16" r="4" />
      <path d="M6 16l4-7h5l3 7M10 9l2 7H6M13 6h3" />
    </>
  ),
  // Sonido (la planta es el amplificador)
  AMPLIFIER: (
    <>
      <rect x="2" y="7" width="20" height="10" rx="2" />
      <path d="M6 7v10M9 7v10M12 7v10" />
      <circle cx="17" cy="12" r="2" />
    </>
  ),
  SUBWOOFER: (
    <>
      <circle cx="12" cy="12" r="9" />
      <circle cx="12" cy="12" r="5" />
      <circle cx="12" cy="12" r="1.5" />
    </>
  ),
  SPEAKER_BOX: (
    <>
      <path d="M3 6h18v13H3z" />
      <circle cx="10" cy="12.5" r="4" />
      <path d="M17 9v.01M17 16h1" />
    </>
  ),
  UPGRADED_SPEAKERS: (
    <>
      <rect x="6" y="2" width="12" height="20" rx="2" />
      <circle cx="12" cy="7" r="2" />
      <circle cx="12" cy="15" r="4" />
    </>
  ),
  SOUND_PROCESSOR: <path d="M5 3v18M12 3v18M19 3v18M3 14h4M10 8h4M17 16h4" />,
  // Estetica y desempeno
  PERFORMANCE_EXHAUST: (
    <>
      <path d="M2 10h12M2 15h12M20 7c1 1-1 2 0 3M20 13c1 1-1 2 0 3" />
      <ellipse cx="16" cy="10" rx="2" ry="2.5" />
      <ellipse cx="16" cy="15" rx="2" ry="2.5" />
    </>
  ),
  COLD_AIR_INTAKE: <path d="M10 8l8-3v14l-8-3zM10 10H4M10 14H4M13 7v10M16 6v12" />,
  ECU_TUNE: (
    <>
      <rect x="6" y="6" width="12" height="12" rx="2" />
      <path d="M9 2v4M15 2v4M9 18v4M15 18v4M2 9h4M2 15h4M18 9h4M18 15h4M13 8l-3 4h4l-3 4" />
    </>
  ),
  BODY_KIT: (
    <>
      <path d="M5 15H2v-3l4-4h9l5 4h2v3h-3M9 15h6M2 19h20M4 17l1 2M20 17l-1 2" />
      <circle cx="7" cy="15" r="2" />
      <circle cx="17" cy="15" r="2" />
    </>
  ),
  PAINT_PROTECTION_FILM: (
    <path d="M3 14v-3l3-4h7l3 4M3 14h9M5 14v2M17 11l4 1.5v3c0 2.5-1.8 4.3-4 5-2.2-.7-4-2.5-4-5v-3z" />
  ),
  CERAMIC_COATING: <path d="M10 3c3 4 6 7 6 11a6 6 0 0 1-12 0c0-4 3-7 6-11zM19 3v4M17 5h4M8 15a2 2 0 0 0 2 2" />,
  SECURITY_FILM: <path d="M3 19V9l5-5h13v15zM12 8l-1 4 3 1-2 4M11 12l-4 1M14 13l4-2" />,
  // Seguridad y otros
  DASHCAM: (
    <>
      <rect x="4" y="9" width="12" height="9" rx="2" />
      <circle cx="10" cy="13.5" r="2.5" />
      <path d="M16 12l4-2v7l-4-2M10 9V4h8" />
    </>
  ),
  GPS_TRACKER: (
    <>
      <rect x="4" y="9" width="10" height="12" rx="2" />
      <circle cx="9" cy="15" r="2" />
      <path d="M16 7a4 4 0 0 1 2 2M17 3a8 8 0 0 1 4 4" />
    </>
  ),
  SEAT_COVERS: (
    <>
      {SEAT}
      <path d="M5 2h7v12h6" />
    </>
  ),
  RUBBER_FLOOR_MATS: <path d="M6 3h12l2 18H4zM9 7h6M8.6 11h6.8M8.2 15h7.6" />,
  // Motos y cuadraciclos (add-motos-cuadraciclos)
  WINDSHIELD: <path d="M6 20h12M8 20l-2-9c3-5 9-5 12 0l-2 9M9 13c2-2 4-2 6 0" />,
  HEATED_GRIPS: (
    <>
      <path d="M3 12h18M6 10h5v4H6zM13 10h5v4h-5z" />
      <path d="M8 4c1 1 1 2 0 3M12 4c1 1 1 2 0 3M16 4c1 1 1 2 0 3" />
    </>
  ),
  PASSENGER_BACKREST: <path d="M15 3h3v11h-3zM4 14h14M6 14v4M16 14v4" />,
  UNDERSEAT_STORAGE: <path d="M4 9h16v10H4zM3 6h18M10 13h4" />,
  CENTER_STAND: (
    <>
      <circle cx="5" cy="12" r="3" />
      <circle cx="19" cy="12" r="3" />
      <path d="M5 12h14M12 12l-3 8M12 12l3 8M7 20h10" />
    </>
  ),
  // Casas rodantes (add-casas-rodantes)
  KITCHENETTE: (
    <>
      <rect x="3" y="9" width="18" height="11" rx="1" />
      <circle cx="8" cy="14.5" r="2" />
      <circle cx="16" cy="14.5" r="2" />
      <path d="M8 3c1 1 1 2 0 3M12 3c1 1 1 2 0 3M16 3c1 1 1 2 0 3" />
    </>
  ),
  RV_FRIDGE: <path d="M6 3h12v18H6zM6 10h12M9 6v2M9 13v3M15 14l-1.5 1.5M15 17l-1.5-1.5" />,
  RV_BATHROOM: <path d="M6 3h5v6H6zM4 11h14a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4zM9 15l-1 6h7l-1-6" />,
  RV_SHOWER: (
    <>
      <path d="M4 21V6a3 3 0 0 1 3-3h4a3 3 0 0 1 3 3v1M11 7h6l-1 3h-4z" />
      <path d="M12 13v1M14 13v1M16 13v1M12.5 17v1M15.5 17v1M14 20v1" />
    </>
  ),
  FRESH_WATER_TANK: (
    <>
      <rect x="3" y="7" width="18" height="12" rx="3" />
      <path d="M12 9.5c-1.5 2-2.5 3.2-2.5 4.5a2.5 2.5 0 0 0 5 0c0-1.3-1-2.5-2.5-4.5zM9 4h6v3H9z" />
    </>
  ),
  ROOF_AIR_CONDITIONER: (
    <>
      <path d="M2 21v-9h20v9M7 12V8h10v4M9 10h6" />
      <path d="M12 2.5v3.5M10.5 3.5 12 5l1.5-1.5" />
    </>
  ),
  SOLAR_PANELS: <path d="M4 14l2-9h12l2 9zM5 9.5h14M10 5l-1 9M14 5l1 9M12 14v4M8 20h8" />,
  GENERATOR: (
    <>
      <rect x="3" y="7" width="18" height="12" rx="2" />
      <path d="M13 9l-3 5h4l-3 5M6 7V5h4v2M5 19v2M19 19v2" />
    </>
  ),
  HOUSE_BATTERY: (
    <>
      <rect x="3" y="7" width="18" height="13" rx="2" />
      <path d="M7 7V4h3v3M14 7V4h3v3M7 13.5h3M15.5 12v3M14 13.5h3" />
    </>
  ),
  SHORE_POWER: (
    <>
      <path d="M8 3v5M16 3v5M5 8h14v3a7 7 0 0 1-14 0z" />
      <path d="M12 18v3" />
    </>
  ),
  LEVELING_JACKS: <path d="M2 8h20M6 8v8M18 8v8M4 16h4M16 16h4M2 20h20M10 12h4M12 10v4" />,
  COMBINED_BRAKES: (
    <>
      <circle cx="6" cy="12" r="4" />
      <circle cx="18" cy="12" r="4" />
      <path d="M10 12h4M6 10v4M18 10v4" />
    </>
  ),
  FRONT_DISC_BRAKE: (
    <>
      <circle cx="12" cy="12" r="8" />
      <circle cx="12" cy="12" r="2" />
      <path d="M16 6l3 3M3 12h2" />
    </>
  ),
  REAR_DISC_BRAKE: (
    <>
      <circle cx="12" cy="12" r="8" />
      <circle cx="12" cy="12" r="2" />
      <path d="M8 18l-3-3M19 12h2" />
    </>
  ),
  ELECTRIC_START: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M13 6l-4 7h4l-2 5" />
    </>
  ),
  KICK_START: <path d="M6 4l6 8h6M12 12l-4 8h5" />,
  FUEL_INJECTION: <path d="M10 3h4v6l2 2v4l-4 6-4-6v-4l2-2zM12 15v.01" />,
  LIQUID_COOLING: (
    <>
      <path d="M12 3c3 4 5 7 5 10a5 5 0 0 1-10 0c0-3 2-6 5-10z" />
      <path d="M10 14h4" />
    </>
  ),
  QUICKSHIFTER: <path d="M6 4v16M6 8h6M6 14h9M15 11l3 3-3 3M12 5l3 3-3 3" />,
  SLIPPER_CLUTCH: (
    <>
      <circle cx="12" cy="12" r="8" />
      <circle cx="12" cy="12" r="4" />
      <path d="M12 4v4M20 12h-4M12 20v-4M4 12h4" />
    </>
  ),
  TOP_CASE: <path d="M5 9h14v10H5zM8 9V6h8v3M5 13h14" />,
  SIDE_CASES: <path d="M3 8h7v11H3zM14 8h7v11h-7zM10 11h4" />,
  ENGINE_GUARDS: <path d="M4 18c0-7 3-12 8-12s8 5 8 12M8 18c0-4 2-8 4-8s4 4 4 8" />,
  HAND_GUARDS: <path d="M3 13h12M15 9c3 0 6 2 6 4s-3 4-6 4M7 11v4M10 11v4" />,
  PHONE_MOUNT: (
    <>
      <path d="M8 3h8v14H8zM11 14h2" />
      <path d="M12 17v4M8 21h8" />
    </>
  ),
  CARGO_RACKS: <path d="M3 10h18M3 14h18M5 10v4M9 10v4M13 10v4M17 10v4M5 14l-1 4M19 14l1 4" />,
  // Historial y documentos
  SINGLE_OWNER: (
    <>
      <circle cx="9" cy="7" r="3.5" />
      <path d="M2 20a7 7 0 0 1 14 0M18.5 5l2-1.5V11M18 11h5" />
    </>
  ),
  DEALER_MAINTENANCE: (
    <path d="M14.7 6.3a4 4 0 0 0-5.4 5.4L3 18l3 3 6.3-6.3a4 4 0 0 0 5.4-5.4l-2.5 2.5-2.4-.6-.6-2.4z" />
  ),
  FACTORY_WARRANTY: <path d="M12 3l8 3v6c0 4.5-3.5 8-8 9-4.5-1-8-4.5-8-9V6zM8.5 12l2.5 2.5 4.5-5" />,
  TWO_KEYS: (
    <>
      <circle cx="6.5" cy="6.5" r="3.5" />
      <circle cx="17.5" cy="6.5" r="3.5" />
      <path d="M9 9l10 10M16 16l-1.5 1.5M19 19l-1.5 1.5M15 9L5 19M8 16l1.5 1.5M5 19l1.5 1.5" />
    </>
  ),
  OWNER_MANUALS: <path d="M2 5h6a4 4 0 0 1 4 4v11a3 3 0 0 0-3-3H2zM22 5h-6a4 4 0 0 0-4 4v11a3 3 0 0 1 3-3h7z" />,
  PURCHASE_INVOICE: <path d="M6 3h12v18l-2-1.5-2 1.5-2-1.5-2 1.5-2-1.5L6 21zM9 8h6M9 12h6M9 16h4" />,
  // Tarjeta de pesos y dimensiones al dia: tarjeta con una pesa y una marca de verificacion.
  WEIGHT_CARD_CURRENT: (
    <>
      <rect x="2" y="5" width="20" height="14" rx="2" />
      <path d="M6 15l1.5-5h3L12 15zM8 10V8.5M15 12l1.5 1.5L19 10" />
    </>
  ),
};

const CATEGORY_GLYPHS: Record<VehicleFeatureCategory, ReactNode> = {
  COMFORT: SEAT,
  // Habitaculo de la casa rodante (add-casas-rodantes): una casa con cama.
  LIVING: <path d="M3 11l9-7 9 7v9H3zM6 20v-4h12v4M6 16v-2h4v2" />,
  TECHNOLOGY: (
    <>
      <rect x="6" y="6" width="12" height="12" rx="2" />
      <rect x="9.5" y="9.5" width="5" height="5" rx="1" />
      <path d="M9 2v4M15 2v4M9 18v4M15 18v4M2 9h4M2 15h4M18 9h4M18 15h4" />
    </>
  ),
  SAFETY: <path d="M12 3l8 3v6c0 4.5-3.5 8-8 9-4.5-1-8-4.5-8-9V6z" />,
  DRIVER_ASSISTANCE: (
    <>
      <circle cx="12" cy="12" r="3" />
      <path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12z" />
    </>
  ),
  EXTERIOR: (
    <>
      <path d="M5 16H2v-3l3-1 3-4h7l4 4 3 1v3h-3M9 16h6" />
      {SIDE_WHEELS}
    </>
  ),
  MECHANICAL: (
    <>
      <circle cx="12" cy="12" r="3" />
      <path d="M12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9 7 7M17 17l2.1 2.1M4.9 19.1 7 17M17 7l2.1-2.1" />
      <circle cx="12" cy="12" r="7" />
    </>
  ),
  COMMERCIAL: (
    <>
      <path d="M2 5h12v11H2zM14 9h4l4 4v3h-8" />
      <circle cx="6" cy="18" r="2" />
      <circle cx="18" cy="18" r="2" />
    </>
  ),
  ELECTRIC: <path d="M13 2 4 14h7l-1 8 9-12h-7z" />,
  // Extras y accesorios: caja de herramientas.
  ACCESSORIES: (
    <>
      <rect x="3" y="8" width="18" height="12" rx="2" />
      <path d="M9 8V5h6v3M3 13h18M11 13v2h2v-2" />
    </>
  ),
  HISTORY: (
    <>
      <path d="M3 12a9 9 0 1 0 3-6.7M3 3v4h4" />
      <path d="M12 7v5l3 2" />
    </>
  ),
};

export interface FeatureIconProps {
  feature: VehicleFeature;
  size?: number;
  className?: string;
}

/** Icono de una caracteristica del catalogo; decorativo, va siempre junto a su etiqueta. */
export function FeatureIcon({ feature, size, className }: FeatureIconProps) {
  return (
    <Glyph size={size} className={className}>
      {FEATURE_GLYPHS[feature]}
    </Glyph>
  );
}

export interface FeatureCategoryIconProps {
  category: VehicleFeatureCategory;
  size?: number;
  className?: string;
}

export function FeatureCategoryIcon({ category, size, className }: FeatureCategoryIconProps) {
  return (
    <Glyph size={size} className={className}>
      {CATEGORY_GLYPHS[category]}
    </Glyph>
  );
}

export type DeclaredStatusKind = 'TAX' | 'INSPECTION';

const STATUS_GLYPHS: Record<DeclaredStatusKind, ReactNode> = {
  // Marchamo: calcomania del parabrisas con el sello del ano.
  TAX: (
    <>
      <rect x="3" y="5" width="18" height="14" rx="3" />
      <circle cx="9" cy="12" r="3" />
      <path d="M14 10h4M14 14h3M8 12l.8.8L10.5 11" />
    </>
  ),
  // RTV: tabla de revision con visto bueno.
  INSPECTION: (
    <>
      <rect x="5" y="4" width="14" height="17" rx="2" />
      <path d="M9 2h6v4H9zM9 13l2 2 4-4.5" />
    </>
  ),
};

export function DeclaredStatusIcon({ kind, size, className }: { kind: DeclaredStatusKind; size?: number; className?: string }) {
  return (
    <Glyph size={size} className={className}>
      {STATUS_GLYPHS[kind]}
    </Glyph>
  );
}
