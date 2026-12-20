// Catalogos cerrados del equipamiento y la ficha tecnica (add-caracteristicas-vehiculo, design D6).
// Son copia de los enums del backend (listing/domain): VehicleFeature, VehicleFeatureCategory, BodyType, Drivetrain,
// VehicleUsage, CargoBodyType, CabType, VehicleColor, InteriorColor y VehicleOrigin, y de los limites de
// ListingEquipmentPolicy. La prueba FrontendEquipmentCatalogSyncTest del backend lee este archivo y falla si los codigos,
// el orden, las categorias o los limites no coinciden. No cambie el formato de los bloques sin revisar esa prueba.
// Etiquetas: features.CODIGO, featureCategories.CODIGO y specs.* en @motoria/i18n. Iconos: FeatureIcon y SpecIcon de @motoria/ui.

import type { Fuel } from './types';

export const VEHICLE_FEATURE_CATEGORIES = [
  'COMFORT',
  'LIVING',
  'TECHNOLOGY',
  'SAFETY',
  'DRIVER_ASSISTANCE',
  'EXTERIOR',
  'MECHANICAL',
  'COMMERCIAL',
  'ELECTRIC',
  'ACCESSORIES',
  'HISTORY',
] as const;
export type VehicleFeatureCategory = (typeof VEHICLE_FEATURE_CATEGORIES)[number];

/** Codigo de cada caracteristica y su categoria, en el orden del catalogo del backend. */
export const VEHICLE_FEATURE_CATALOG = {
  AIR_CONDITIONING: 'COMFORT',
  AUTOMATIC_CLIMATE_CONTROL: 'COMFORT',
  DUAL_ZONE_CLIMATE_CONTROL: 'COMFORT',
  POWER_WINDOWS: 'COMFORT',
  POWER_MIRRORS: 'COMFORT',
  POWER_FOLDING_MIRRORS: 'COMFORT',
  CENTRAL_LOCKING: 'COMFORT',
  KEYLESS_ENTRY: 'COMFORT',
  PUSH_BUTTON_START: 'COMFORT',
  REMOTE_START: 'COMFORT',
  CRUISE_CONTROL: 'COMFORT',
  MULTIFUNCTION_STEERING_WHEEL: 'COMFORT',
  ADJUSTABLE_STEERING_WHEEL: 'COMFORT',
  POWER_SEATS: 'COMFORT',
  HEATED_SEATS: 'COMFORT',
  VENTILATED_SEATS: 'COMFORT',
  MEMORY_SEATS: 'COMFORT',
  LEATHER_UPHOLSTERY: 'COMFORT',
  SUNROOF: 'COMFORT',
  PANORAMIC_ROOF: 'COMFORT',
  POWER_TAILGATE: 'COMFORT',
  SUN_SHADES: 'COMFORT',
  REAR_DEFROSTER: 'COMFORT',
  // Motos y cuadraciclos (add-motos-cuadraciclos)
  WINDSHIELD: 'COMFORT',
  HEATED_GRIPS: 'COMFORT',
  PASSENGER_BACKREST: 'COMFORT',
  UNDERSEAT_STORAGE: 'COMFORT',
  CENTER_STAND: 'COMFORT',
  // Habitaculo de la casa rodante (add-casas-rodantes).
  KITCHENETTE: 'LIVING',
  RV_FRIDGE: 'LIVING',
  RV_BATHROOM: 'LIVING',
  RV_SHOWER: 'LIVING',
  FRESH_WATER_TANK: 'LIVING',
  ROOF_AIR_CONDITIONER: 'LIVING',
  SOLAR_PANELS: 'LIVING',
  GENERATOR: 'LIVING',
  HOUSE_BATTERY: 'LIVING',
  SHORE_POWER: 'LIVING',
  LEVELING_JACKS: 'LIVING',
  RADIO: 'TECHNOLOGY',
  TOUCHSCREEN: 'TECHNOLOGY',
  APPLE_CARPLAY: 'TECHNOLOGY',
  ANDROID_AUTO: 'TECHNOLOGY',
  BLUETOOTH: 'TECHNOLOGY',
  USB_PORTS: 'TECHNOLOGY',
  GPS_NAVIGATION: 'TECHNOLOGY',
  PREMIUM_SOUND: 'TECHNOLOGY',
  WIRELESS_CHARGER: 'TECHNOLOGY',
  DIGITAL_CLUSTER: 'TECHNOLOGY',
  HEAD_UP_DISPLAY: 'TECHNOLOGY',
  ONBOARD_WIFI: 'TECHNOLOGY',
  REAR_SCREENS: 'TECHNOLOGY',
  TRIP_COMPUTER: 'TECHNOLOGY',
  FRONT_AIRBAGS: 'SAFETY',
  SIDE_AIRBAGS: 'SAFETY',
  CURTAIN_AIRBAGS: 'SAFETY',
  ABS_BRAKES: 'SAFETY',
  STABILITY_CONTROL: 'SAFETY',
  TRACTION_CONTROL: 'SAFETY',
  HILL_START_ASSIST: 'SAFETY',
  HILL_DESCENT_CONTROL: 'SAFETY',
  ALARM: 'SAFETY',
  IMMOBILIZER: 'SAFETY',
  ISOFIX: 'SAFETY',
  TIRE_PRESSURE_MONITOR: 'SAFETY',
  COMBINED_BRAKES: 'SAFETY',
  FRONT_DISC_BRAKE: 'SAFETY',
  REAR_DISC_BRAKE: 'SAFETY',
  REAR_CAMERA: 'DRIVER_ASSISTANCE',
  CAMERA_360: 'DRIVER_ASSISTANCE',
  REAR_PARKING_SENSORS: 'DRIVER_ASSISTANCE',
  FRONT_PARKING_SENSORS: 'DRIVER_ASSISTANCE',
  BLIND_SPOT_MONITOR: 'DRIVER_ASSISTANCE',
  LANE_DEPARTURE_WARNING: 'DRIVER_ASSISTANCE',
  LANE_KEEP_ASSIST: 'DRIVER_ASSISTANCE',
  AUTOMATIC_EMERGENCY_BRAKING: 'DRIVER_ASSISTANCE',
  REAR_CROSS_TRAFFIC_ALERT: 'DRIVER_ASSISTANCE',
  PARK_ASSIST: 'DRIVER_ASSISTANCE',
  ADAPTIVE_CRUISE_CONTROL: 'DRIVER_ASSISTANCE',
  AUTO_HIGH_BEAMS: 'DRIVER_ASSISTANCE',
  RAIN_SENSOR: 'DRIVER_ASSISTANCE',
  AUTO_HEADLIGHTS: 'DRIVER_ASSISTANCE',
  ALLOY_WHEELS: 'EXTERIOR',
  LED_LIGHTS: 'EXTERIOR',
  XENON_HEADLIGHTS: 'EXTERIOR',
  FOG_LIGHTS: 'EXTERIOR',
  TINTED_WINDOWS: 'EXTERIOR',
  ROOF_RAILS: 'EXTERIOR',
  SPOILER: 'EXTERIOR',
  SPARE_TIRE: 'EXTERIOR',
  DIFFERENTIAL_LOCK: 'MECHANICAL',
  DRIVE_MODES: 'MECHANICAL',
  PADDLE_SHIFTERS: 'MECHANICAL',
  SPORT_SUSPENSION: 'MECHANICAL',
  TURBO: 'MECHANICAL',
  POWER_STEERING: 'MECHANICAL',
  ELECTRIC_START: 'MECHANICAL',
  KICK_START: 'MECHANICAL',
  FUEL_INJECTION: 'MECHANICAL',
  LIQUID_COOLING: 'MECHANICAL',
  QUICKSHIFTER: 'MECHANICAL',
  SLIPPER_CLUTCH: 'MECHANICAL',
  REFRIGERATION_UNIT_WORKING: 'COMMERCIAL',
  HYDRAULIC_LIFTGATE: 'COMMERCIAL',
  TACHOGRAPH: 'COMMERCIAL',
  CARGO_TARP: 'COMMERCIAL',
  BRANDING_READY: 'COMMERCIAL',
  DC_FAST_CHARGING: 'ELECTRIC',
  HOME_CHARGER_INCLUDED: 'ELECTRIC',
  BATTERY_WARRANTY: 'ELECTRIC',
  // Extras y accesorios instalados (design D25): todoterreno, sonido, estetica y desempeno, seguridad y otros.
  SNORKEL: 'ACCESSORIES',
  WINCH: 'ACCESSORIES',
  LIFT_KIT: 'ACCESSORIES',
  ALL_TERRAIN_TIRES: 'ACCESSORIES',
  REINFORCED_BUMPER: 'ACCESSORIES',
  BULL_BAR: 'ACCESSORIES',
  SKID_PLATES: 'ACCESSORIES',
  SIDE_STEPS: 'ACCESSORIES',
  ROOF_RACK: 'ACCESSORIES',
  LED_LIGHT_BAR: 'ACCESSORIES',
  AUXILIARY_LIGHTS: 'ACCESSORIES',
  ONBOARD_AIR_COMPRESSOR: 'ACCESSORIES',
  AUXILIARY_FUEL_TANK: 'ACCESSORIES',
  SIDE_AWNING: 'ACCESSORIES',
  ROOFTOP_TENT: 'ACCESSORIES',
  ROLL_BAR: 'ACCESSORIES',
  FENDER_FLARES: 'ACCESSORIES',
  TOW_HITCH: 'ACCESSORIES',
  BIKE_RACK: 'ACCESSORIES',
  BEDLINER: 'ACCESSORIES',
  BED_COVER: 'ACCESSORIES',
  AMPLIFIER: 'ACCESSORIES',
  SUBWOOFER: 'ACCESSORIES',
  SPEAKER_BOX: 'ACCESSORIES',
  UPGRADED_SPEAKERS: 'ACCESSORIES',
  SOUND_PROCESSOR: 'ACCESSORIES',
  PERFORMANCE_EXHAUST: 'ACCESSORIES',
  COLD_AIR_INTAKE: 'ACCESSORIES',
  ECU_TUNE: 'ACCESSORIES',
  BODY_KIT: 'ACCESSORIES',
  PAINT_PROTECTION_FILM: 'ACCESSORIES',
  CERAMIC_COATING: 'ACCESSORIES',
  SECURITY_FILM: 'ACCESSORIES',
  DASHCAM: 'ACCESSORIES',
  GPS_TRACKER: 'ACCESSORIES',
  SEAT_COVERS: 'ACCESSORIES',
  RUBBER_FLOOR_MATS: 'ACCESSORIES',
  TOP_CASE: 'ACCESSORIES',
  SIDE_CASES: 'ACCESSORIES',
  ENGINE_GUARDS: 'ACCESSORIES',
  HAND_GUARDS: 'ACCESSORIES',
  PHONE_MOUNT: 'ACCESSORIES',
  CARGO_RACKS: 'ACCESSORIES',
  SINGLE_OWNER: 'HISTORY',
  DEALER_MAINTENANCE: 'HISTORY',
  FACTORY_WARRANTY: 'HISTORY',
  TWO_KEYS: 'HISTORY',
  OWNER_MANUALS: 'HISTORY',
  PURCHASE_INVOICE: 'HISTORY',
  // Tarjeta de pesos y dimensiones al dia (add-busqueda-dinamica): solo con el bloque comercial.
  WEIGHT_CARD_CURRENT: 'HISTORY',
} as const satisfies Record<string, VehicleFeatureCategory>;

export type VehicleFeature = keyof typeof VEHICLE_FEATURE_CATALOG;

/** Codigos en el orden del catalogo (el orden de insercion de las claves). */
export const VEHICLE_FEATURES = Object.keys(VEHICLE_FEATURE_CATALOG) as VehicleFeature[];

export function featureCategory(feature: VehicleFeature): VehicleFeatureCategory {
  return VEHICLE_FEATURE_CATALOG[feature];
}

export function isVehicleFeature(value: string): value is VehicleFeature {
  return Object.prototype.hasOwnProperty.call(VEHICLE_FEATURE_CATALOG, value);
}

export const BODY_TYPES = [
  'SEDAN',
  'HATCHBACK',
  'SUV',
  'CROSSOVER',
  'PICKUP',
  'COUPE',
  'CONVERTIBLE',
  'WAGON',
  'VAN',
  'MINIVAN',
  'MICROBUS',
  'TRUCK',
  'MOTORCYCLE',
  'OTHER',
  'SCOOTER',
  'NAKED',
  'SPORT_BIKE',
  'TOURING',
  'CRUISER',
  'DUAL_SPORT',
  'ENDURO',
  'QUAD',
  'UTV',
  'MOTORHOME',
  'CAMPER_VAN',
  'CARAVAN',
] as const;
export type BodyType = (typeof BODY_TYPES)[number];

export const DRIVETRAINS = ['FWD', 'RWD', 'AWD', 'FOUR_WD', 'FOUR_WD_NO_LOW'] as const;
export type Drivetrain = (typeof DRIVETRAINS)[number];

export const VEHICLE_USAGES = [
  'PRIVATE',
  'COMMERCIAL_LIGHT_CARGO',
  'COMMERCIAL_HEAVY_CARGO',
  'PASSENGER_TRANSPORT',
  'RENTAL',
] as const;
export type VehicleUsage = (typeof VEHICLE_USAGES)[number];

export const CARGO_BODY_TYPES = [
  'OPEN_BED',
  'CLOSED_BOX',
  'REFRIGERATED',
  'INSULATED',
  'FLATBED',
  'DUMP',
  'TANKER',
  'TOW',
  'CRANE',
  'CHASSIS_CAB',
  'NONE',
] as const;
export type CargoBodyType = (typeof CARGO_BODY_TYPES)[number];

export const CAB_TYPES = ['SINGLE', 'EXTENDED', 'DOUBLE'] as const;
export type CabType = (typeof CAB_TYPES)[number];

export const EXTERIOR_COLORS = [
  'WHITE',
  'BLACK',
  'SILVER',
  'GRAY',
  'RED',
  'BURGUNDY',
  'BLUE',
  'LIGHT_BLUE',
  'GREEN',
  'BEIGE',
  'BROWN',
  'YELLOW',
  'ORANGE',
  'GOLD',
  'OTHER',
] as const;
export type ExteriorColor = (typeof EXTERIOR_COLORS)[number];

export const INTERIOR_COLORS = ['BLACK', 'GRAY', 'BEIGE', 'BROWN', 'RED', 'WHITE', 'OTHER'] as const;
export type InteriorColor = (typeof INTERIOR_COLORS)[number];

export const VEHICLE_ORIGINS = ['AGENCY', 'IMPORTED_USED'] as const;
export type VehicleOrigin = (typeof VEHICLE_ORIGINS)[number];

/** Limites inclusivos de los numeros de la ficha tecnica (ListingEquipmentPolicy). */
export const EQUIPMENT_LIMITS = {
  cargoCapacityKg: { min: 1, max: 60000 },
  axles: { min: 2, max: 5 },
  doors: { min: 2, max: 5 },
  seats: { min: 1, max: 60 },
  engineDisplacementCc: { min: 50, max: 16000 },
  cylinders: { min: 1, max: 16 },
  electricRangeKm: { min: 1, max: 1500 },
} as const;
export type EquipmentNumberField = keyof typeof EQUIPMENT_LIMITS;

export const FEATURES_EXTRA_MAX_LENGTH = 500;

/** Nivel de la ficha que muestra el paso de equipamiento (sell.equipment.level.NIVEL en i18n). */
export const SHEET_LEVELS = ['EMPTY', 'BASIC', 'GOOD', 'GREAT', 'TOP'] as const;
export type SheetLevel = (typeof SHEET_LEVELS)[number];

/** Equipamiento declarado del anuncio (ListingEquipmentResponse). Todo es declarado por el vendedor; null = no declarado. */
export interface ListingEquipment {
  features: VehicleFeature[];
  featuresExtra: string | null;
  taxPaid: boolean | null;
  inspectionCurrent: boolean | null;
  bodyType: BodyType | null;
  drivetrain: Drivetrain | null;
  usage: VehicleUsage | null;
  cargoBodyType: CargoBodyType | null;
  cargoCapacityKg: number | null;
  axles: number | null;
  cabType: CabType | null;
  doors: number | null;
  seats: number | null;
  exteriorColor: ExteriorColor | null;
  interiorColor: InteriorColor | null;
  engineDisplacementCc: number | null;
  cylinders: number | null;
  origin: VehicleOrigin | null;
  electricRangeKm: number | null;
  commercialApplies: boolean;
  electricApplies: boolean;
}

/** Bloque equipment de POST y PUT /listings: viaja completo; si se omite, el backend conserva el guardado. */
export interface ListingEquipmentRequest {
  features: VehicleFeature[];
  featuresExtra: string | null;
  taxPaid: boolean | null;
  inspectionCurrent: boolean | null;
  bodyType: BodyType | null;
  drivetrain: Drivetrain | null;
  usage: VehicleUsage | null;
  cargoBodyType: CargoBodyType | null;
  cargoCapacityKg: number | null;
  axles: number | null;
  cabType: CabType | null;
  doors: number | null;
  seats: number | null;
  exteriorColor: ExteriorColor | null;
  interiorColor: InteriorColor | null;
  engineDisplacementCc: number | null;
  cylinders: number | null;
  origin: VehicleOrigin | null;
  electricRangeKm: number | null;
}

const COMMERCIAL_BODY_TYPES: readonly BodyType[] = ['PICKUP', 'TRUCK', 'VAN', 'MICROBUS'];

/** Mismas reglas que TechnicalSpecs.commercialApplies del backend. */
export function commercialApplies(bodyType: BodyType | null | undefined, usage: VehicleUsage | null | undefined): boolean {
  return (usage != null && usage !== 'PRIVATE') || (bodyType != null && COMMERCIAL_BODY_TYPES.includes(bodyType));
}

/** Mismas reglas que TechnicalSpecs.electricApplies del backend. */
export function electricApplies(fuel: Fuel | null | undefined): boolean {
  return fuel === 'ELECTRIC' || fuel === 'PLUG_IN_HYBRID';
}

/**
 * Accesorios del cajon (ListingEquipmentPolicy.CARGO_BED_FEATURES, design D25): solo aplican con el bloque comercial,
 * que abre una pickup. Los demas accesorios aplican a cualquier vehiculo.
 */
export const CARGO_BED_FEATURES: readonly VehicleFeature[] = ['BEDLINER', 'BED_COVER'];

/**
 * Documentos del vehiculo comercial (ListingEquipmentPolicy.COMMERCIAL_DOCUMENT_FEATURES, add-busqueda-dinamica): la
 * tarjeta de pesos y dimensiones solo aplica con el bloque comercial.
 */
export const COMMERCIAL_DOCUMENT_FEATURES: readonly VehicleFeature[] = ['WEIGHT_CARD_CURRENT'];

/**
 * Familias de vehiculo (add-motos-cuadraciclos, add-casas-rodantes): deciden fotos, equipamiento y ficha. CAR incluye
 * camiones y vans. Mismas reglas que ListingCategory.family del backend.
 */
export const VEHICLE_FAMILIES = ['CAR', 'MOTORCYCLE', 'ATV', 'RV'] as const;
export type VehicleFamily = (typeof VEHICLE_FAMILIES)[number];

export function vehicleFamily(category: string | null | undefined): VehicleFamily {
  return category === 'MOTORCYCLE' || category === 'ATV' || category === 'RV' ? category : 'CAR';
}

const MOTORCYCLE_BODY_TYPES: readonly BodyType[] = [
  'SCOOTER',
  'NAKED',
  'SPORT_BIKE',
  'TOURING',
  'CRUISER',
  'DUAL_SPORT',
  'ENDURO',
  'MOTORCYCLE',
];
const ATV_BODY_TYPES: readonly BodyType[] = ['QUAD', 'UTV'];
const RV_BODY_TYPES: readonly BodyType[] = ['MOTORHOME', 'CAMPER_VAN', 'CARAVAN'];

/** Carrocerias que se ofrecen a cada familia; OTHER sirve para todas. Mismas reglas que BodyType.fits. */
export function bodyTypesFor(family: VehicleFamily): BodyType[] {
  if (family === 'MOTORCYCLE') return [...MOTORCYCLE_BODY_TYPES, 'OTHER'];
  if (family === 'ATV') return [...ATV_BODY_TYPES, 'OTHER'];
  if (family === 'RV') return [...RV_BODY_TYPES, 'OTHER'];
  return BODY_TYPES.filter(
    (type) => !MOTORCYCLE_BODY_TYPES.includes(type) && !ATV_BODY_TYPES.includes(type) && !RV_BODY_TYPES.includes(type),
  );
}

/** Codigos de moto, cuadraciclo y casa rodante que nunca aplican a un carro (VehicleFamilyFeatures.NOT_FOR_CARS). */
export const NOT_FOR_CARS_FEATURES: readonly VehicleFeature[] = [
  'WINDSHIELD',
  'HEATED_GRIPS',
  'PASSENGER_BACKREST',
  'UNDERSEAT_STORAGE',
  'CENTER_STAND',
  'KITCHENETTE',
  'RV_FRIDGE',
  'RV_BATHROOM',
  'RV_SHOWER',
  'FRESH_WATER_TANK',
  'ROOF_AIR_CONDITIONER',
  'SOLAR_PANELS',
  'GENERATOR',
  'HOUSE_BATTERY',
  'SHORE_POWER',
  'LEVELING_JACKS',
  'COMBINED_BRAKES',
  'FRONT_DISC_BRAKE',
  'REAR_DISC_BRAKE',
  'ELECTRIC_START',
  'KICK_START',
  'FUEL_INJECTION',
  'LIQUID_COOLING',
  'QUICKSHIFTER',
  'SLIPPER_CLUTCH',
  'TOP_CASE',
  'SIDE_CASES',
  'ENGINE_GUARDS',
  'HAND_GUARDS',
  'PHONE_MOUNT',
  'CARGO_RACKS',
];

/** Equipamiento de moto (VehicleFamilyFeatures.MOTORCYCLE_FEATURES). */
export const MOTORCYCLE_FEATURES: readonly VehicleFeature[] = [
  'KEYLESS_ENTRY',
  'CRUISE_CONTROL',
  'WINDSHIELD',
  'HEATED_GRIPS',
  'PASSENGER_BACKREST',
  'UNDERSEAT_STORAGE',
  'CENTER_STAND',
  'BLUETOOTH',
  'USB_PORTS',
  'GPS_NAVIGATION',
  'DIGITAL_CLUSTER',
  'TRIP_COMPUTER',
  'TOUCHSCREEN',
  'ABS_BRAKES',
  'TRACTION_CONTROL',
  'ALARM',
  'IMMOBILIZER',
  'TIRE_PRESSURE_MONITOR',
  'COMBINED_BRAKES',
  'FRONT_DISC_BRAKE',
  'REAR_DISC_BRAKE',
  'ALLOY_WHEELS',
  'LED_LIGHTS',
  'FOG_LIGHTS',
  'DRIVE_MODES',
  'ELECTRIC_START',
  'KICK_START',
  'FUEL_INJECTION',
  'LIQUID_COOLING',
  'QUICKSHIFTER',
  'SLIPPER_CLUTCH',
  'AUXILIARY_LIGHTS',
  'PERFORMANCE_EXHAUST',
  'ECU_TUNE',
  'PAINT_PROTECTION_FILM',
  'CERAMIC_COATING',
  'GPS_TRACKER',
  'SEAT_COVERS',
  'TOP_CASE',
  'SIDE_CASES',
  'ENGINE_GUARDS',
  'HAND_GUARDS',
  'PHONE_MOUNT',
  'SINGLE_OWNER',
  'DEALER_MAINTENANCE',
  'FACTORY_WARRANTY',
  'TWO_KEYS',
  'OWNER_MANUALS',
  'PURCHASE_INVOICE',
];

/** Equipamiento de cuadraciclo (VehicleFamilyFeatures.ATV_FEATURES). */
export const ATV_FEATURES: readonly VehicleFeature[] = [
  'WINDSHIELD',
  'HEATED_GRIPS',
  'RADIO',
  'BLUETOOTH',
  'USB_PORTS',
  'GPS_NAVIGATION',
  'DIGITAL_CLUSTER',
  'ALARM',
  'IMMOBILIZER',
  'FRONT_DISC_BRAKE',
  'REAR_DISC_BRAKE',
  'ALLOY_WHEELS',
  'LED_LIGHTS',
  'DIFFERENTIAL_LOCK',
  'DRIVE_MODES',
  'POWER_STEERING',
  'ELECTRIC_START',
  'FUEL_INJECTION',
  'LIQUID_COOLING',
  'SNORKEL',
  'WINCH',
  'LIFT_KIT',
  'ALL_TERRAIN_TIRES',
  'REINFORCED_BUMPER',
  'BULL_BAR',
  'SKID_PLATES',
  'LED_LIGHT_BAR',
  'AUXILIARY_LIGHTS',
  'ROLL_BAR',
  'FENDER_FLARES',
  'TOW_HITCH',
  'PERFORMANCE_EXHAUST',
  'ECU_TUNE',
  'GPS_TRACKER',
  'SEAT_COVERS',
  'HAND_GUARDS',
  'PHONE_MOUNT',
  'CARGO_RACKS',
  'SINGLE_OWNER',
  'DEALER_MAINTENANCE',
  'FACTORY_WARRANTY',
  'TWO_KEYS',
  'OWNER_MANUALS',
  'PURCHASE_INVOICE',
];

/** Equipamiento de casa rodante (VehicleFamilyFeatures.RV_FEATURES, add-casas-rodantes). */
export const RV_FEATURES: readonly VehicleFeature[] = [
  'AIR_CONDITIONING',
  'CRUISE_CONTROL',
  'KITCHENETTE',
  'RV_FRIDGE',
  'RV_BATHROOM',
  'RV_SHOWER',
  'FRESH_WATER_TANK',
  'ROOF_AIR_CONDITIONER',
  'SOLAR_PANELS',
  'GENERATOR',
  'HOUSE_BATTERY',
  'SHORE_POWER',
  'LEVELING_JACKS',
  'RADIO',
  'TOUCHSCREEN',
  'BLUETOOTH',
  'USB_PORTS',
  'GPS_NAVIGATION',
  'FRONT_AIRBAGS',
  'ABS_BRAKES',
  'ALARM',
  'IMMOBILIZER',
  'TIRE_PRESSURE_MONITOR',
  'REAR_CAMERA',
  'REAR_PARKING_SENSORS',
  'ALLOY_WHEELS',
  'LED_LIGHTS',
  'SPARE_TIRE',
  'POWER_STEERING',
  'ROOF_RACK',
  'SIDE_AWNING',
  'TOW_HITCH',
  'BIKE_RACK',
  'GPS_TRACKER',
  'SEAT_COVERS',
  'SINGLE_OWNER',
  'DEALER_MAINTENANCE',
  'FACTORY_WARRANTY',
  'TWO_KEYS',
  'OWNER_MANUALS',
  'PURCHASE_INVOICE',
];

/** Mismas reglas que VehicleFamilyFeatures.applies del backend. */
export function featureFitsFamily(feature: VehicleFeature, family: VehicleFamily): boolean {
  if (family === 'MOTORCYCLE') return MOTORCYCLE_FEATURES.includes(feature);
  if (family === 'ATV') return ATV_FEATURES.includes(feature);
  if (family === 'RV') return RV_FEATURES.includes(feature);
  return !NOT_FOR_CARS_FEATURES.includes(feature);
}

/** Mismas reglas que ListingEquipmentPolicy.applies del backend. */
export function featureApplies(
  feature: VehicleFeature,
  context: {
    commercial: boolean;
    electric: boolean;
    cargoBodyType: CargoBodyType | null | undefined;
    family?: VehicleFamily;
  },
): boolean {
  const family = context.family ?? 'CAR';
  if (!featureFitsFamily(feature, family)) return false;
  if (family !== 'CAR') {
    const group = featureCategory(feature);
    return group !== 'COMMERCIAL' && (group !== 'ELECTRIC' || context.electric);
  }
  if (feature === 'REFRIGERATION_UNIT_WORKING') return context.commercial && context.cargoBodyType === 'REFRIGERATED';
  if (CARGO_BED_FEATURES.includes(feature) || COMMERCIAL_DOCUMENT_FEATURES.includes(feature)) return context.commercial;
  const category = featureCategory(feature);
  if (category === 'COMMERCIAL') return context.commercial;
  if (category === 'ELECTRIC') return context.electric;
  return true;
}

/**
 * Prioridad fija para «Lo más destacado» del detalle del anuncio: las primeras 6 declaradas en este orden.
 * Va de lo que mas pesa en la decision de compra a lo menos.
 */
export const FEATURE_HIGHLIGHT_PRIORITY: readonly VehicleFeature[] = [
  'SINGLE_OWNER',
  'FACTORY_WARRANTY',
  'DEALER_MAINTENANCE',
  'AUTOMATIC_EMERGENCY_BRAKING',
  'ADAPTIVE_CRUISE_CONTROL',
  'CAMERA_360',
  'PANORAMIC_ROOF',
  'LEATHER_UPHOLSTERY',
  'APPLE_CARPLAY',
  'ANDROID_AUTO',
  'BLIND_SPOT_MONITOR',
  'LANE_KEEP_ASSIST',
  'REFRIGERATION_UNIT_WORKING',
  'DC_FAST_CHARGING',
  'BATTERY_WARRANTY',
  'SUNROOF',
  'REAR_CAMERA',
  'AUTOMATIC_CLIMATE_CONTROL',
  'KEYLESS_ENTRY',
  'PUSH_BUTTON_START',
  'CURTAIN_AIRBAGS',
  'STABILITY_CONTROL',
  'DIFFERENTIAL_LOCK',
  'SNORKEL',
  'WINCH',
  'LIFT_KIT',
  'AMPLIFIER',
  'TOUCHSCREEN',
  'GPS_NAVIGATION',
  'ALLOY_WHEELS',
  'LED_LIGHTS',
  'AIR_CONDITIONING',
];

/** Las caracteristicas declaradas mas valiosas: primero las de la lista de prioridad, luego el resto en orden de catalogo. */
export function featureHighlights(declared: readonly VehicleFeature[], count = 6): VehicleFeature[] {
  const set = new Set(declared);
  const prioritized = FEATURE_HIGHLIGHT_PRIORITY.filter((feature) => set.has(feature));
  const rest = VEHICLE_FEATURES.filter((feature) => set.has(feature) && !prioritized.includes(feature));
  return [...prioritized, ...rest].slice(0, count);
}
