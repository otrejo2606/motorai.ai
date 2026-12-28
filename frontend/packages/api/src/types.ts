// Tipos del contrato de API de F1 (design D9, D9.1 y D10 de add-mvp-placa-publicacion),
// alineados con los DTO de backend/src/main/java/ai/motoria/*/dto.

import type {
  BodyType,
  CargoBodyType,
  Drivetrain,
  ExteriorColor,
  ListingEquipment,
  ListingEquipmentRequest,
  VehicleFeature,
  VehicleUsage,
} from './equipment';
import type { WeekDay } from './notary';
import type { ObdCodeStatus, ObdCodeView, ObdReportSummary } from './obd';
import type { PricePosition } from './pricing';

export type Uuid = string;
export type IsoDateTime = string;
/** Fecha sin hora (LocalDate), por ejemplo 2026-11-21. */
export type IsoDate = string;

export interface ValidationViolation {
  field: string;
  message: string;
}

/**
 * ErrorResponse del backend. En errores de publicacion, details trae primero los codigos de regla
 * y despues los codigos de las tomas de foto que faltan. VALIDATION_ERROR trae violations.
 */
export interface ErrorResponse {
  code: string;
  message?: string;
  timestamp?: IsoDateTime;
  details?: string[];
  violations?: ValidationViolation[];
}

/** Toda lista del backend es una pagina numerada desde 0 (D9.1 punto 3). */
export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
}

export interface PageParams {
  page?: number;
  size?: number;
}

// ---------- Catalogos ----------

export const LISTING_STATUSES = ['DRAFT', 'PENDING_REVIEW', 'PUBLISHED', 'PAUSED', 'SOLD', 'EXPIRED', 'REJECTED'] as const;
export type ListingStatus = (typeof LISTING_STATUSES)[number];

export const TRUST_LEVELS = ['NONE', 'REGISTRY_VERIFIED'] as const;
export type TrustLevel = (typeof TRUST_LEVELS)[number];

/** Ordenes de la busqueda publica (ListingSort del backend, add-busqueda-dinamica). */
export const LISTING_SORTS = [
  'RELEVANCE',
  'NEWEST',
  'PRICE_ASC',
  'PRICE_DESC',
  'YEAR_DESC',
  'YEAR_ASC',
  'MILEAGE_ASC',
  /** add-ubicacion-cercania: «Más cercanos»; solo tiene sentido con nearLat/nearLng (sin ellos es RELEVANCE). */
  'DISTANCE',
] as const;
export type ListingSort = (typeof LISTING_SORTS)[number];

/** Estado general declarado por el vendedor (VehicleCondition del backend, add-busqueda-dinamica). */
export const VEHICLE_CONDITIONS = ['EXCELLENT', 'VERY_GOOD', 'GOOD', 'FAIR', 'FOR_REPAIR'] as const;
export type VehicleCondition = (typeof VEHICLE_CONDITIONS)[number];

/** Ultimo digito de la placa (0 a 9), util por la restriccion vehicular. */
export const PLATE_DIGITS = [0, 1, 2, 3, 4, 5, 6, 7, 8, 9] as const;

export const PROVINCES = ['SAN_JOSE', 'ALAJUELA', 'CARTAGO', 'HEREDIA', 'GUANACASTE', 'PUNTARENAS', 'LIMON'] as const;
export type Province = (typeof PROVINCES)[number];

export const FUELS = ['GASOLINE', 'DIESEL', 'HYBRID', 'PLUG_IN_HYBRID', 'ELECTRIC', 'LPG', 'OTHER'] as const;
export type Fuel = (typeof FUELS)[number];

export const TRANSMISSIONS = ['MANUAL', 'AUTOMATIC', 'CVT', 'DUAL_CLUTCH'] as const;
export type Transmission = (typeof TRANSMISSIONS)[number];

export const CURRENCIES = ['CRC', 'USD'] as const;
export type Currency = (typeof CURRENCIES)[number];

// El equipo de F1 (EQUIPMENT_CODES, texto libre) lo reemplaza el catalogo cerrado de equipment.ts
// (add-caracteristicas-vehiculo); V11 copio los codigos guardados al catalogo nuevo.

export const VEHICLE_STATUSES = ['REGISTRY_PENDING', 'REGISTRY_IN_REVIEW', 'REGISTRY_VERIFIED', 'REGISTRY_REJECTED'] as const;
export type VehicleStatus = (typeof VEHICLE_STATUSES)[number];

export const REVIEW_REASONS = [
  'MANUAL_REVIEW_DEFAULT',
  'LOW_CONFIDENCE',
  'DOCUMENT_TOO_OLD',
  'PLATE_MISMATCH',
  'MISSING_REQUIRED',
  'EXTRACTION_FAILED',
  'AGREEMENT_REVIEW',
] as const;
export type ReviewReason = (typeof REVIEW_REASONS)[number];

/** Origen de los datos registrales: informe PDF o convenio con el Registro Nacional (Credid). */
export const REGISTRY_SOURCES = ['DOCUMENT', 'AGREEMENT'] as const;
export type RegistrySource = (typeof REGISTRY_SOURCES)[number];

/** Resultado de la consulta por placa; FOUND y REUSED traen datos, el resto pide el informe PDF. */
export const REGISTRY_LOOKUP_STATUSES = [
  'FOUND',
  'REUSED',
  'NOT_FOUND',
  'UNAVAILABLE',
  'NOT_CONFIGURED',
  'QUOTA_EXHAUSTED',
  // add-publicacion-pagada: con tarifa de publicacion el registro se consulta despues del pago.
  'DEFERRED',
] as const;
export type RegistryLookupStatus = (typeof REGISTRY_LOOKUP_STATUSES)[number];

export const REGISTRY_ANOMALIES = ['OWNER_MISMATCH', 'PLEDGE'] as const;
export type RegistryAnomaly = (typeof REGISTRY_ANOMALIES)[number];

export const OWNERSHIP_MATCHES = ['MATCH', 'MISMATCH', 'UNKNOWN'] as const;
export type OwnershipMatch = (typeof OWNERSHIP_MATCHES)[number];

export const ATTRIBUTE_KEYS = [
  'BRAND',
  'MODEL',
  'STYLE',
  'YEAR',
  'COLOR',
  'VIN',
  'ENGINE_NUMBER',
  'DISPLACEMENT_CC',
  'FUEL',
  'DRIVETRAIN',
  'DOORS',
  'CAPACITY',
  'OWNER_ID_HASH',
  'OWNER_NAME',
] as const;
export type AttributeKey = (typeof ATTRIBUTE_KEYS)[number];

export const ATTRIBUTE_SOURCES = ['REGISTRY_DOCUMENT', 'REGISTRY_AGREEMENT', 'SELLER_DECLARED', 'ANALYST'] as const;
export type AttributeSource = (typeof ATTRIBUTE_SOURCES)[number];

export const ENCUMBRANCE_TYPES = ['PLEDGE', 'SEIZURE', 'ANNOTATION', 'COLLISION', 'OTHER'] as const;
export type EncumbranceType = (typeof ENCUMBRANCE_TYPES)[number];

/**
 * NOTARY_DOCUMENT: documento privado de la solicitud de notario aliado (PDF, JPEG o PNG; add-inscripcion-notarios).
 * INSPECTION_PHOTO: foto capturada por el operador del aliado en una inspeccion (add-inspeccion-ia-certificacion).
 */
export const MEDIA_KINDS = [
  'REGISTRY_DOCUMENT',
  'LISTING_PHOTO',
  'IDENTITY_DOCUMENT',
  'NOTARY_DOCUMENT',
  'INSPECTION_PHOTO',
  // add-servicios-carro: fotos del daño para cotizar latonería y pintura (solo las ven su dueño y los talleres).
  'SERVICE_PHOTO',
] as const;
export type MediaKind = (typeof MEDIA_KINDS)[number];

export const MEDIA_STATUSES = ['PENDING_UPLOAD', 'CONFIRMED', 'REJECTED'] as const;
export type MediaStatus = (typeof MEDIA_STATUSES)[number];

export const MEDIA_VISIBILITIES = ['PRIVATE', 'PUBLIC'] as const;
export type MediaVisibility = (typeof MEDIA_VISIBILITIES)[number];

export const PHOTO_SLOT_CODES = [
  'FRONT',
  'REAR',
  'LEFT',
  'RIGHT',
  'FRONT_LEFT',
  'FRONT_RIGHT',
  'REAR_LEFT',
  'REAR_RIGHT',
  'INTERIOR_FRONT',
  'INTERIOR_REAR',
  'DASHBOARD_ODOMETER',
  'ENGINE',
  'TIRES',
  'VIN',
] as const;
export type PhotoSlotCode = (typeof PHOTO_SLOT_CODES)[number];

/**
 * Validacion del angulo de cada foto con el clasificador local (add-captura-guiada-fotos). MISMATCH obliga a repetir la
 * foto; UNCERTAIN y UNAVAILABLE no bloquean y quedan para el analista.
 */
export const PHOTO_ANGLE_STATUSES = ['NOT_CHECKED', 'PENDING', 'MATCH', 'MISMATCH', 'UNCERTAIN', 'UNAVAILABLE'] as const;
export type PhotoAngleStatus = (typeof PHOTO_ANGLE_STATUSES)[number];

export const PHOTO_REVIEW_DECISIONS = ['ACCEPTED', 'REJECTED'] as const;
export type PhotoReviewDecision = (typeof PHOTO_REVIEW_DECISIONS)[number];

export const PHOTO_REJECTION_REASONS = ['WRONG_ANGLE', 'BLURRY', 'TOO_DARK', 'OBSTRUCTED', 'NOT_THE_VEHICLE', 'OTHER'] as const;
export type PhotoRejectionReason = (typeof PHOTO_REJECTION_REASONS)[number];

/** Lo que lee una foto no calza con el vehiculo (solo cuando el servicio del clasificador tiene OCR). */
export const PHOTO_ANOMALIES = ['VIN_MISMATCH', 'ODOMETER_MISMATCH'] as const;
export type PhotoAnomaly = (typeof PHOTO_ANOMALIES)[number];

export const IDENTITY_LEVELS = ['LEVEL_1', 'LEVEL_2', 'LEVEL_3'] as const;
export type IdentityLevel = (typeof IDENTITY_LEVELS)[number];

export const ID_TYPES = ['NATIONAL_ID', 'RESIDENT_ID', 'PASSPORT'] as const;
export type IdType = (typeof ID_TYPES)[number];

export const CONSENT_TYPES = [
  'DATA_PROCESSING',
  'SHARE_INSURANCE_BROKER',
  'SHARE_BANK',
  'PHOTO_LOCATION',
  'MODEL_TRAINING',
] as const;
export type ConsentType = (typeof CONSENT_TYPES)[number];

export const IDENTITY_VERIFICATION_STATUSES = ['CHALLENGE_ISSUED', 'SUBMITTED', 'APPROVED', 'REJECTED', 'EXPIRED'] as const;
export type IdentityVerificationStatus = (typeof IDENTITY_VERIFICATION_STATUSES)[number];

/** Comparacion del perfil con el registro de personas (Credid). Informativa: decide el analista. */
export const REGISTRY_MATCH_STATUSES = [
  'MATCH',
  'NAME_MISMATCH',
  'NOT_FOUND',
  'DOCUMENT_EXPIRED',
  'UNAVAILABLE',
  'NOT_APPLICABLE',
] as const;
export type RegistryMatchStatus = (typeof REGISTRY_MATCH_STATUSES)[number];

/** F persona fisica, J persona juridica, E extranjero. */
export const PERSON_TYPES = ['F', 'J', 'E'] as const;
export type PersonType = (typeof PERSON_TYPES)[number];

/** Tipos de documento que el registro de personas puede consultar (el pasaporte no). */
export const REGISTRY_ID_TYPES = ['NATIONAL_ID', 'RESIDENT_ID'] as const;
export type RegistryIdType = (typeof REGISTRY_ID_TYPES)[number];

export const REGISTRY_REQUEST_STATUSES = ['AWAITING_PAYMENT', 'PENDING', 'FULFILLED', 'CANCELLED'] as const;
export type RegistryRequestStatus = (typeof REGISTRY_REQUEST_STATUSES)[number];

// ---------- Anuncios ----------

/**
 * Filtros de GET /listings y GET /listings/facets (add-busqueda-dinamica, design D1). Las listas viajan como parametro
 * repetido (?brand=Toyota&brand=Nissan). model admite "Marca:Modelo" (par) o solo el modelo. Las banderas solo filtran
 * cuando son true. El rango de precio aplica a los anuncios de la moneda currency (no hay tipo de cambio, design D5).
 */
/**
 * Tipo de vehiculo del anuncio (add-motos-cuadraciclos). ATV = cuadraciclo (incluye UTV). RV = casa rodante: autocaravana,
 * van camperizada o caravana remolcable (add-casas-rodantes).
 */
export const LISTING_CATEGORIES = ['CAR', 'MOTORCYCLE', 'TRUCK', 'VAN', 'ATV', 'RV'] as const;
export type ListingCategory = (typeof LISTING_CATEGORIES)[number];

/** add-atajos-agencia-premium: quién vende y si el vehículo de agencia es nuevo (0 km) o usado. */
export const SELLER_KINDS = ['PRIVATE', 'DEALER'] as const;
export type SellerKind = (typeof SELLER_KINDS)[number];
export const VEHICLE_STOCKS = ['NEW', 'USED'] as const;
export type VehicleStock = (typeof VEHICLE_STOCKS)[number];
/** Kilómetros máximos de un vehículo nuevo (VehicleStock.NEW_MAX_MILEAGE_KM). */
export const NEW_MAX_MILEAGE_KM = 1000;

export interface ListingSearchParams extends PageParams {
  /** Seccion del sitio (add-motos-cuadraciclos): CAR incluye camiones y vans. */
  category?: ListingCategory[];
  /** add-atajos-agencia-premium: atajos Premium, de agencia y nuevos. */
  premium?: boolean;
  sellerKind?: SellerKind;
  stock?: VehicleStock;
  brand?: string[];
  model?: string[];
  /** Codigos del catalogo (add-catalogo-vehiculos): TOYOTA, TOYOTA.COROLLA, TOYOTA.COROLLA.2020.XEI. */
  make?: string[];
  modelCode?: string[];
  version?: string[];
  province?: Province[];
  fuel?: Fuel[];
  transmission?: Transmission[];
  drivetrain?: Drivetrain[];
  bodyType?: BodyType[];
  usage?: VehicleUsage[];
  cargoBodyType?: CargoBodyType[];
  exteriorColor?: ExteriorColor[];
  condition?: VehicleCondition[];
  plateLastDigit?: number[];
  feature?: VehicleFeature[];
  currency?: Currency;
  minPrice?: number;
  maxPrice?: number;
  yearFrom?: number;
  yearTo?: number;
  minMileage?: number;
  maxMileage?: number;
  minDisplacement?: number;
  maxDisplacement?: number;
  minSeats?: number;
  minCargoCapacityKg?: number;
  taxPaid?: boolean;
  inspectionCurrent?: boolean;
  singleOwner?: boolean;
  acceptsTradeIn?: boolean;
  negotiable?: boolean;
  certified?: boolean;
  /** Incluye el traspaso con notario aliado (add-citas-y-compraventa). */
  notarialTransfer?: boolean;
  trustLevel?: TrustLevel;
  q?: string;
  /**
   * Nivel minimo de un certificado de inspeccion vigente (add-inspeccion-ia-certificacion). No es la bandera certified
   * (registro verificado).
   */
  certification?: CertificationLevel;
  /**
   * add-ubicacion-cercania: punto de referencia del canton o distrito del comprador, redondeado a ~1 km, para «Más
   * cercanos» (sort DISTANCE) y «A menos de N km» (radiusKm: 10, 25, 50 o 100).
   */
  nearLat?: number;
  nearLng?: number;
  radiusKm?: number;
  sort?: ListingSort;
}

/**
 * Canton, distrito opcional y punto APROXIMADO del anuncio (add-ubicacion-cercania): el mismo para todos los anuncios
 * de ese canton o distrito, nunca la ubicacion del vendedor.
 */
export interface ListingPlace {
  cantonCode: string;
  cantonName: string;
  districtCode: string | null;
  districtName: string | null;
  latitude: number;
  longitude: number;
}

/** ListingSummary (D9.1 punto 4; add-busqueda-dinamica agrega los datos de la tarjeta de resultados). */
export interface ListingSummary {
  id: Uuid;
  status: ListingStatus;
  title: string | null;
  price: number;
  currency: string;
  modelYear: number | null;
  mileage: number | null;
  brand: string | null;
  model: string | null;
  province: Province | null;
  trustLevel: TrustLevel;
  coverPhotoUrl: string | null;
  vehicleId: Uuid | null;
  fuel: Fuel | null;
  transmission: Transmission | null;
  drivetrain: Drivetrain | null;
  bodyType: BodyType | null;
  taxPaid: boolean | null;
  inspectionCurrent: boolean | null;
  acceptsTradeIn: boolean | null;
  negotiable: boolean;
  condition: VehicleCondition | null;
  publishedAt: IsoDateTime | null;
  /** add-inspeccion-ia-certificacion: nulos si el anuncio no tiene certificado vigente. */
  certificationLevel: CertificationLevel | null;
  certifiedUntil: IsoDateTime | null;
  /** add-promocion-redes: fin del destacado pagado, solo mientras esta vigente; null si no esta destacado. */
  featuredUntil?: IsoDateTime | null;
  /** add-captacion-mercado: rotulo «Bajó de precio», vigencia y venta. */
  previousPrice?: number | null;
  priceDroppedAt?: IsoDateTime | null;
  availabilityConfirmedAt?: IsoDateTime | null;
  pausedAt?: IsoDateTime | null;
  soldVia?: SoldVia | null;
  /** add-motos-cuadraciclos. */
  category?: ListingCategory | null;
  sellerKind?: SellerKind;
  stock?: VehicleStock;
  /** mejoras-ux-revision: la bandeja del backoffice ordena por este dato. */
  updatedAt?: IsoDateTime;
  /** add-sello-trust-verified: el distintivo solo si status es ACTIVE. */
  trustSeal?: ListingTrustSeal | null;
  /** add-plan-maestro-comercial: codigo corto y estable del anuncio («MOT-2587»). */
  publicCode?: string | null;
  /** add-ubicacion-cercania: canton y punto aproximado; null si el vendedor no lo eligio. */
  place?: ListingPlace | null;
  /**
   * add-disponibilidad-publica-precio-tarjeta: ultimo veredicto de precio justo guardado (BELOW, WITHIN o ABOVE); null
   * sin estimacion, con confianza baja o con «Precio a consultar».
   */
  fairPricePosition?: PricePosition | null;
}

/** Estado de la consulta al registro despues del pago (add-publicacion-pagada). */
export const REGISTRY_CHECK_STATUSES = ['NOT_REQUESTED', 'PENDING', 'DONE', 'UNAVAILABLE'] as const;
export type RegistryCheckStatus = (typeof REGISTRY_CHECK_STATUSES)[number];

/** Dato declarado que el registro reemplazo por el oficial. */
export const REGISTRY_CORRECTIONS = ['BRAND', 'MODEL', 'YEAR', 'FUEL'] as const;
export type RegistryCorrection = (typeof REGISTRY_CORRECTIONS)[number];

/**
 * Publicacion pagada y consulta al registro (add-publicacion-pagada). El registro nunca impide publicar: solo confirma
 * los datos y si el vendedor es el titular (confianza alta) o no (confianza baja y aviso para hacer el traspaso).
 */
export interface ListingPublication {
  /** Tarifa de publicacion; null si publicar es gratis. */
  fee: number | null;
  currency: string | null;
  paid: boolean;
  awaitingPayment: boolean;
  /** Solo en la respuesta del envio que abrio o reutilizo el cobro. */
  checkoutUrl: string | null;
  registryCheck: RegistryCheckStatus;
  sellerOwnership: OwnershipMatch | null;
  corrections: RegistryCorrection[];
}

/** Marca, modelo, anio y combustible declarados por el vendedor; el registro los confirma despues del pago. */
export interface DeclaredVehicleRequest {
  brand?: string | null;
  model?: string | null;
  modelYear?: number | null;
  fuel?: Fuel | null;
}

/** Conteo de un valor de una faceta (ListingFacetsResponse.FacetCount). */
export interface FacetCount {
  value: string;
  count: number;
}

/** Modelo de una marca elegida; value es "Marca:Modelo", el valor del parametro model. */
export interface ModelFacetCount {
  brand: string;
  model: string;
  value: string;
  count: number;
}

/** Cuantos anuncios habria si se sumara cada filtro de un toque a los demas. */
export interface FlagCounts {
  taxPaid: number;
  inspectionCurrent: number;
  singleOwner: number;
  acceptsTradeIn: number;
  negotiable: number;
  certified: number;
  notarialTransfer: number;
}

export interface PriceStats {
  currency: string;
  min: number | null;
  max: number | null;
  count: number;
}

export interface RangeStats {
  min: number | null;
  max: number | null;
}

/**
 * GET /listings/facets (add-busqueda-dinamica, design D3): cada grupo se cuenta con todos los filtros menos el suyo.
 * Las marcas llegan todas (las mas publicadas primero, con 0 si los demas filtros las dejan sin anuncios); los
 * catalogos solo traen los valores con anuncios y el portal muestra el resto con 0.
 */
export interface ListingFacets {
  total: number;
  brands: FacetCount[];
  models: ModelFacetCount[];
  provinces: FacetCount[];
  fuels: FacetCount[];
  transmissions: FacetCount[];
  drivetrains: FacetCount[];
  bodyTypes: FacetCount[];
  usages: FacetCount[];
  cargoBodyTypes: FacetCount[];
  exteriorColors: FacetCount[];
  conditions: FacetCount[];
  plateLastDigits: FacetCount[];
  flags: FlagCounts;
  prices: PriceStats[];
  year: RangeStats;
  mileage: RangeStats;
  displacement: RangeStats;
  /**
   * add-inspeccion-ia-certificacion: siempre los tres niveles (CertificationLevel), con los anuncios que tienen un
   * certificado vigente de al menos ese nivel bajo los demas filtros.
   */
  certificationLevels: FacetCount[];
  /**
   * add-catalogo-vehiculos: listas dependientes del catalogo. Todas las marcas activas aparecen (con 0 si no tienen
   * anuncios); los modelos de las marcas elegidas y las versiones de los modelos elegidos, igual.
   */
  makes: CatalogFacetCount[];
  catalogModels: CatalogFacetCount[];
  versions: CatalogFacetCount[];
}

/**
 * Conteo de una marca, modelo o version del catalogo. code es el valor de make, modelCode o version; inCatalog false
 * es un texto de anuncios que todavia no esta en el catalogo (nombre pendiente), que filtra por su slug.
 */
export interface CatalogFacetCount {
  code: string;
  name: string | null;
  parentCode: string | null;
  yearFrom: number | null;
  yearTo: number | null;
  inCatalog: boolean;
  count: number;
}

export interface VehicleAttributeView {
  key: AttributeKey;
  value: string;
  source: AttributeSource;
  verified: boolean;
}

/**
 * Para el dueno incluye las tomas privadas: mediaId siempre, publicUrl solo si ya es publica.
 * Los campos de la validacion del angulo (add-captura-guiada-fotos) llegan nulos para el publico.
 */
export interface ListingPhoto {
  slot: PhotoSlotCode;
  mediaId: Uuid | null;
  publicUrl: string | null;
  angleStatus?: PhotoAngleStatus | null;
  /** Toma que vio el clasificador (una del protocolo u OTHER). */
  detectedSlot?: string | null;
  angleConfidence?: number | null;
  mustBeRepeated?: boolean;
  /** PhotoRejectionReason cuando hay que repetir la foto. */
  repeatReason?: string | null;
  readingAnomaly?: PhotoAnomaly | null;
  reviewDecision?: PhotoReviewDecision | null;
  angleCheckedAt?: IsoDateTime | null;
}

export interface ListingVehicle {
  /** null en la vista pública: el backend solo lo envía al dueño y al backoffice. */
  id: Uuid | null;
  countryCode: string;
  status: VehicleStatus;
  transferBlocked: boolean;
  /** Codigos de gravamen separados por coma (EncumbranceType). */
  transferBlockedReason: string | null;
  registryCheckedAt: IsoDateTime | null;
  attributes: VehicleAttributeView[];
  /**
   * false para el dueno de un borrador cuyos datos registrales vigentes son de otra persona: sin atributos, gravamenes
   * ni fecha del Registro; declara marca, modelo y ano hasta que su propia consulta o la verificacion del anuncio.
   */
  registryDataVisible?: boolean;
}

/**
 * ListingDetail. El publico solo ve PUBLISHED; el dueno ve su anuncio en cualquier estado (D9.1 punto 2).
 * sellerId y los precios recomendados llegan nulos para el publico.
 */
export interface ListingDetail {
  id: Uuid;
  status: ListingStatus;
  title: string | null;
  description: string | null;
  category: ListingCategory | null;
  sellerKind?: SellerKind;
  stock?: VehicleStock;
  sellerId: Uuid | null;
  vehicleId: Uuid | null;
  price: number;
  currency: string;
  recommendedPriceMin: number | null;
  recommendedPriceMax: number | null;
  modelYear: number | null;
  mileage: number | null;
  brand: string | null;
  model: string | null;
  fuel: Fuel | null;
  province: Province | null;
  transmission: Transmission | null;
  trustLevel: TrustLevel;
  negotiable: boolean;
  maintenanceHistory: string | null;
  /** Equipamiento, marchamo, RTV y ficha tecnica declarados por el vendedor (add-caracteristicas-vehiculo). */
  equipment: ListingEquipment;
  vehicle: ListingVehicle | null;
  photos: ListingPhoto[];
  publishedAt: IsoDateTime | null;
  createdAt: IsoDateTime;
  updatedAt: IsoDateTime;
  /** Declarado por el vendedor (add-busqueda-dinamica); null = no declarado. */
  acceptsTradeIn: boolean | null;
  condition: VehicleCondition | null;
  /** Ultimo digito de la placa; la placa completa nunca se expone. */
  plateLastDigit: number | null;
  /** El vendedor incluye el traspaso con un notario aliado (add-citas-y-compraventa). */
  includesNotarialTransfer: boolean;
  /** Quien paga los honorarios del traspaso; null sin traspaso incluido. */
  transferCostPayer: 'SELLER' | 'BUYER' | 'SPLIT' | null;
  /** add-inspeccion-ia-certificacion: certificado vigente o null. El informe esta en /inspections/{inspectionId}/report. */
  certification: ListingCertification | null;
  /** add-catalogo-vehiculos: codigos del catalogo; null si ni la marca coincidio. Los nombres salen del catalogo. */
  catalog: ListingCatalogCodes | null;
  /** add-promocion-redes: fin del destacado pagado, solo mientras esta vigente; null si no esta destacado. */
  featuredUntil?: IsoDateTime | null;
  /** add-captacion-mercado: rotulo «Bajó de precio», vigencia y venta. */
  previousPrice?: number | null;
  priceDroppedAt?: IsoDateTime | null;
  availabilityConfirmedAt?: IsoDateTime | null;
  pausedAt?: IsoDateTime | null;
  soldVia?: SoldVia | null;
  /** add-publicacion-pagada: solo para el vendedor y el backoffice; null para el publico. */
  publication?: ListingPublication | null;
  /** add-sello-trust-verified: sello y las tres revisiones con sus vencimientos. */
  trustSeal?: ListingTrustSeal | null;
  /** add-plan-maestro-comercial: codigo corto y estable del anuncio («MOT-2587»). */
  publicCode?: string | null;
  /** El vendedor recibe compradores por WhatsApp (el numero nunca llega al publico). */
  sellerWhatsapp?: boolean;
  /** Numero elegido por el vendedor (solo dueno y backoffice). */
  contactWhatsapp?: string | null;
  /** add-ubicacion-cercania: canton y punto aproximado; null si el vendedor no lo eligio. */
  place?: ListingPlace | null;
  /**
   * Kilometraje por verificar: explicación del vendedor y decisión del analista. Al público solo le llega
   * `explanationStatus: 'ACCEPTED'` («El vendedor explicó la diferencia»): nunca el texto ni la nota.
   */
  mileageReview?: ListingMileageReview | null;
}

/** PENDING: enviada por el vendedor, sin revisar; ACCEPTED / REJECTED: decisión del analista. */
export type MileageExplanationStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED';

export interface ListingMileageReview {
  explanation: string | null;
  explanationStatus: MileageExplanationStatus | null;
  explanationAt: IsoDateTime | null;
  /** El analista cerró la inconsistencia para el kilometraje declarado hoy. */
  closedAt: IsoDateTime | null;
  note: string | null;
}

/** Decisión del analista sobre un kilometraje por verificar. */
export type MileageReviewDecision = 'ACCEPT_EXPLANATION' | 'REJECT_EXPLANATION' | 'CLOSE';

// ---------- Sello Motoria Trust Verified (add-sello-trust-verified) ----------

/** SUSPENDED (D7): distinto de vencido (EXPIRED) y de no obtenido (INCOMPLETE); se deriva a revision profesional. */
export const TRUST_SEAL_STATUSES = ['ACTIVE', 'INCOMPLETE', 'EXPIRED', 'SUSPENDED'] as const;
export type TrustSealStatus = (typeof TRUST_SEAL_STATUSES)[number];

/** Motivos de la suspension del sello (D7). */
export const TRUST_SEAL_SUSPENSION_REASONS = [
  'VIN_MISMATCH',
  'MECHANICAL_RISK',
  'REGISTRY_IMPEDIMENT',
  'NEW_DAMAGE',
  'CRITICAL_ALERT',
  // Kilometraje declarado que no coincide con la tarjeta confirmada o el historial, sin cerrar por el analista.
  'MILEAGE_INCONSISTENCY',
] as const;
export type TrustSealSuspensionReason = (typeof TRUST_SEAL_SUSPENSION_REASONS)[number];

/** Las tres revisiones del sello, en el orden en que se muestran. */
export const TRUST_SEAL_REVIEWS = ['registry', 'aiInspection', 'mechanicalReview'] as const;
export type TrustSealReviewKey = (typeof TRUST_SEAL_REVIEWS)[number];

/** Una revision: null si nunca se hizo; current si sigue vigente. */
export interface TrustSealReview {
  completedAt: IsoDateTime | null;
  validUntil: IsoDateTime | null;
  current: boolean;
}

/**
 * Sello calculado en el momento de la consulta. validUntil es el primer vencimiento mientras esta ACTIVE. Las
 * observaciones menores (codigos ALERT_*, DAMAGE_*) siempre se muestran; criticalReasons solo llega al vendedor y al
 * backoffice.
 */
export interface ListingTrustSeal {
  status: TrustSealStatus;
  validUntil: IsoDateTime | null;
  registry: TrustSealReview;
  aiInspection: TrustSealReview;
  mechanicalReview: TrustSealReview;
  observations: string[];
  criticalReasons: string[] | null;
  /** Motivos mientras esta SUSPENDED (visibles para todos); vacio en otro estado. */
  suspensionReasons?: TrustSealSuspensionReason[];
  suspendedSince?: IsoDateTime | null;
  /** Lo que hizo el backoffice con la suspension (solo vendedor y backoffice). */
  review?: TrustSealProfessionalReview | null;
  /** Quien reporto el riesgo mecanico mientras esta SUSPENDED: el taller o la tarjeta TIVE de DEKRA (publico). */
  mechanicalRiskSources?: ('WORKSHOP' | 'TIVE_DEKRA')[];
}

export interface TrustSealProfessionalReview {
  damageReportedAt: IsoDateTime | null;
  damageReportedBy: string | null;
  damageReportNote: string | null;
  liftedAt: IsoDateTime | null;
  liftedBy: string | null;
  liftNote: string | null;
}

/** Fila de la cola «Sellos suspendidos» del backoffice (D7). */
export interface SuspendedTrustSeal {
  listingId: Uuid;
  publicCode: string | null;
  title: string | null;
  brand: string | null;
  model: string | null;
  modelYear: number | null;
  listingStatus: ListingStatus;
  suspendedSince: IsoDateTime | null;
  suspensionReasons: TrustSealSuspensionReason[];
  criticalReasons: string[];
  damageReportedAt: IsoDateTime | null;
  damageReportNote: string | null;
}

/** Codigos de marca, modelo y version del catalogo (cada nivel null si no coincidio). */
export interface ListingCatalogCodes {
  makeCode: string;
  modelCode: string | null;
  versionCode: string | null;
}

export interface ListingCertification {
  certificationId: Uuid;
  inspectionId: Uuid;
  level: CertificationLevel;
  validUntil: IsoDateTime;
}

/**
 * Cuerpo de POST /listings y PUT /listings/{id}; title y description pueden ir vacios en DRAFT.
 * equipment es opcional: si se omite, el backend conserva el equipamiento guardado; si va, lo reemplaza completo.
 */
export interface ListingUpsertRequest {
  vehicleId: Uuid;
  price: number;
  currency: Currency;
  mileage: number;
  province: Province;
  transmission: Transmission;
  maintenanceHistory: string;
  negotiable: boolean;
  title: string;
  description: string;
  equipment?: ListingEquipmentRequest;
  /** Se recibe vehiculo como parte de pago; null = no declarado (add-busqueda-dinamica). */
  acceptsTradeIn?: boolean | null;
  condition?: VehicleCondition | null;
  /** add-motos-cuadraciclos: null o ausente = CAR al crear y sin cambio al actualizar. */
  category?: ListingCategory | null;
  /** add-atajos-agencia-premium: NEW solo para agencias (0 km); null = sin cambio. */
  stock?: VehicleStock | null;
  /**
   * add-ubicacion-cercania: canton (y distrito opcional) de la provincia del anuncio. Ausente al actualizar conserva el
   * guardado mientras la provincia no cambie.
   */
  cantonCode?: string | null;
  districtCode?: string | null;
}

export interface CopySuggestion {
  inferenceId: Uuid;
  title: string;
  description: string;
}

// ---------- Vehiculo ----------

export interface Encumbrance {
  type: EncumbranceType;
  description: string | null;
  blocksTransfer: boolean;
  page: number | null;
}

export interface Fee {
  amount: number;
  currency: string;
}

/** Vista del vendedor: sin datos del propietario, VIN ni numero de motor. */
export interface Vehicle {
  id: Uuid;
  countryCode: string;
  plate: string;
  status: VehicleStatus;
  reviewReason: ReviewReason | null;
  rejectionReason: string | null;
  transferBlocked: boolean;
  /** Codigos de gravamen separados por coma (EncumbranceType). */
  transferBlockedReason: string | null;
  registryCheckedAt: IsoDateTime | null;
  attributes: VehicleAttributeView[];
  encumbrances: Encumbrance[];
  /** Tarifa de "que Motoria lo obtenga"; null mientras no este configurada. */
  registryRequestFee: Fee | null;
  registryRequestOpen: boolean;
  /** null en la vista minima. */
  ownerMatch: OwnershipMatch | null;
  /**
   * false en la vista minima: quien registro la placa pero no aporto los datos registrales vigentes (ni es su dueno
   * verificado) solo ve id, pais, placa y estado; sin atributos, gravamenes, dueno ni fechas del Registro.
   */
  registryDataVisible: boolean;
}

export interface CreateVehicleRequest {
  countryCode: string;
  plate: string;
}

/** Respuesta de POST /vehicles/{id}/registry-lookup (nunca 5xx por fallas del registro). */
export interface RegistryLookupResult {
  registryLookupStatus: RegistryLookupStatus;
  /** Codigo estable (VEHICLE_REGISTRY_*) cuando el registro no pudo responder. */
  errorCode: string | null;
  anomalies: RegistryAnomaly[];
  vehicle: Vehicle;
}

export interface RegistryRequestTask {
  id: Uuid;
  vehicleId: Uuid;
  countryCode: string;
  plate: string;
  status: RegistryRequestStatus;
  acceptedFee: Fee | null;
  requestedBy: Uuid | null;
  documentMediaId: Uuid | null;
  fulfilledAt: IsoDateTime | null;
  createdAt: IsoDateTime;
  /** add-cobros-motoria: cobro de la tarifa; checkoutUrl solo en la respuesta que crea la solicitud. */
  chargeId: Uuid | null;
  checkoutUrl: string | null;
}

// ---------- Media ----------

export interface PhotoSlot {
  code: PhotoSlotCode;
  required: boolean;
  order: number;
  instructionKey: string;
  /** CAR, MOTORCYCLE, ATV o RV (add-motos-cuadraciclos, add-casas-rodantes). */
  category?: string | null;
}

export interface UploadRequest {
  kind: MediaKind;
  contentType: string;
  sizeBytes: number;
  photoSlot?: PhotoSlotCode;
}

export interface UploadTicket {
  mediaId: Uuid;
  uploadUrl: string;
  expiresAt: IsoDateTime;
  /** Cabeceras firmadas con la URL que hay que enviar tal cual (p. ej. x-amz-server-side-encryption). */
  uploadHeaders?: Record<string, string>;
}

export interface Media {
  id: Uuid;
  kind: MediaKind;
  photoSlot: PhotoSlotCode | null;
  contentType: string;
  sizeBytes: number;
  sha256: string | null;
  width: number | null;
  height: number | null;
  visibility: MediaVisibility;
  status: MediaStatus;
  publicUrl: string | null;
  confirmedAt: IsoDateTime | null;
}

export interface ReadUrl {
  url: string;
  expiresAt: IsoDateTime;
}

export interface PhotoSlotUpdateRequest {
  required: boolean;
  order: number;
  instructionKey: string;
}

// ---------- Usuario ----------

export interface Profile {
  id: Uuid;
  fullName: string | null;
  idType: IdType | null;
  idNumberLast4: string | null;
  phone: string | null;
  email: string | null;
  countryCode: string | null;
  identityLevel: IdentityLevel;
}

/** idType e idNumber son opcionales: si no vienen, se conservan los guardados (D9.1 punto 8). */
export interface ProfileUpdateRequest {
  fullName: string;
  idType?: IdType;
  idNumber?: string;
  phone?: string;
  countryCode: string;
}

/** Un elemento por tipo; currentTextVersion es la version vigente del texto (D9.1 punto 9). */
export interface Consent {
  type: ConsentType;
  currentTextVersion: string;
  textVersion: string | null;
  granted: boolean;
  decidedAt: IsoDateTime | null;
}

export interface ConsentRequest {
  type: ConsentType;
  textVersion: string;
  granted: boolean;
}

export interface IdentityChallenge {
  id: Uuid;
  challengeCode: string;
  expiresAt: IsoDateTime;
}

export interface IdentityVerificationSubmit {
  documentFrontMediaId: Uuid;
  documentBackMediaId: Uuid;
  selfieMediaId: Uuid;
}

export interface IdentityVerification {
  id: Uuid;
  status: IdentityVerificationStatus;
  challengeCode: string | null;
  expiresAt: IsoDateTime | null;
  submittedAt: IsoDateTime | null;
  reviewedAt: IsoDateTime | null;
  rejectionReason: string | null;
}

/** Vista del analista; las imagenes se abren con GET /media/{id}/read-url (auditado). */
export interface BackofficeIdentityVerification {
  id: Uuid;
  userId: Uuid;
  fullName: string | null;
  idType: IdType | null;
  idNumberLast4: string | null;
  status: IdentityVerificationStatus;
  challengeCode: string | null;
  documentFrontMediaId: Uuid | null;
  documentBackMediaId: Uuid | null;
  selfieMediaId: Uuid | null;
  submittedAt: IsoDateTime | null;
  reviewedBy: string | null;
  reviewedAt: IsoDateTime | null;
  rejectionReason: string | null;
  registryStatus: RegistryMatchStatus | null;
  registryProvider: string | null;
  registryPersonType: PersonType | null;
  registryFullName: string | null;
  /** Fecha sin hora (yyyy-MM-dd). */
  registryDocumentExpiresOn: string | null;
  registryCheckedAt: IsoDateTime | null;
}

// ---------- Backoffice: registro de personas ----------

export interface PersonRegistryLookupRequest {
  idType: RegistryIdType;
  idNumber: string;
  reason: string;
  refresh?: boolean;
}

export interface PersonRegistryLookup {
  found: boolean;
  provider: string;
  personType: PersonType | null;
  fullName: string | null;
  /** Fecha sin hora (yyyy-MM-dd). */
  documentExpiresOn: string | null;
  documentExpired: boolean;
  nationality: string | null;
  checkedAt: IsoDateTime;
  fromCache: boolean;
}

// ---------- Backoffice: revision registral ----------

export interface RegistryReviewSummary {
  vehicleId: Uuid;
  countryCode: string;
  plate: string;
  status: VehicleStatus;
  reviewReason: ReviewReason | null;
  documentMediaId: Uuid | null;
  updatedAt: IsoDateTime | null;
}

/** Pagina del documento renderizada en el servidor; imageUrl es privada y de corta duracion. */
export interface ReviewPage {
  page: number;
  mediaId: Uuid;
  imageUrl: string;
  expiresAt: IsoDateTime;
}

export interface ReviewAttribute {
  key: AttributeKey;
  value: string;
  source: AttributeSource;
  confidence: number | null;
  page: number | null;
  aiValue: string | null;
  correctedBy: string | null;
}

export interface RegistryReviewDetail {
  vehicleId: Uuid;
  countryCode: string;
  plate: string;
  status: VehicleStatus;
  reviewReason: ReviewReason | null;
  rejectionReason: string | null;
  documentMediaId: Uuid | null;
  documentDate: IsoDate | null;
  inferenceId: Uuid | null;
  pages: ReviewPage[];
  attributes: ReviewAttribute[];
  encumbrances: Encumbrance[];
  /** AGREEMENT: datos del convenio, sin documento ni paginas. */
  registrySource: RegistrySource | null;
}

// ---------- Backoffice: revision del angulo de las fotos (add-captura-guiada-fotos) ----------

export interface PhotoReviewItem {
  listingId: Uuid;
  listingStatus: ListingStatus;
  vehicleId: Uuid;
  declaredMileage: number | null;
  slot: PhotoSlotCode;
  mediaId: Uuid;
  publicUrl: string;
  angleStatus: PhotoAngleStatus;
  detectedSlot: string | null;
  angleConfidence: number | null;
  /** PhotoRejectionReason de un MISMATCH o codigo PHOTO_CLASSIFIER_* de un UNAVAILABLE. */
  angleReason: string | null;
  angleModelVersion: string | null;
  readVin: string | null;
  readOdometerKm: number | null;
  readingAnomaly: PhotoAnomaly | null;
  reviewDecision: PhotoReviewDecision | null;
  reviewReason: PhotoRejectionReason | null;
  angleCheckedAt: IsoDateTime | null;
  updatedAt: IsoDateTime | null;
}

/** reason es obligatorio cuando decision es REJECTED. */
export interface PhotoReviewRequest {
  decision: PhotoReviewDecision;
  reason?: PhotoRejectionReason;
}

// ---------- F2: inspeccion, certificacion y aliados (design D9 de add-inspeccion-ia-certificacion) ----------

export const CERTIFICATION_LEVELS = ['AI_INSPECTED', 'PARTNER_INSPECTED', 'MOTORIA_CERTIFIED'] as const;
export type CertificationLevel = (typeof CERTIFICATION_LEVELS)[number];

export const INSPECTION_LEVELS = ['NOT_CERTIFIED', 'AI_INSPECTED', 'PARTNER_INSPECTED', 'MOTORIA_CERTIFIED'] as const;
export type InspectionLevel = (typeof INSPECTION_LEVELS)[number];

export const INSPECTION_MODES = ['REMOTE', 'PARTNER'] as const;
export type InspectionMode = (typeof INSPECTION_MODES)[number];

export const INSPECTION_STATUSES = [
  'AWAITING_PAYMENT',
  'AWAITING_APPOINTMENT',
  'SCHEDULED',
  'CAPTURING',
  'ANALYZING',
  'IN_REVIEW',
  'COMPLETED',
  'REJECTED',
  'CANCELLED',
] as const;
export type InspectionStatus = (typeof INSPECTION_STATUSES)[number];

export const MATCH_RESULTS = ['MATCH', 'MISMATCH', 'UNREADABLE', 'UNKNOWN'] as const;
export type MatchResult = (typeof MATCH_RESULTS)[number];

export const DAMAGE_TYPES = ['SCRATCH', 'DENT', 'CRACK', 'CORROSION', 'NON_ORIGINAL_PAINT', 'PANEL_MISALIGNMENT'] as const;
export type DamageType = (typeof DAMAGE_TYPES)[number];

export const DAMAGE_SEVERITIES = ['MINOR', 'MODERATE', 'SEVERE', 'STRUCTURAL'] as const;
export type DamageSeverity = (typeof DAMAGE_SEVERITIES)[number];

export const VEHICLE_PANELS = [
  'FRONT_BUMPER',
  'REAR_BUMPER',
  'HOOD',
  'ROOF',
  'TRUNK_LID',
  'GRILLE',
  'WINDSHIELD',
  'REAR_WINDOW',
  'SIDE_WINDOW',
  'FRONT_LEFT_FENDER',
  'FRONT_RIGHT_FENDER',
  'FRONT_LEFT_DOOR',
  'FRONT_RIGHT_DOOR',
  'REAR_LEFT_DOOR',
  'REAR_RIGHT_DOOR',
  'REAR_LEFT_QUARTER',
  'REAR_RIGHT_QUARTER',
  'LEFT_ROCKER',
  'RIGHT_ROCKER',
  'LEFT_HEADLIGHT',
  'RIGHT_HEADLIGHT',
  'LEFT_TAILLIGHT',
  'RIGHT_TAILLIGHT',
  'LEFT_MIRROR',
  'RIGHT_MIRROR',
  'WHEEL_TIRE',
  'INTERIOR',
  'ENGINE_BAY',
  'UNDERBODY',
  'OTHER',
] as const;
export type VehiclePanel = (typeof VEHICLE_PANELS)[number];

export const FINDING_SOURCES = ['AI', 'ANALYST'] as const;
export type FindingSource = (typeof FINDING_SOURCES)[number];

export const FINDING_STATUSES = ['PROPOSED', 'CONFIRMED', 'DISMISSED'] as const;
export type FindingStatus = (typeof FINDING_STATUSES)[number];

export const ALERT_CODES = [
  'AI_ANALYSIS_FAILED',
  'LOW_CONFIDENCE',
  'ODOMETER_UNREADABLE',
  'ODOMETER_ROLLBACK',
  'ODOMETER_BELOW_DECLARED_HISTORY',
  'ODOMETER_DECLARED_MISMATCH',
  'VIN_MISMATCH',
  'VIN_UNREADABLE',
  'PLATE_MISMATCH',
  'COLOR_MISMATCH',
  'PHOTO_REUSED',
  'PHOTO_OTHER_VEHICLE',
  'PHOTO_EDIT_SUSPECTED',
  'PHOTO_METADATA_MISSING',
  'STRUCTURAL_DAMAGE',
  'CAPTURE_OUTSIDE_PARTNER',
  'CAPTURE_LOCATION_MISSING',
  'OBD_ACTIVE_CODES',
  'CHECKLIST_FAILED',
  'CHECKLIST_INCOMPLETE',
] as const;
export type AlertCode = (typeof ALERT_CODES)[number];

/** Motivos de revision: los codigos de alerta mas MANUAL_REVIEW_DEFAULT. */
export type InspectionReviewReason = AlertCode | 'MANUAL_REVIEW_DEFAULT';

export const ALERT_SEVERITIES = ['LOW', 'MEDIUM', 'HIGH'] as const;
export type AlertSeverity = (typeof ALERT_SEVERITIES)[number];

export const ALERT_STATUSES = ['OPEN', 'CONFIRMED', 'DISMISSED'] as const;
export type AlertStatus = (typeof ALERT_STATUSES)[number];

export const CHECKLIST_OUTCOMES = ['PASS', 'ATTENTION', 'FAIL', 'NOT_CHECKED'] as const;
export type ChecklistOutcome = (typeof CHECKLIST_OUTCOMES)[number];

export const CHECKLIST_CATEGORIES = [
  'ENGINE',
  'TRANSMISSION',
  'BRAKES',
  'SUSPENSION',
  'TIRES',
  'ELECTRICAL',
  'COMFORT',
  'OBD',
] as const;
export type ChecklistCategory = (typeof CHECKLIST_CATEGORIES)[number];

export const FAIL_EFFECTS = ['NONE', 'CAP_LEVEL'] as const;
export type FailEffect = (typeof FAIL_EFFECTS)[number];

export const ODOMETER_STATUSES = ['CONSISTENT', 'INCONSISTENT', 'UNREADABLE'] as const;
export type OdometerStatus = (typeof ODOMETER_STATUSES)[number];

export const CERTIFICATION_STATUSES = ['ACTIVE', 'SUPERSEDED', 'REVOKED', 'EXPIRED'] as const;
export type CertificationStatus = (typeof CERTIFICATION_STATUSES)[number];

export const PARTNER_STATUSES = ['PENDING', 'ACTIVE', 'SUSPENDED'] as const;
export type PartnerStatus = (typeof PARTNER_STATUSES)[number];

// add-servicios-carro: DETAILING, BODY_PAINT (latonería y pintura), WRAP y TINT_PPF (polarizado y PPF) ofrecen servicios.
export const PARTNER_KINDS = ['CAR_WASH', 'WORKSHOP', 'PHOTO_CENTER', 'DETAILING', 'BODY_PAINT', 'WRAP', 'TINT_PPF'] as const;
export type PartnerKind = (typeof PARTNER_KINDS)[number];

export const PARTNER_SERVICES = ['PHOTO_SESSION', 'MECHANICAL_CHECK'] as const;
export type PartnerService = (typeof PARTNER_SERVICES)[number];

/**
 * Cita de inspeccion con un aliado (modulo partner). No es la cita comprador-vendedor en un punto seguro
 * (AppointmentStatus de add-citas-y-compraventa, en appointments.ts). Los dias de trabajo usan WeekDay de notary.ts.
 */
export const PARTNER_APPOINTMENT_STATUSES = ['BOOKED', 'CHECKED_IN', 'COMPLETED', 'CANCELLED', 'NO_SHOW'] as const;
export type PartnerAppointmentStatus = (typeof PARTNER_APPOINTMENT_STATUSES)[number];

export interface InspectionOptions {
  listingId: Uuid;
  eligible: boolean;
  blockers: string[];
  missingSlots: PhotoSlotCode[];
  activeInspectionId: Uuid | null;
  /** null: sin cargo durante el piloto. */
  remoteFee: Fee | null;
  partnerFee: Fee | null;
  validityDays: number;
}

export interface CreateInspectionRequest {
  listingId: Uuid;
  mode: InspectionMode;
  acceptedFee?: number;
}

export interface InspectionAppointment {
  id: Uuid;
  partnerId: Uuid;
  partnerName: string | null;
  startsAt: IsoDateTime;
  endsAt: IsoDateTime;
  status: PartnerAppointmentStatus;
}

export interface InspectionCertificationView {
  id: Uuid;
  level: CertificationLevel;
  status: CertificationStatus;
  issuedAt: IsoDateTime;
  validUntil: IsoDateTime;
  valid: boolean;
}

/** Vista del vendedor y del operador (sin alertas). */
export interface Inspection {
  id: Uuid;
  listingId: Uuid;
  vehicleId: Uuid;
  plate: string;
  mode: InspectionMode;
  status: InspectionStatus;
  declaredMileage: number | null;
  acceptedFee: Fee | null;
  appointment: InspectionAppointment | null;
  partnerSeal: boolean;
  finalLevel: InspectionLevel | null;
  rejectionReason: string | null;
  certification: InspectionCertificationView | null;
  createdAt: IsoDateTime;
  submittedAt: IsoDateTime | null;
  analyzedAt: IsoDateTime | null;
  decidedAt: IsoDateTime | null;
  /** add-cobros-motoria: cobro de la tarifa; checkoutUrl solo en la respuesta que crea la inspeccion. */
  chargeId: Uuid | null;
  checkoutUrl: string | null;
}

export interface InspectionSummary {
  id: Uuid;
  listingId: Uuid;
  plate: string;
  mode: InspectionMode;
  status: InspectionStatus;
  proposedLevel: InspectionLevel | null;
  finalLevel: InspectionLevel | null;
  reviewReasons: InspectionReviewReason[];
  aiConfidence: number | null;
  rejectionReason: string | null;
  createdAt: IsoDateTime;
  updatedAt: IsoDateTime;
}

export interface ChecklistItem {
  code: string;
  category: ChecklistCategory;
  required: boolean;
  order: number;
  labelKey: string;
  failEffect: FailEffect;
  active: boolean;
}

export interface ChecklistResultView {
  code: string;
  result: ChecklistOutcome;
  notes: string | null;
}

// add-lectura-obd: la vista del codigo OBD vive en obd.ts (descripcion del catalogo, del escaner, estado y gravedad).
export type { ObdCodeView } from './obd';

export interface CapturedPhoto {
  slot: PhotoSlotCode;
  mediaId: Uuid;
  capturedAt: IsoDateTime | null;
  distanceMeters: number | null;
  outsideGeofence: boolean;
  locationMissing: boolean;
}

export interface CaptureSession {
  inspectionId: Uuid;
  status: InspectionStatus;
  countryCode: string;
  plate: string;
  brand: string | null;
  model: string | null;
  year: string | null;
  partnerName: string | null;
  mechanicalCheckOffered: boolean;
  slots: PhotoSlot[];
  photos: CapturedPhoto[];
  checklistItems: ChecklistItem[];
  checklistResults: ChecklistResultView[];
  obdCodes: ObdCodeView[];
  /** Ultimo reporte del escaner importado (add-lectura-obd). */
  obdReport?: ObdReportSummary | null;
}

export interface CapturePhotoRequest {
  mediaId: Uuid;
  latitude?: number;
  longitude?: number;
  accuracyMeters?: number;
  capturedAt?: IsoDateTime;
}

export interface SaveChecklistRequest {
  items: { code: string; result: ChecklistOutcome; notes?: string }[];
  /** Codigos escritos a mano; el estado se conserva si el codigo vino de un reporte importado. */
  obdCodes: { code: string; description?: string; status?: ObdCodeStatus; faultByte?: string }[];
}

export interface ReviewPhotoView {
  slot: PhotoSlotCode;
  mediaId: Uuid;
  publicUrl: string | null;
  source: 'SELLER_UPLOAD' | 'PARTNER_CAPTURE';
  status: 'ACCEPTED' | 'REJECTED';
  rejectionReason: string | null;
  similarMediaId: Uuid | null;
  similarityDistance: number | null;
  distanceMeters: number | null;
  outsideGeofence: boolean;
  capturedBy: Uuid | null;
  capturedAt: IsoDateTime | null;
}

export interface DamageFindingView {
  id: Uuid;
  panel: VehiclePanel;
  damageType: DamageType;
  severity: DamageSeverity;
  slot: PhotoSlotCode | null;
  boxX: number | null;
  boxY: number | null;
  boxWidth: number | null;
  boxHeight: number | null;
  confidence: number | null;
  costMin: number | null;
  costMax: number | null;
  currency: string | null;
  source: FindingSource;
  status: FindingStatus;
  notes: string | null;
}

export interface InspectionAlertView {
  id: Uuid;
  code: AlertCode;
  severity: AlertSeverity;
  fraudSignal: boolean;
  blocking: boolean;
  detail: string | null;
  status: AlertStatus;
  resolvedBy: string | null;
  resolvedAt: IsoDateTime | null;
  resolutionNote: string | null;
}

export interface InspectionReadings {
  odometerKm: number | null;
  odometerConfidence: number | null;
  odometerSource: 'SELLER_DECLARED' | 'AI_PHOTO' | 'ANALYST' | null;
  declaredMileage: number | null;
  priorConfirmedMaxKm: number | null;
  priorDeclaredMaxKm: number | null;
  vinObserved: string | null;
  vinConfidence: number | null;
  vinMatch: MatchResult | null;
  registryVin: string | null;
  plateObserved: string | null;
  plateConfidence: number | null;
  plateMatch: MatchResult | null;
  registryPlate: string | null;
  colorObserved: string | null;
  colorConfidence: number | null;
  colorMatch: MatchResult | null;
  registryColor: string | null;
}

export interface InspectionReviewDetail {
  inspection: Inspection;
  brand: string | null;
  model: string | null;
  year: string | null;
  photos: ReviewPhotoView[];
  findings: DamageFindingView[];
  alerts: InspectionAlertView[];
  readings: InspectionReadings;
  checklistResults: ChecklistResultView[];
  obdCodes: ObdCodeView[];
  obdReport?: ObdReportSummary | null;
  ai: {
    inferenceId: Uuid | null;
    provider: string | null;
    model: string | null;
    promptVersion: string | null;
    confidence: number | null;
    analyzedAt: IsoDateTime | null;
  };
  proposedLevel: InspectionLevel | null;
  maxLevel: InspectionLevel | null;
  reviewReasons: InspectionReviewReason[];
  reviewer: string | null;
  decisionNotes: string | null;
  sellerId: Uuid;
  checkedInBy: Uuid | null;
}

export interface CorrectReadingsRequest {
  odometerKm?: number;
  vin?: string;
  plate?: string;
  color?: string;
}

export interface AddFindingRequest {
  panel: VehiclePanel;
  damageType: DamageType;
  severity: DamageSeverity;
  slot?: PhotoSlotCode;
  notes?: string;
}

/** Informe para el comprador: sin VIN, placa, datos del propietario ni alertas de fraude. */
export interface InspectionReport {
  inspectionId: Uuid;
  status: InspectionStatus;
  level: InspectionLevel | null;
  certificationId: Uuid | null;
  certificationStatus: CertificationStatus | null;
  certificationValid: boolean;
  issuedAt: IsoDateTime | null;
  validUntil: IsoDateTime | null;
  mode: InspectionMode;
  partner: { name: string; kind: PartnerKind; province: Province } | null;
  partnerSeal: boolean;
  analyzedAt: IsoDateTime | null;
  decidedAt: IsoDateTime | null;
  reviewedByAnalyst: boolean;
  model: { provider: string | null; model: string | null; promptVersion: string | null };
  vehicle: { brand: string | null; model: string | null; year: string | null };
  photos: { slot: PhotoSlotCode; publicUrl: string }[];
  findings: {
    panel: VehiclePanel;
    damageType: DamageType;
    severity: DamageSeverity;
    slot: PhotoSlotCode | null;
    boxX: number | null;
    boxY: number | null;
    boxWidth: number | null;
    boxHeight: number | null;
    costMin: number | null;
    costMax: number | null;
    source: FindingSource;
  }[];
  totalCostMin: number | null;
  totalCostMax: number | null;
  currency: string | null;
  odometerKm: number | null;
  odometerStatus: OdometerStatus;
  vinMatch: MatchResult | null;
  plateMatch: MatchResult | null;
  colorMatch: MatchResult | null;
  checklist: {
    code: string;
    labelKey: string | null;
    category: ChecklistCategory | null;
    result: ChecklistOutcome;
    notes: string | null;
  }[];
  obdCodes: ObdCodeView[];
}

export interface CertificationVerification {
  id: Uuid;
  inspectionId: Uuid;
  level: CertificationLevel;
  status: CertificationStatus;
  valid: boolean;
  issuedAt: IsoDateTime;
  validUntil: IsoDateTime;
  /** add-sello-trust-verified: sello del anuncio en este momento (sin datos personales); null si no se conoce. */
  trustSeal?: {
    status: TrustSealStatus;
    validUntil: IsoDateTime | null;
    registryValidUntil: IsoDateTime | null;
    aiInspectionValidUntil: IsoDateTime | null;
    mechanicalReviewValidUntil: IsoDateTime | null;
    observations: string[];
    suspensionReasons?: string[];
    suspendedSince?: IsoDateTime | null;
  } | null;
}

export interface PartnerSummary {
  id: Uuid;
  name: string;
  kind: PartnerKind;
  province: Province;
  address: string;
  latitude: number;
  longitude: number;
  services: PartnerService[];
  openingTime: string;
  closingTime: string;
  workingDays: WeekDay[];
  slotMinutes: number;
}

export interface AvailabilitySlot {
  startsAt: IsoDateTime;
  endsAt: IsoDateTime;
  remaining: number;
}

export interface PartnerAvailability {
  partnerId: Uuid;
  date: IsoDate;
  zone: string;
  slots: AvailabilitySlot[];
}

/** Cuerpo de POST /partners y PUT /admin/partners/{id}; horas locales HH:mm. */
export interface PartnerProfileRequest {
  legalName: string;
  legalId: string;
  kind: PartnerKind;
  countryCode: string;
  province: Province;
  address: string;
  latitude: number;
  longitude: number;
  geofenceRadiusMeters?: number;
  phone: string;
  email: string;
  services: PartnerService[];
  dailyCapacity: number;
  bays: number;
  slotMinutes: number;
  openingTime: string;
  closingTime: string;
  workingDays: WeekDay[];
}

export interface Partner {
  id: Uuid;
  legalName: string;
  legalId: string;
  kind: PartnerKind;
  countryCode: string;
  province: Province;
  address: string;
  latitude: number;
  longitude: number;
  geofenceRadiusMeters: number;
  phone: string;
  email: string;
  services: PartnerService[];
  dailyCapacity: number;
  bays: number;
  slotMinutes: number;
  openingTime: string;
  closingTime: string;
  workingDays: WeekDay[];
  status: PartnerStatus;
  documentsVerified: boolean;
  protocolTrainedAt: IsoDateTime | null;
  approvedBy: string | null;
  approvedAt: IsoDateTime | null;
  suspensionReason: string | null;
  qualityAlert: boolean;
  qualityAlertAt: IsoDateTime | null;
  createdAt: IsoDateTime;
}

export interface PartnerMetrics {
  windowDays: number;
  completedSessions: number;
  noShows: number;
  cancellations: number;
  photosTotal: number;
  photosRejected: number;
  rejectedRatio: number;
  averageSessionMinutes: number;
  captureAlerts: number;
  alert: boolean;
}

export interface PartnerDetail {
  partner: Partner;
  operators: { userId: Uuid; active: boolean; createdAt: IsoDateTime }[];
  metrics: PartnerMetrics;
}

export interface PartnerAppointment {
  id: Uuid;
  partnerId: Uuid;
  partnerName: string;
  inspectionId: Uuid;
  startsAt: IsoDateTime;
  endsAt: IsoDateTime;
  service: PartnerService;
  status: PartnerAppointmentStatus;
  checkedInAt: IsoDateTime | null;
  completedAt: IsoDateTime | null;
  /** Vehiculo de la cita (los mismos datos que la sesion de captura); null si no se conocen. */
  plate: string | null;
  brand: string | null;
  model: string | null;
  year: string | null;
}

export interface ChecklistItemUpdateRequest {
  category: ChecklistCategory;
  required: boolean;
  order: number;
  labelKey: string;
  failEffect: FailEffect;
  active: boolean;
}

// ---------- Cobros de Motoria (add-cobros-motoria) ----------

export const CHARGE_STATUSES = ['PENDING', 'PAID', 'FAILED', 'EXPIRED', 'REFUND_PENDING', 'REFUNDED'] as const;
export type ChargeStatus = (typeof CHARGE_STATUSES)[number];

export const CHARGE_PURPOSES = [
  'REGISTRY_REQUEST',
  'INSPECTION',
  'PROMOTION',
  'LISTING_PUBLICATION',
  'VERIFICATION_ORDER',
  'INCLUDED_WARRANTY',
  'ASSISTED_SALE',
  'NOTARY_FEES',
  'PARTS_ORDER',
  // add-gama-alta-coleccion: depósito de reserva de un vehículo de colección.
  'COLLECTION_DEPOSIT',
  // add-servicios-carro: reserva de un servicio, pack mixto o producto con instalación.
  'CAR_SERVICE',
] as const;
export type ChargePurpose = (typeof CHARGE_PURPOSES)[number];

/** Cobro de una tarifa de Motoria. checkoutUrl solo mientras se puede pagar. */
export interface Charge {
  id: Uuid;
  purpose: ChargePurpose;
  referenceId: Uuid;
  status: ChargeStatus;
  amount: number;
  currency: string;
  description: string;
  checkoutUrl: string | null;
  expiresAt: IsoDateTime;
  paidAt: IsoDateTime | null;
  refundedAt: IsoDateTime | null;
  /** Proveedor de desarrollo o simulador de OmniaBrain: el portal muestra un pago simulado. */
  sandbox: boolean;
  createdAt: IsoDateTime;
  /** Proveedor del cobro (sandbox, omniabrain...). Opcional para respuestas anteriores. */
  provider?: string;
  /** Comprobante electronico emitido por OmniaBrain (add-integracion-omniabrain D3). */
  invoiceKey?: string | null;
  invoiceUrl?: string | null;
  /** Nota de credito del reembolso. */
  creditNoteKey?: string | null;
  creditNoteUrl?: string | null;
  /**
   * El pago se hace con un formulario firmado que el navegador envia a la pagina del procesador (CyberSource Secure
   * Acceptance, add-pagos-cybersource): el portal pide los campos y envia el formulario.
   */
  checkoutForm?: boolean;
}

// ---------- Destacados y piezas para redes (add-promocion-redes) ----------

/** Planes de destacado (PromotionPlan del backend). */
export const PROMOTION_PLANS = ['FEATURED_7', 'FEATURED_15'] as const;
export type PromotionPlan = (typeof PROMOTION_PLANS)[number];

export const PROMOTION_STATUSES = ['AWAITING_PAYMENT', 'ACTIVE', 'EXPIRED', 'CANCELLED'] as const;
export type PromotionStatus = (typeof PROMOTION_STATUSES)[number];

export const SOCIAL_NETWORKS = ['INSTAGRAM', 'FACEBOOK', 'TIKTOK'] as const;
export type SocialNetwork = (typeof SOCIAL_NETWORKS)[number];

export const SOCIAL_POST_STATUSES = ['PENDING_RENDER', 'DRAFT', 'APPROVED', 'PUBLISHED', 'REJECTED', 'FAILED'] as const;
export type SocialPostStatus = (typeof SOCIAL_POST_STATUSES)[number];

/** PORTRAIT es 4:5 (Instagram y Facebook); VERTICAL es 9:16 (TikTok). */
export type SocialPostAspect = 'PORTRAIT' | 'VERTICAL';
/** manual: el backoffice publica a mano y marca la pieza con su URL. */
export type SocialPublisherKind = 'manual' | 'meta' | 'tiktok';

export interface PromotionPlanOption {
  plan: PromotionPlan;
  days: number;
  fee: number;
}

/** GET /promotions/options. available false sin proveedor de pago o sin tarifas; plans llega vacio entonces. */
export interface PromotionOptions {
  available: boolean;
  currency: string;
  plans: PromotionPlanOption[];
  socialNetworks: SocialNetwork[];
}

/** Destacado de un anuncio. chargeId y checkoutUrl solo mientras espera el pago. */
export interface Promotion {
  id: Uuid;
  listingId: Uuid;
  plan: PromotionPlan;
  days: number;
  status: PromotionStatus;
  fee: number;
  currency: string;
  startsAt: IsoDateTime | null;
  endsAt: IsoDateTime | null;
  createdAt: IsoDateTime;
  chargeId: Uuid | null;
  checkoutUrl: string | null;
  /** add-captacion-mercado: PAID o un destacado gratis (bienvenida, referido, certificacion). */
  source?: PromotionSource;
}

/** acceptedFee es la tarifa que se mostro al vendedor; si cambio, PROMOTION_FEE_MISMATCH. */
export interface CreatePromotionRequest {
  plan: PromotionPlan;
  acceptedFee: number;
}

/** Pieza para una red social; nada sale a la red sin que el backoffice la apruebe. */
export interface SocialPost {
  id: Uuid;
  /** add-captacion-mercado: LISTING (un anuncio) o ROUNDUP (resumen de varios; listingId y listingTitle nulos). */
  kind?: SocialPostKind;
  theme?: RoundupTheme | null;
  listingIds?: Uuid[];
  listingId: Uuid | null;
  listingTitle: string | null;
  promotionId: Uuid | null;
  network: SocialNetwork;
  status: SocialPostStatus;
  caption: string;
  imageUrls: string[];
  aspect: SocialPostAspect;
  publisher: SocialPublisherKind;
  externalId: string | null;
  externalUrl: string | null;
  error: string | null;
  rejectionReason: string | null;
  createdAt: IsoDateTime;
  createdBy: string;
  reviewedBy: string | null;
  reviewedAt: IsoDateTime | null;
  publishedAt: IsoDateTime | null;
}

export interface SocialPostFilters {
  status?: SocialPostStatus | '';
  network?: SocialNetwork | '';
  page?: number;
}

// ---------- Captacion de mercado (add-captacion-mercado) ----------

export const SOLD_VIA = ['MOTORIA', 'ELSEWHERE', 'NOT_SAYING'] as const;
export type SoldVia = (typeof SOLD_VIA)[number];

export const NOTIFICATION_TYPES = [
  'AVAILABILITY_CHECK',
  'LISTING_PAUSED',
  'SAVED_SEARCH_MATCH',
  'PRICE_DROP',
  'REFERRAL_REWARD',
  'FEATURED_GRANTED',
  'CREDIT_APPLICATION_RECEIVED',
  'CREDIT_DECISION',
  'LISTING_QUESTION',
  'LISTING_REGISTRY_CHECKED',
  'LISTING_RETURNED',
  'TRUST_SEAL_EXPIRED',
  'VERIFICATION_ORDER',
  'COVERAGE',
  'WHATSAPP_HANDOFF',
  'GARAGE_REMINDER',
  'NOTARY_CASE',
  'PARTS_ORDER',
  // add-gama-alta-coleccion: depósito de reserva pagado, decisión del depósito y solicitud al asesor.
  'HIGH_END_RESERVATION',
  'HIGH_END_DEPOSIT_DECISION',
  'HIGH_END_ADVISOR_REQUEST',
  // add-servicios-carro: reservas, cotizaciones y servicios terminados.
  'CAR_SERVICE',
  'PAYMENT_REFUND_ALERT',
] as const;
export type NotificationType = (typeof NOTIFICATION_TYPES)[number];

/** Aviso de la bandeja. title y body llegan en espanol desde el backend y se muestran como texto plano. */
export interface Notification {
  id: Uuid;
  type: NotificationType;
  title: string;
  body: string;
  /** Ruta del portal ('/...'); se usa solo si es interna (safeNotificationLink). */
  link: string | null;
  createdAt: IsoDateTime;
  readAt: IsoDateTime | null;
}

export interface NotificationPreferences {
  emailEnabled: boolean;
}

export interface ListingStatsDay {
  day: IsoDate;
  views: number;
}

export interface ListingStats {
  listingId: Uuid;
  views7d: number;
  views30d: number;
  viewsTotal: number;
  /** 30 dias, del mas antiguo al mas reciente. */
  daily: ListingStatsDay[];
  favorites: number;
  similarAvgViews30d: number | null;
  similarCount: number;
  priceMin: number | null;
  priceMax: number | null;
  price: number;
  currency: Currency;
  /** Porcentaje del precio sobre el centro del rango recomendado (8 = 8 % arriba). */
  pricePosition: number | null;
  featuredUntil: IsoDateTime | null;
  publishedAt: IsoDateTime | null;
  availabilityConfirmedAt: IsoDateTime | null;
  /** add-plan-maestro-comercial: clics de salida de los ultimos 30 dias. */
  sellerWhatsappClicks30d?: number;
  verifyClicks30d?: number;
  sellerWhatsapp?: boolean;
  publicCode?: string | null;
}

export const PARSE_WARNINGS = [
  'URL_IGNORED',
  'PRICE_NOT_FOUND',
  'YEAR_NOT_FOUND',
  'BRAND_NOT_FOUND',
  'MILEAGE_NOT_FOUND',
] as const;
export type ParseWarning = (typeof PARSE_WARNINGS)[number];

/** Sugerencias del texto pegado; el vendedor las revisa en el asistente normal. */
export interface ParsedListing {
  brand: string | null;
  model: string | null;
  year: number | null;
  price: number | null;
  currency: Currency | null;
  mileage: number | null;
  transmission: 'MANUAL' | 'AUTOMATIC' | 'CVT' | null;
  fuel: Fuel | null;
  province: Province | null;
  negotiable: boolean | null;
  title: string | null;
  description: string | null;
  warnings: ParseWarning[];
}

export interface ImportReportRow {
  row: number;
  plate: string | null;
  status: 'CREATED' | 'FAILED';
  listingId: Uuid | null;
  errorCode: string | null;
  message: string | null;
  /** Columna del CSV que hay que corregir (placa, precio, km, provincia, transmision…); null si no aplica. */
  field?: string | null;
  /** Motivo estable: REQUIRED, NOT_A_NUMBER, OUT_OF_RANGE, UNKNOWN_VALUE o TOO_LONG. */
  reason?: string | null;
  /** Lo que traía la celda, cuando ayuda a encontrar el error. */
  value?: string | null;
  /** Avisos que no impiden crear el borrador: CANTON_MISSING, CANTON_UNKNOWN. */
  warnings?: string[];
}

export interface ImportReport {
  total: number;
  created: number;
  failed: number;
  rows: ImportReportRow[];
}

export const AVAILABILITY_ACTIONS = ['CONFIRM', 'SOLD'] as const;
export type AvailabilityAction = (typeof AVAILABILITY_ACTIONS)[number];

/** GET /listing-availability/{token}: publico; nunca cambia nada. */
export interface AvailabilityLink {
  listingId: Uuid;
  title: string | null;
  price: number;
  currency: string;
  status: ListingStatus;
  action: AvailabilityAction;
  expiresAt: IsoDateTime;
}

export interface AvailabilityResult {
  listingId: Uuid;
  status: ListingStatus;
}

/** Alerta de busqueda: params son los parametros de la URL de /search (sin page, size ni sort). */
export interface SavedSearch {
  id: Uuid;
  name: string;
  params: Record<string, string[]>;
  active: boolean;
  createdAt: IsoDateTime;
  lastCheckedAt: IsoDateTime | null;
}

export interface Referral {
  code: string;
  link: string;
  invited: number;
  rewarded: number;
  maxRewardsPerMonth: number;
}

export const PROMOTION_SOURCES = ['PAID', 'WELCOME', 'REFERRAL', 'CERTIFICATION'] as const;
export type PromotionSource = (typeof PROMOTION_SOURCES)[number];

export const PROMOTION_CREDIT_SOURCES = ['REFERRAL', 'WELCOME', 'CERTIFICATION'] as const;
export type PromotionCreditSource = (typeof PROMOTION_CREDIT_SOURCES)[number];

export const PROMOTION_CREDIT_STATUSES = ['AVAILABLE', 'USED', 'EXPIRED'] as const;
export type PromotionCreditStatus = (typeof PROMOTION_CREDIT_STATUSES)[number];

export interface PromotionCredit {
  id: Uuid;
  days: number;
  source: PromotionCreditSource;
  status: PromotionCreditStatus;
  expiresAt: IsoDateTime;
  createdAt: IsoDateTime;
}

export const SOCIAL_POST_KINDS = ['LISTING', 'ROUNDUP'] as const;
export type SocialPostKind = (typeof SOCIAL_POST_KINDS)[number];

export const ROUNDUP_THEMES = ['CERTIFIED_WEEK', 'UNDER_BUDGET', 'NEW_THIS_WEEK'] as const;
export type RoundupTheme = (typeof ROUNDUP_THEMES)[number];

// ---------- Estudio crediticio (add-estudio-crediticio) ----------
// Montos como numeros y tasas en porcentaje. Los montos de una opcion van en la moneda del producto del banco.

export const RATE_TYPES = ['FIXED', 'VARIABLE'] as const;
export type RateType = (typeof RATE_TYPES)[number];

export const EMPLOYMENT_TYPES = ['SALARIED', 'SELF_EMPLOYED', 'PENSIONER', 'OTHER'] as const;
export type EmploymentType = (typeof EMPLOYMENT_TYPES)[number];

export const CAPACITY_RESULTS = ['FITS', 'TIGHT', 'EXCEEDS'] as const;
export type CapacityResult = (typeof CAPACITY_RESULTS)[number];

export const CREDIT_APPLICATION_STATUSES = [
  'SENT',
  'IN_REVIEW',
  'PREAPPROVED',
  'DECLINED',
  'WITHDRAWN',
  'FORMALIZED',
  'CANCELLED',
] as const;
export type CreditApplicationStatus = (typeof CREDIT_APPLICATION_STATUSES)[number];

export const LOAN_ISSUES = [
  'DOWN_PAYMENT_TOO_LOW',
  'TERM_OUT_OF_RANGE',
  'AMOUNT_TOO_LOW',
  'AMOUNT_TOO_HIGH',
  'VEHICLE_TOO_OLD',
  'EMPLOYMENT_TOO_SHORT',
] as const;
export type LoanIssue = (typeof LOAN_ISSUES)[number];

/** Decisiones que puede tomar el banco sobre una solicitud. */
export const CREDIT_DECISIONS = ['IN_REVIEW', 'PREAPPROVED', 'DECLINED'] as const;
export type CreditDecision = (typeof CREDIT_DECISIONS)[number];

export type LoanCurrency = 'CRC' | 'USD';

/** Tipo de linea: el leasing se remunera con su propio porcentaje al formalizar (add-estudio-crediticio D10). */
export const LOAN_PRODUCT_KINDS = ['LOAN', 'LEASING'] as const;
export type LoanProductKind = (typeof LOAN_PRODUCT_KINDS)[number];

// ---------- Comparador de credito (add-comparador-credito) ----------

/** Referencia de la tasa despues del periodo fijo. */
export const REFERENCE_RATE_CODES = ['TBP', 'PRIME', 'SOFR', 'OTHER'] as const;
export type ReferenceRateCode = (typeof REFERENCE_RATE_CODES)[number];

export const INSURANCE_MODES = ['INSURANCE_FREE_CHOICE', 'BANK_INSURER'] as const;
export type InsuranceMode = (typeof INSURANCE_MODES)[number];

export const COMPARISON_SORTS = ['TOTAL_COST', 'MONTHLY_PAYMENT', 'RATE', 'MIN_DOWN_PAYMENT'] as const;
export type ComparisonSort = (typeof COMPARISON_SORTS)[number];

export const COMPARISON_REASONS = [
  'DOWN_PAYMENT_TOO_LOW',
  'TERM_OUT_OF_RANGE',
  'AMOUNT_TOO_LOW',
  'AMOUNT_TOO_HIGH',
  'VEHICLE_TOO_OLD',
  'CURRENCY_MISMATCH',
] as const;
export type ComparisonReason = (typeof COMPARISON_REASONS)[number];

/** POST /financing/comparisons: con listingId el precio y el año salen del anuncio. */
export interface CreditComparisonRequest {
  listingId?: Uuid | null;
  price?: number | null;
  currency: LoanCurrency;
  downPaymentPct?: number | null;
  downPayment?: number | null;
  termMonths: number;
  vehicleYear?: number | null;
  sort?: ComparisonSort;
}

export interface ComparisonSuggestion {
  downPaymentPct: number;
  downPayment: number;
  termMonths: number;
  currency: LoanCurrency;
  monthlyPayment: number;
}

export interface ComparisonYear {
  year: number;
  annualRate: number;
  monthlyPayment: number;
  paid: number;
  interest: number;
  principal: number;
  balance: number;
  /** La tasa de ese año es una estimacion (referencia + margen, o tasa variable). */
  estimated: boolean;
}

/** Un producto aplicado al escenario. Montos en la moneda del producto. */
export interface ComparisonOffer {
  productId: Uuid;
  bankId: Uuid;
  bankName: string;
  productName: string;
  kind: LoanProductKind;
  currency: LoanCurrency;
  annualRate: number;
  rateType: RateType;
  fixedRateYears: number | null;
  referenceRate: ReferenceRateCode | null;
  referenceMargin: number | null;
  referenceValue: number | null;
  laterRate: number | null;
  minDownPaymentPct: number;
  minTermMonths: number;
  maxTermMonths: number;
  minAmount: number | null;
  maxAmount: number | null;
  maxVehicleAgeYears: number | null;
  minEmploymentMonths: number | null;
  originationFeePct: number;
  transferIncluded: boolean;
  insurance: InsuranceMode | null;
  prepaymentPenaltyPct: number | null;
  prepaymentPenaltyYears: number | null;
  purchaseOptionPct: number | null;
  notes: string | null;
  conditionsUpdatedAt: IsoDateTime;
  validUntil: string | null;
  price: number;
  downPayment: number;
  loanAmount: number;
  termMonths: number;
  monthlyPayment: number;
  laterMonthlyPayment: number | null;
  installmentsTotal: number;
  totalInterest: number;
  originationFee: number;
  transferAdded: number;
  purchaseOption: number;
  /** Cuotas + comision + traspaso estimado (si no esta incluido) + opcion de compra. */
  totalCost: number;
  qualifies: boolean;
  reasons: ComparisonReason[];
  suggestion: ComparisonSuggestion | null;
  lowestTotalCost: boolean;
  years: ComparisonYear[];
  capacity: CreditCapacity | null;
}

/** Traspaso estimado en colones con su desglose. */
export interface TransferEstimate {
  base: number;
  notaryFees: number;
  notaryVat: number;
  transferTax: number;
  registryAndStamps: number;
  total: number;
  tariffValidFrom: string;
  tariffSource: string;
}

export interface CreditComparison {
  listingId: Uuid | null;
  vehicleTitle: string | null;
  vehicleYear: number | null;
  listingCurrency: LoanCurrency | null;
  /** La prima en la moneda del anuncio, para enviar la solicitud. */
  listingDownPayment: number | null;
  currency: LoanCurrency;
  price: number;
  downPayment: number;
  downPaymentPct: number;
  loanAmount: number;
  termMonths: number;
  sort: ComparisonSort;
  exchangeRate: number;
  transfer: TransferEstimate | null;
  qualifyingCount: number;
  offerCount: number;
  transferIncludedCount: number;
  lowestMonthlyPayment: number | null;
  savings: number;
  conditionsUpdatedAt: IsoDateTime | null;
  signedIn: boolean;
  hasProfile: boolean;
  offers: ComparisonOffer[];
}

export interface ReferenceRate {
  code: ReferenceRateCode;
  rate: number;
  asOf: string;
  source: string | null;
  updatedAt: IsoDateTime;
}

export interface ReferenceRateRequest {
  rate: number;
  asOf: string;
  source?: string | null;
}

export interface TransferTariffBracket {
  /** null en el ultimo tramo (sin limite). */
  upTo: number | null;
  pct: number;
}

export interface TransferTariffRequest {
  validFrom: string;
  source: string;
  brackets: TransferTariffBracket[];
  minFee: number;
  vatPct: number;
  transferTaxPct: number;
  registryPct?: number | null;
  registryFixed?: number | null;
  stampsFixed?: number | null;
  notes?: string | null;
}

export interface TransferTariff extends Required<TransferTariffRequest> {
  id: Uuid;
  current: boolean;
  updatedAt: IsoDateTime;
}

export interface LoanProduct {
  id: Uuid;
  bankId: Uuid;
  bankName: string;
  name: string;
  currency: LoanCurrency;
  annualRate: number;
  rateType: RateType;
  minDownPaymentPct: number;
  minTermMonths: number;
  maxTermMonths: number;
  maxDebtRatioPct: number;
  originationFeePct: number;
  minAmount: number | null;
  maxAmount: number | null;
  maxVehicleAgeYears: number | null;
  minEmploymentMonths: number | null;
  active: boolean;
  notes: string | null;
  kind: LoanProductKind;
  /** add-comparador-credito: lo que la comparacion muestra. */
  fixedRateYears: number | null;
  referenceRate: ReferenceRateCode | null;
  referenceMargin: number | null;
  transferIncluded: boolean;
  insurance: InsuranceMode | null;
  prepaymentPenaltyPct: number | null;
  prepaymentPenaltyYears: number | null;
  purchaseOptionPct: number | null;
  conditionsUpdatedAt: IsoDateTime;
  validUntil: string | null;
}

export interface LoanProductRequest {
  name: string;
  currency: LoanCurrency;
  annualRate: number;
  rateType: RateType;
  minDownPaymentPct: number;
  minTermMonths: number;
  maxTermMonths: number;
  maxDebtRatioPct: number;
  originationFeePct?: number | null;
  minAmount?: number | null;
  maxAmount?: number | null;
  maxVehicleAgeYears?: number | null;
  minEmploymentMonths?: number | null;
  active?: boolean;
  notes?: string | null;
  kind?: LoanProductKind;
  fixedRateYears?: number | null;
  referenceRate?: ReferenceRateCode | null;
  referenceMargin?: number | null;
  transferIncluded?: boolean;
  insurance?: InsuranceMode | null;
  prepaymentPenaltyPct?: number | null;
  prepaymentPenaltyYears?: number | null;
  purchaseOptionPct?: number | null;
  /** AAAA-MM-DD */
  validUntil?: string | null;
}

export interface BankOperator {
  userId: Uuid;
  email: string | null;
  addedAt: IsoDateTime;
}

export interface Bank {
  id: Uuid;
  name: string;
  contactEmail: string | null;
  website: string | null;
  active: boolean;
  products: LoanProduct[];
  operators: BankOperator[];
}

export interface BankRequest {
  name: string;
  contactEmail?: string | null;
  /** Debe empezar con https:// */
  website?: string | null;
  active?: boolean;
}

export interface FinancialProfileRequest {
  currency: LoanCurrency;
  netMonthlyIncome: number;
  otherMonthlyIncome?: number | null;
  monthlyExpenses: number;
  monthlyDebtPayments?: number | null;
  employmentType: EmploymentType;
  employmentMonths: number;
}

export interface FinancialProfile {
  currency: LoanCurrency;
  netMonthlyIncome: number;
  otherMonthlyIncome: number;
  monthlyExpenses: number;
  monthlyDebtPayments: number;
  employmentType: EmploymentType;
  employmentMonths: number;
  totalIncome: number;
  freeMonthly: number;
  updatedAt: IsoDateTime;
}

/** GET /me/financial-profile: profile es null hasta que la persona lo llena; una solicitud pide identityRank >= 2. */
export interface MyFinancialProfile {
  profile: FinancialProfile | null;
  identityRank: number;
  bankConsent: boolean;
}

export interface CreditSimulationRequest {
  listingId: Uuid;
  /** En la moneda del anuncio. */
  downPayment: number;
  termMonths: number;
  /** «Precio a consultar»: precio acordado, en la moneda del anuncio (obligatorio para esos anuncios). */
  price?: number | null;
}

export interface CreditCapacity {
  result: CapacityResult;
  maxPayment: number;
  debtRatioPct: number;
  maxDebtRatioPct: number;
  freeAfterPct: number;
  maxLoan: number;
  suggestedDownPayment: number | null;
}

export interface CreditSimulationOption {
  productId: Uuid;
  bankId: Uuid;
  bankName: string;
  productName: string;
  currency: LoanCurrency;
  annualRate: number;
  rateType: RateType;
  price: number;
  downPayment: number;
  minDownPayment: number;
  loanAmount: number;
  termMonths: number;
  minTermMonths: number;
  maxTermMonths: number;
  monthlyPayment: number;
  originationFee: number;
  totalInterest: number;
  totalPaid: number;
  issues: LoanIssue[];
  capacity: CreditCapacity | null;
}

export interface CreditSimulation {
  listingId: Uuid;
  vehicleTitle: string;
  vehicleYear: number | null;
  price: number;
  currency: LoanCurrency;
  downPayment: number;
  termMonths: number;
  /** Colones por dolar, solo de referencia para comparar productos en otra moneda. */
  exchangeRate: number;
  signedIn: boolean;
  hasProfile: boolean;
  options: CreditSimulationOption[];
}

export interface AmortizationRow {
  period: number;
  payment: number;
  interest: number;
  principal: number;
  balance: number;
}

export interface AmortizationSchedule {
  productId: Uuid;
  currency: LoanCurrency;
  loanAmount: number;
  termMonths: number;
  annualRate: number;
  monthlyPayment: number;
  originationFee: number;
  totalInterest: number;
  totalPaid: number;
  rows: AmortizationRow[];
}

export interface CreditApplicationRequest {
  listingId: Uuid;
  productId: Uuid;
  /** En la moneda del anuncio. */
  downPayment: number;
  termMonths: number;
  /** «Precio a consultar»: precio acordado, en la moneda del anuncio (obligatorio para esos anuncios). */
  price?: number | null;
}

export interface CreditApplication {
  id: Uuid;
  listingId: Uuid;
  bankId: Uuid;
  bankName: string;
  productName: string;
  vehicleTitle: string;
  vehicleYear: number | null;
  currency: LoanCurrency;
  vehiclePrice: number;
  downPayment: number;
  loanAmount: number;
  termMonths: number;
  annualRate: number;
  monthlyPayment: number;
  debtRatioPct: number | null;
  capacity: CapacityResult | null;
  status: CreditApplicationStatus;
  bankNote: string | null;
  offeredRate: number | null;
  offeredTermMonths: number | null;
  offeredAmount: number | null;
  sentAt: IsoDateTime;
  decidedAt: IsoDateTime | null;
  /** Con FORMALIZED: monto que el banco desembolso y fecha. */
  disbursedAmount: number | null;
  formalizedOn: IsoDate | null;
  includesInsurance: boolean;
  cancelledAt: IsoDateTime | null;
  /** Calificacion y aceptacion: solo la ve el banco (null para el comprador). */
  lead: CreditLead | null;
}

export interface CreditBuyerContact {
  fullName: string | null;
  email: string | null;
  phone: string | null;
}

/** Lo que ve el banco: la solicitud, el presupuesto del comprador y, porque consintio, como contactarlo. */
export interface BankCreditApplication {
  application: CreditApplication;
  monthlyIncome: number;
  monthlyExpenses: number;
  monthlyDebtPayments: number;
  employmentType: EmploymentType;
  employmentMonths: number;
  identityRank: number;
  freeAfterPct: number | null;
  buyer: CreditBuyerContact | null;
}

export interface CreditDecisionRequest {
  decision: CreditDecision;
  note?: string;
  offeredRate?: number;
  offeredTermMonths?: number;
  offeredAmount?: number;
}

/** Supervision del backoffice: sin ingresos ni datos de contacto. */
export interface CreditOversightItem {
  id: Uuid;
  bankName: string;
  vehicleTitle: string;
  currency: LoanCurrency;
  loanAmount: number;
  termMonths: number;
  capacity: CapacityResult | null;
  status: CreditApplicationStatus;
  sentAt: IsoDateTime;
  decidedAt: IsoDateTime | null;
  motCode: string | null;
  qualified: boolean;
  reasons: QualificationReason[];
  leadStatus: LeadStatus;
  leadNote: string | null;
  priorContactNote: string | null;
  priorContactEvidence: string | null;
  disbursedAmount: number | null;
  formalizedOn: IsoDate | null;
  includesInsurance: boolean;
}

// ---------- Solicitud calificada y remuneracion de los bancos (add-estudio-crediticio D9 a D13) ----------

export const QUALIFICATION_REASONS = [
  'MISSING_VEHICLE',
  'MISSING_AMOUNT',
  // Ya no se produce (la prima no es requisito); se conserva para solicitudes evaluadas antes.
  'MISSING_DOWN_PAYMENT',
  'MISSING_TERM',
  'MISSING_CAPACITY',
  'IDENTITY_NOT_VERIFIED',
  'NO_BANK_CONSENT',
  'INVALID_PHONE',
  'DUPLICATE',
  'PRIOR_CONTACT',
] as const;
export type QualificationReason = (typeof QUALIFICATION_REASONS)[number];

export const LEAD_STATUSES = ['PENDING', 'NOT_QUALIFIED', 'ACCEPTED', 'REJECTED'] as const;
export type LeadStatus = (typeof LEAD_STATUSES)[number];

/** Una sola modalidad activa por convenio. */
export const REMUNERATION_MODES = ['PER_REQUEST', 'PER_DISBURSEMENT'] as const;
export type RemunerationMode = (typeof REMUNERATION_MODES)[number];

export const COMMISSION_KINDS = ['REQUEST_FEE', 'DISBURSEMENT_FEE', 'LEASING_FEE'] as const;
export type CommissionKind = (typeof COMMISSION_KINDS)[number];

export const FINANCING_SETTLEMENT_STATUSES = ['ISSUED', 'RECONCILED'] as const;
export type FinancingSettlementStatus = (typeof FINANCING_SETTLEMENT_STATUSES)[number];

/** La solicitud como prospecto para el banco: calificada o no, con motivos, y su aceptacion. */
export interface CreditLead {
  motCode: string | null;
  productKind: LoanProductKind;
  qualified: boolean;
  reasons: QualificationReason[];
  leadStatus: LeadStatus;
  leadNote: string | null;
  leadDecidedAt: IsoDateTime | null;
  attributionUntil: IsoDateTime | null;
  priorContactNote: string | null;
  priorContactEvidence: string | null;
  priorContactAt: IsoDateTime | null;
  priorContactDeadline: IsoDateTime | null;
}

export interface LeadDecisionRequest {
  decision: 'ACCEPTED' | 'REJECTED';
  note?: string;
}

export interface PriorContactRequest {
  note: string;
  evidenceUrl: string;
}

export interface FormalizationRequest {
  disbursedAmount: number;
  formalizedOn: IsoDate;
  includesInsurance: boolean;
}

/** Convenio de remuneracion del banco. Montos en USD. */
export interface BankAgreement {
  id: Uuid;
  bankId: Uuid;
  bankName: string | null;
  mode: RemunerationMode;
  requestFee: number;
  disbursementPct: number;
  leasingPct: number;
  minFee: number | null;
  maxFee: number | null;
  attributionDays: number;
  priorContactDays: number;
  validFrom: IsoDate;
  validUntil: IsoDate | null;
  signedAt: IsoDateTime | null;
  active: boolean;
  reference: string | null;
  notes: string | null;
  payableNow: boolean;
}

export interface BankAgreementRequest {
  mode: RemunerationMode;
  requestFee: number;
  disbursementPct: number;
  leasingPct: number;
  minFee: number | null;
  maxFee: number | null;
  attributionDays: number;
  priorContactDays: number;
  validFrom: IsoDate;
  validUntil: IsoDate | null;
  signedAt: IsoDateTime | null;
  active: boolean;
  reference: string | null;
  notes: string | null;
}

/** Valores de referencia del Plan maestro (configurables en el servidor). */
export interface BankAgreementDefaults {
  requestFeeOpening: number;
  requestFeeTarget: number;
  requestFeeFloor: number;
  disbursementPct: number;
  leasingPct: number;
  minFee: number;
  maxFee: number;
  attributionDays: number;
  priorContactDays: number;
  exchangeRate: number;
}

export interface CommissionLine {
  id: Uuid;
  applicationId: Uuid;
  motCode: string | null;
  vehicleTitle: string | null;
  accruedAt: IsoDateTime;
  kind: CommissionKind;
  mode: RemunerationMode;
  baseAmount: number | null;
  baseCurrency: LoanCurrency | null;
  baseUsd: number | null;
  exchangeRate: number | null;
  ratePct: number | null;
  grossAmount: number;
  advanceDeducted: number;
  amount: number;
}

export interface FinancingSettlement {
  id: Uuid;
  bankId: Uuid;
  bankName: string | null;
  period: string;
  status: FinancingSettlementStatus;
  currency: 'USD';
  totalAmount: number;
  lineCount: number;
  generatedAt: IsoDateTime;
  sentAt: IsoDateTime | null;
  reconciledAt: IsoDateTime | null;
  reconciledBy: string | null;
  reconcileNote: string | null;
  lines: CommissionLine[];
}

// ---------- Videos para redes (add-videos-redes) ----------

export const SOCIAL_VIDEO_KINDS = ['LISTING', 'TIPS'] as const;
export type SocialVideoKind = (typeof SOCIAL_VIDEO_KINDS)[number];
export const SOCIAL_VIDEO_AVATARS = ['FOUNDER', 'FOUNDER_PETROL', 'FOUNDER_BEIGE', 'MORA'] as const;
export type SocialVideoAvatar = (typeof SOCIAL_VIDEO_AVATARS)[number];
export const SOCIAL_VIDEO_VOICES = ['RECORDED', 'SYNTHETIC'] as const;
export type SocialVideoVoice = (typeof SOCIAL_VIDEO_VOICES)[number];
export const SOCIAL_VIDEO_STATUSES = ['DRAFT', 'QUEUED', 'RENDERING', 'READY', 'FAILED'] as const;
export type SocialVideoStatus = (typeof SOCIAL_VIDEO_STATUSES)[number];
/** Redes donde sirve el mismo video vertical: TikTok, Reels de Instagram y Facebook, y Shorts de YouTube. */
export const VIDEO_NETWORKS = ['TIKTOK', 'INSTAGRAM', 'FACEBOOK', 'YOUTUBE'] as const;
export type VideoNetwork = (typeof VIDEO_NETWORKS)[number];

/** Una escena del guion: lo que dice la voz y el subtítulo; recorded indica si ya tiene la voz de una persona. */
export interface SocialVideoScene {
  index: number;
  type: string;
  tag: string | null;
  say: string;
  caption: string;
  recorded: boolean;
}

export interface SocialVideo {
  id: Uuid;
  kind: SocialVideoKind;
  listingId: Uuid | null;
  listingTitle: string | null;
  avatar: SocialVideoAvatar;
  voice: SocialVideoVoice;
  status: SocialVideoStatus;
  scenes: SocialVideoScene[];
  /** Texto sugerido de la publicación en cada red. */
  posts: Partial<Record<VideoNetwork, string>>;
  durationMs: number | null;
  attempts: number;
  error: string | null;
  renderedAt: IsoDateTime | null;
  createdAt: IsoDateTime;
  createdBy: string;
  updatedAt: IsoDateTime;
  /** Tiene una voz grabada encima del video terminado (una sola toma). */
  overdubbed: boolean;
  /** Ya hay un video generado sobre el cual grabar la voz. */
  canOverdub: boolean;
  /** Segundos de cada escena del último video generado. */
  timeline: number[];
}

export interface CreateSocialVideoRequest {
  kind: SocialVideoKind;
  listingId?: Uuid | null;
  avatar: SocialVideoAvatar;
  voice: SocialVideoVoice;
}

export interface MediaUrl {
  url: string;
  expiresAt: IsoDateTime;
}

export interface SocialVideoFilters {
  status?: SocialVideoStatus | '';
  page?: number;
}

// ---------- Verificar otro carro (add-orden-verificacion) ----------

/** BASIC: expediente digital (registro + IA sobre las fotos). FULL: + revision mecanica presencial en taller aliado. */
export const VERIFICATION_LEVELS = ['BASIC', 'FULL'] as const;
export type VerificationLevel = (typeof VERIFICATION_LEVELS)[number];

export const VERIFICATION_STATUSES = [
  'PENDING_PAYMENT',
  'PAID',
  'IN_PROGRESS',
  'WAITING_OWNER',
  'DELIVERED',
  'CANCELLED',
  'REFUNDED',
] as const;
export type VerificationStatus = (typeof VERIFICATION_STATUSES)[number];

export const VERIFICATION_VERDICTS = ['NO_FINDINGS', 'OBSERVATIONS', 'CRITICAL'] as const;
export type VerificationVerdict = (typeof VERIFICATION_VERDICTS)[number];

/** Precio de cada nivel desde la configuracion del backend; available false si no se ofrece. */
export interface VerificationOffer {
  level: VerificationLevel;
  price: number | null;
  currency: string;
  available: boolean;
}

export interface VerificationOffers {
  available: boolean;
  levels: VerificationOffer[];
  consentVersion: string;
}

export interface CreateVerificationOrderRequest {
  plate: string;
  listingUrl?: string | null;
  level: VerificationLevel;
  /** El precio que la persona vio; el backend lo compara con el configurado. */
  acceptedPrice: number;
  contactName: string;
  contactPhone: string;
  contactEmail?: string | null;
  ownerConsent: boolean;
  /** add-plan-maestro-comercial: desde la ficha de un anuncio, la placa la pone el backend. */
  listingCode?: string | null;
}

/** Orden tal como la ve quien la pidio («Mis verificaciones»). */
export interface VerificationOrder {
  id: Uuid;
  code: string;
  plate: string;
  listingUrl: string | null;
  level: VerificationLevel;
  amount: number;
  currency: string;
  status: VerificationStatus;
  chargeId: Uuid | null;
  /** Solo mientras falta pagar. */
  checkoutUrl: string | null;
  createdAt: IsoDateTime | null;
  paidAt: IsoDateTime | null;
  deliveredAt: IsoDateTime | null;
  closedAt: IsoDateTime | null;
  closeReason: string | null;
  /** Hay un enlace para compartir vigente (el enlace solo se muestra al crearlo). */
  shareActive: boolean;
  reportExpiresAt: IsoDateTime | null;
}

/** Orden en la bandeja del backoffice (incluye los datos de contacto). */
export interface BackofficeVerificationOrder {
  id: Uuid;
  code: string;
  plate: string;
  countryCode: string;
  listingUrl: string | null;
  level: VerificationLevel;
  amount: number;
  currency: string;
  status: VerificationStatus;
  requesterId: Uuid;
  contactName: string;
  contactPhone: string;
  contactEmail: string | null;
  ownerConsent: boolean;
  consentVersion: string;
  chargeId: Uuid | null;
  assignedTo: string | null;
  partnerId: Uuid | null;
  partnerName: string | null;
  vehicleId: Uuid | null;
  /** DATA, WAITING o NO_DATA de la consulta al registro; null si no se ha consultado. */
  registryAnswer: string | null;
  registryCheckedAt: IsoDateTime | null;
  inspectionId: Uuid | null;
  aiSummary: string | null;
  mechanicalSummary: string | null;
  conclusion: string | null;
  verdict: VerificationVerdict | null;
  /** Lo que falta para entregar (STATUS, REGISTRY, AI_SUMMARY, MECHANICAL_REVIEW, CONCLUSION); null si se puede. */
  missingForDelivery: string | null;
  createdAt: IsoDateTime | null;
  paidAt: IsoDateTime | null;
  deliveredAt: IsoDateTime | null;
  closedAt: IsoDateTime | null;
  closeReason: string | null;
  updatedAt: IsoDateTime | null;
}

export interface SaveVerificationResultsRequest {
  aiSummary: string | null;
  mechanicalSummary: string | null;
  conclusion: string | null;
  verdict: VerificationVerdict | null;
}

/** Enlace para compartir el informe: se muestra una sola vez (el backend guarda solo su huella). */
export interface VerificationShareLink {
  token: string;
  path: string;
  expiresAt: IsoDateTime;
}

/** Informe entregado (solo lectura); el mismo para quien lo pidio y para el enlace compartido. */
export interface VerificationReport {
  code: string;
  plate: string;
  level: VerificationLevel;
  deliveredAt: IsoDateTime | null;
  expiresAt: IsoDateTime | null;
  registry: {
    answer: string;
    status: string | null;
    transferBlocked: boolean;
    transferBlockReason: string | null;
    checkedAt: IsoDateTime | null;
    attributes: { key: string; value: string }[];
  } | null;
  aiSummary: string | null;
  mechanicalSummary: string | null;
  partner: { name: string; province: string | null } | null;
  inspectionId: Uuid | null;
  conclusion: string | null;
  verdict: VerificationVerdict | null;
}

// ---------- Respaldo con aliados (add-respaldo-aliados) ----------

export const COVERAGE_PRODUCTS = ['INSURANCE', 'WARRANTY', 'FINANCING'] as const;
export type CoverageProduct = (typeof COVERAGE_PRODUCTS)[number];

export const COVERAGE_PARTNER_TYPES = ['INSURER', 'WARRANTY_PROVIDER', 'BANK', 'INSURANCE_BROKER'] as const;
export type CoveragePartnerType = (typeof COVERAGE_PARTNER_TYPES)[number];

export const COVERAGE_REQUEST_STATUSES = [
  'REQUESTED',
  'SENT',
  'QUOTED',
  'ACCEPTED',
  'ISSUED',
  'ELIGIBILITY_CHECK',
  'OFFERED',
  'ACTIVE',
  'IN_REVIEW',
  'PREAPPROVED',
  'DISBURSED',
  'DECLINED_BY_PARTNER',
  'DECLINED_BY_BUYER',
  'EXPIRED',
  'CANCELLED',
] as const;
export type CoverageRequestStatus = (typeof COVERAGE_REQUEST_STATUSES)[number];

export const CLAIM_STATUSES = [
  'REPORTED',
  'IN_REVIEW',
  'DIAGNOSIS',
  'QUOTED',
  'AUTHORIZED',
  'PARTIALLY_AUTHORIZED',
  'REJECTED',
  'IN_REPAIR',
  'REPAIRED',
  'PAID',
  'CLOSED',
] as const;
export type ClaimStatus = (typeof CLAIM_STATUSES)[number];

export const CLAIM_COMPONENTS = ['ENGINE', 'TRANSMISSION', 'BRAKES', 'SUSPENSION', 'ELECTRICAL', 'COOLING', 'OTHER'] as const;
export type ClaimComponent = (typeof CLAIM_COMPONENTS)[number];

export const RULE_EVENTS = [
  'BASIC_CONTACT',
  'QUALIFIED_CONTACT',
  'TRUST_VERIFIED_CONTACT',
  'COMPLETE_APPLICATION',
  'CLOSING',
  'RENEWAL',
] as const;
export type RuleEvent = (typeof RULE_EVENTS)[number];

export const RULE_MODES = ['FIXED', 'PERCENT'] as const;
export type RuleMode = (typeof RULE_MODES)[number];

export const INCLUDED_WARRANTY_STATUSES = [
  'PENDING_PAYMENT',
  'AWAITING_CERTIFICATION',
  'ON_SALE',
  'ACTIVE',
  'EXPIRED_UNSOLD',
  'CANCELLED',
] as const;
export type IncludedWarrantyStatus = (typeof INCLUDED_WARRANTY_STATUSES)[number];

export const RECONCILIATION_STATUSES = ['DRAFT', 'SENT', 'CONFIRMED', 'DISPUTED', 'CLOSED'] as const;
export type ReconciliationStatus = (typeof RECONCILIATION_STATUSES)[number];

export const LINE_STATUSES = ['PENDING', 'CONFIRMED', 'DISPUTED'] as const;
export type LineStatus = (typeof LINE_STATUSES)[number];

export const ATTRIBUTION_KINDS = ['CONTACT', 'CLOSING', 'RENEWAL', 'CANCELLATION'] as const;
export type AttributionKind = (typeof ATTRIBUTION_KINDS)[number];

export type CoverageOfferStatus = 'PENDING' | 'ACCEPTED' | 'DECLINED' | 'EXPIRED';
export type CoverageContractStatus = 'ACTIVE' | 'CANCELLED' | 'ENDED';
export type CoverageRequestSource = 'BUYER' | 'CREDIT_APPLICATION' | 'INCLUDED_UPGRADE';

/** Desde donde se pidio (design D13): ficha, informe propio, informe compartido, informe de certificacion o Mi Garaje. */
export const COVERAGE_REQUEST_ORIGINS = [
  'LISTING',
  'VERIFICATION_REPORT',
  'SHARED_REPORT',
  'CERTIFICATION_REPORT',
  'MI_GARAJE',
] as const;
export type CoverageRequestOrigin = (typeof COVERAGE_REQUEST_ORIGINS)[number];

/** Casas rodantes (design D12): solo chasis y motor, o tambien el habitaculo. */
export const RV_SCOPES = ['CHASSIS_ENGINE', 'CHASSIS_ENGINE_AND_LIVING_AREA'] as const;
export type RvScope = (typeof RV_SCOPES)[number];

/** Plan de la garantia opcional con su precio de partida; available false = reservado. */
export interface WarrantyPlan {
  months: number;
  startingPrice: number;
  available: boolean;
}

/**
 * Lo que el comprador ve antes de pedir la garantia opcional (design D12). Un deducible, tope o talleres en null
 * significa «por confirmar con el aliado».
 */
export interface WarrantyCatalog {
  currency: string;
  plans: WarrantyPlan[];
  components: ClaimComponent[];
  exclusions: string[];
  deductible: number | null;
  maxClaimAmount: number | null;
  waitingDays: number;
  waitingKm: number;
  workshops: string | null;
  reviewHours: number;
  diagnosisHours: number;
  decisionHours: number;
  termsVersion: string;
  partnerConfirmed: boolean;
}

/** Quien asesora en seguros (design D13): la corredora configurada y su licencia. */
export interface InsuranceBrokerInfo {
  available: boolean;
  name: string;
  license: string | null;
}

export interface IncludedWarrantyOffer {
  available: boolean;
  surcharge: number | null;
  totalReference: number | null;
  currency: string;
  planMonths: number;
  components: ClaimComponent[];
  waitingDays: number;
  waitingKm: number;
  termsVersion: string;
}

export interface CoveragePublicSettings {
  /** false: los aliados siguen en negociacion y el portal lo dice. */
  partnersLive: boolean;
  consentVersion: string;
  /** Garantia incluida en la certificacion (D11, reemplazada): available es false por defecto. */
  includedWarranty: IncludedWarrantyOffer;
  warranty: WarrantyCatalog;
  insuranceBroker: InsuranceBrokerInfo;
  /** Cotizacion en linea (D14), el camino principal del seguro; sin ella solo queda el contacto. */
  insuranceQuote?: InsuranceQuoteSettings;
}

export interface CoveragePartnerOption {
  id: Uuid;
  name: string;
  type: CoveragePartnerType;
  demo: boolean;
  hasAgreement: boolean;
  license: string | null;
}

export interface CoverageHandoff {
  mode: string;
  whatsappUrl: string | null;
  portalUrl: string | null;
  message: string;
}

export interface CoverageVehicle {
  plate: string | null;
  vinPartial: string | null;
  brand: string | null;
  model: string | null;
  year: number | null;
  mileage: number | null;
  capturedAt: IsoDateTime | null;
  label: string;
}

export interface CoverageOffer {
  id: Uuid;
  label: string;
  coverages: string | null;
  planMonths: number | null;
  price: number;
  deductible: number | null;
  currency: string;
  validUntil: IsoDateTime | null;
  documentUrl: string | null;
  terms: string | null;
  status: CoverageOfferStatus;
}

export interface CoverageTimelineEntry {
  kind: string;
  fromStatus: string | null;
  toStatus: string | null;
  note: string | null;
  recipient: string | null;
  at: IsoDateTime;
}

export interface CoverageRequest {
  id: Uuid;
  code: string;
  product: CoverageProduct;
  status: CoverageRequestStatus;
  /** true solo con poliza emitida, garantia activa o credito desembolsado. */
  covered: boolean;
  partnerName: string;
  partnerId: Uuid;
  partnerType: CoveragePartnerType | null;
  partnerLicense: string | null;
  vehicle: CoverageVehicle;
  listingId: Uuid | null;
  verificationOrderId: Uuid | null;
  creditApplicationId: Uuid | null;
  source: CoverageRequestSource;
  statusNote: string | null;
  awaitingPartnerDecision: boolean;
  createdAt: IsoDateTime;
  attributionUntil: IsoDateTime | null;
  closingAmount: number | null;
  closingCurrency: string | null;
  offers: CoverageOffer[];
  contractId: Uuid | null;
  handoff: CoverageHandoff | null;
  timeline: CoverageTimelineEntry[];
  origin: CoverageRequestOrigin | null;
  requestedPlanMonths: number | null;
  requestedPrice: number | null;
  requestedCurrency: string | null;
  rvScope: RvScope | null;
}

/** Respuesta de «Solicitar contacto de …» (design D13). */
export interface InsuranceContactResult {
  request: CoverageRequest;
  brokerName: string;
  brokerLicense: string | null;
}

/** Carro registrado a mano en «Mi Garaje». */
export interface ManualCoverageVehicle {
  plate: string;
  brand?: string | null;
  model?: string | null;
  year?: number | null;
}

export interface InsuranceContactRequest {
  origin: CoverageRequestOrigin;
  listingId?: Uuid | null;
  verificationOrderId?: Uuid | null;
  reportToken?: string | null;
  inspectionId?: Uuid | null;
  vehicle?: ManualCoverageVehicle | null;
  consentAccepted: boolean;
  consentVersion: string;
}

// ---------- Cotizacion de seguro en linea (add-respaldo-aliados D14) ----------

export const INSURANCE_QUOTE_STATUSES = ['QUOTING', 'QUOTED', 'CHOSEN', 'EXPIRED', 'FAILED'] as const;
export type InsuranceQuoteStatus = (typeof INSURANCE_QUOTE_STATUSES)[number];

export const INSURANCE_COVERAGES = ['CIVIL_LIABILITY', 'OWN_DAMAGE', 'THEFT', 'ROADSIDE'] as const;
export type InsuranceCoverage = (typeof INSURANCE_COVERAGES)[number];

export const INSURED_VEHICLE_TYPES = ['CAR', 'MOTORCYCLE', 'MOTORHOME'] as const;
export type InsuredVehicleType = (typeof INSURED_VEHICLE_TYPES)[number];

export const VEHICLE_USES = ['PRIVATE', 'COMMERCIAL', 'PLATFORM'] as const;
export type VehicleUse = (typeof VEHICLE_USES)[number];

export const HOLDER_ID_TYPES = ['CEDULA', 'DIMEX'] as const;
export type HolderIdType = (typeof HOLDER_ID_TYPES)[number];

export const DEDUCTIBLE_PREFERENCES = ['LOW', 'MEDIUM', 'HIGH'] as const;
export type DeductiblePreference = (typeof DEDUCTIBLE_PREFERENCES)[number];

export const CR_PROVINCES = ['SAN_JOSE', 'ALAJUELA', 'CARTAGO', 'HEREDIA', 'GUANACASTE', 'PUNTARENAS', 'LIMON'] as const;
export type CostaRicaProvince = (typeof CR_PROVINCES)[number];

/** Quien cotiza (Broker Nexus) y quien asesora y formaliza (la corredora, GSI). */
export interface InsuranceQuoteSettings {
  available: boolean;
  /** simulator, brokernexus, manual u off. */
  adapter: string;
  consentVersion: string;
  platformName: string;
  advisorName: string;
  advisorLicense: string | null;
}

export interface InsuranceQuoteVehicle {
  plate: string | null;
  brand: string | null;
  model: string | null;
  year: number | null;
  type: InsuredVehicleType | null;
  use: VehicleUse | null;
  insuredValue: number | null;
  currency: 'CRC' | 'USD' | null;
}

/** Tomador: la identificacion siempre llega enmascarada. */
export interface InsuranceQuoteHolder {
  name: string | null;
  idType: HolderIdType | null;
  idMasked: string | null;
  province: CostaRicaProvince | null;
  phone: string | null;
  email: string | null;
}

export interface InsuranceQuoteOption {
  id: Uuid;
  insurer: string;
  product: string | null;
  annualPremium: number;
  monthlyPremium: number;
  currency: 'CRC' | 'USD';
  coverages: InsuranceCoverage[];
  deductible: string;
  conditions: string | null;
  validUntil: IsoDateTime;
  /** Se puede elegir ahora (cotizacion con opciones y opcion vigente). */
  valid: boolean;
  chosen: boolean;
}

/** Tras elegir: la solicitud MOT-XXXXX que formaliza la corredora y si la poliza ya esta vigente (con evidencia). */
export interface InsuranceQuoteFormalization {
  requestId: Uuid;
  requestCode: string;
  status: CoverageRequestStatus;
  policyInForce: boolean;
}

export interface InsuranceQuote {
  id: Uuid;
  code: string;
  status: InsuranceQuoteStatus;
  origin: CoverageRequestOrigin | null;
  listingId: Uuid | null;
  vehicle: InsuranceQuoteVehicle;
  holder: InsuranceQuoteHolder;
  coverages: InsuranceCoverage[];
  deductible: DeductiblePreference;
  requestedAt: IsoDateTime;
  quotedAt: IsoDateTime | null;
  validUntil: IsoDateTime | null;
  options: InsuranceQuoteOption[];
  chosenOptionId: Uuid | null;
  chosenAt: IsoDateTime | null;
  failureReason: string | null;
  formalization: InsuranceQuoteFormalization | null;
  advisorName: string;
  advisorLicense: string | null;
  platformName: string;
}

export interface InsuranceQuotePrefill {
  origin: CoverageRequestOrigin | null;
  vehicle: InsuranceQuoteVehicle | null;
  holder: InsuranceQuoteHolder | null;
  vehicleKey: string | null;
}

export interface CreateInsuranceQuoteRequest {
  origin: CoverageRequestOrigin;
  listingId?: Uuid | null;
  verificationOrderId?: Uuid | null;
  reportToken?: string | null;
  inspectionId?: Uuid | null;
  vehicle: {
    plate: string;
    brand: string;
    model: string;
    year: number;
    type: InsuredVehicleType;
    use: VehicleUse;
    insuredValue: number;
    currency: 'CRC' | 'USD';
  };
  holder: {
    name: string;
    idType: HolderIdType;
    idNumber: string;
    birthDate: string;
    province: CostaRicaProvince;
    phone: string;
    email: string;
  };
  coverages: InsuranceCoverage[];
  deductible: DeductiblePreference;
  consentAccepted: boolean;
  consentVersion: string;
}

export interface BackofficeInsuranceQuote {
  quote: InsuranceQuote;
  clientId: Uuid;
  adapter: string;
  externalReference: string | null;
  consentVersion: string;
  consentedAt: IsoDateTime;
  dataReducedAt: IsoDateTime | null;
  timeline: CoverageTimelineEntry[];
}

export interface InsuranceQuoteCounts {
  byStatus: Partial<Record<InsuranceQuoteStatus, number>>;
  funnel: { quotes: number; quoted: number; chosen: number; policies: number };
}

export interface InsuranceQuoteOptionInput {
  insurer: string;
  product?: string | null;
  annualPremium: number;
  monthlyPremium: number;
  currency: 'CRC' | 'USD';
  coverages: InsuranceCoverage[];
  deductible: string;
  conditions?: string | null;
  /** AAAA-MM-DD */
  validUntil: string;
}

export interface LoadInsuranceQuoteOptionsRequest {
  options: InsuranceQuoteOptionInput[];
  externalReference?: string | null;
}

/** Conteos de la bandeja (design D13): por estado y, para seguros, solicitudes, cotizaciones, polizas y renovaciones. */
export interface CoverageRequestCounts {
  product: CoverageProduct | null;
  byStatus: Partial<Record<CoverageRequestStatus, number>>;
  insurance: {
    requests: number;
    quotes: number;
    policies: number;
    renewals: number;
    remunerationEnabled: boolean;
  } | null;
}

export interface CoverageContract {
  id: Uuid;
  product: CoverageProduct;
  number: string;
  partnerName: string;
  startsAt: IsoDateTime;
  endsAt: IsoDateTime;
  claimsChannel: string;
  planMonths: number | null;
  components: ClaimComponent[];
  premium: number | null;
  maxClaimAmount: number | null;
  currency: string;
  waitingDays: number;
  waitingKm: number;
  status: CoverageContractStatus;
  active: boolean;
  included: boolean;
  upgradeOffered: boolean;
  vehicleLabel: string;
  listingId: Uuid | null;
  requestCode: string | null;
  documentUrl: string | null;
  datesVerified: boolean;
}

export interface ClaimCaseView {
  id: Uuid;
  code: string;
  contractId: Uuid;
  contractNumber: string;
  component: ClaimComponent;
  description: string;
  mileage: number;
  status: ClaimStatus;
  preexisting: boolean;
  coverageWarnings: string[];
  decisionNote: string | null;
  decisionClause: string | null;
  authorizedAmount: number | null;
  deductible: number | null;
  workshop: string | null;
  reviewAvailable: boolean;
  reviewRequestedAt: IsoDateTime | null;
  statusSince: IsoDateTime;
  statusDueAt: IsoDateTime | null;
  delayed: boolean;
  createdAt: IsoDateTime;
  closedAt: IsoDateTime | null;
  timeline: CoverageTimelineEntry[];
}

export interface MyCoverage {
  requests: CoverageRequest[];
  contracts: CoverageContract[];
  claims: ClaimCaseView[];
}

export interface CreateCoverageRequest {
  product: CoverageProduct;
  partnerId: Uuid;
  listingId?: Uuid | null;
  verificationOrderId?: Uuid | null;
  upgradeContractId?: Uuid | null;
  consentAccepted: boolean;
  consentVersion: string;
  planMonths?: number | null;
  rvScope?: RvScope | null;
  origin?: CoverageRequestOrigin | null;
}

export interface ReportClaimRequest {
  contractId: Uuid;
  component: ClaimComponent;
  description: string;
  mileage: number;
  photoIds?: Uuid[];
}

export interface CoveragePartner {
  id: Uuid;
  name: string;
  type: CoveragePartnerType;
  contactEmail: string | null;
  whatsapp: string | null;
  portalUrl: string | null;
  claimsChannel: string | null;
  bankId: Uuid | null;
  demo: boolean;
  active: boolean;
  updatedAt: IsoDateTime;
  license: string | null;
}

export type SaveCoveragePartnerRequest = Omit<CoveragePartner, 'id' | 'updatedAt'>;

export interface RemunerationRule {
  id?: Uuid;
  event: RuleEvent;
  mode: RuleMode;
  amount: number | null;
  percent: number | null;
  minAmount: number | null;
  maxAmount: number | null;
  deductAdvance: boolean;
}

export interface CoverageAgreement {
  id: Uuid;
  partnerId: Uuid;
  partnerName: string;
  product: CoverageProduct;
  reference: string | null;
  signedAt: IsoDateTime | null;
  validFrom: IsoDate;
  validUntil: IsoDate | null;
  attributionDays: number;
  complianceApprovedAt: IsoDateTime | null;
  currency: string;
  notes: string | null;
  active: boolean;
  inForce: boolean;
  payable: boolean;
  rules: RemunerationRule[];
}

export interface SaveCoverageAgreementRequest {
  partnerId: Uuid;
  product: CoverageProduct;
  reference: string | null;
  validFrom: IsoDate;
  validUntil: IsoDate | null;
  attributionDays: number;
  currency: string;
  signedAt: IsoDateTime | null;
  complianceApprovedAt: IsoDateTime | null;
  notes: string | null;
  active: boolean;
  rules: RemunerationRule[];
}

export interface CoverageBuyerContact {
  name: string | null;
  phone: string | null;
  email: string | null;
}

export interface AttributionLine {
  id: Uuid;
  requestId: Uuid;
  requestCode: string;
  product: CoverageProduct;
  kind: AttributionKind;
  ruleEvent: RuleEvent | null;
  baseAmount: number | null;
  currency: string;
  expectedAmount: number;
  attributable: boolean;
  reason: string | null;
  period: string;
  occurredAt: IsoDateTime;
  lineStatus: LineStatus;
  lineNote: string | null;
}

export interface BackofficeCoverageRequest {
  request: CoverageRequest;
  buyer: CoverageBuyerContact;
  consentVersion: string;
  consentedAt: IsoDateTime;
  contactType: RuleEvent | null;
  recordedFailures: string | null;
  partnerDecisionNote: string | null;
  priorCustomer: boolean;
  agreementId: Uuid | null;
  nextStatuses: CoverageRequestStatus[];
  attribution: AttributionLine[];
}

export interface BackofficeClaim {
  claim: ClaimCaseView;
  buyerId: Uuid;
  buyer: CoverageBuyerContact;
  preexistingNote: string | null;
  photoIds: Uuid[];
  vehicleLabel: string;
  escalatedAt: IsoDateTime | null;
  nextStatuses: ClaimStatus[];
}

export interface CoverageReconciliation {
  id: Uuid;
  partnerId: Uuid;
  partnerName: string;
  period: string;
  status: ReconciliationStatus;
  expectedTotal: number;
  confirmedTotal: number;
  currency: string;
  acceptedRequests: number;
  closings: number;
  cancellations: number;
  notAttributable: number;
  note: string | null;
  generatedAt: IsoDateTime;
  lines: AttributionLine[];
}

export interface IssueContractRequest {
  number: string;
  startsAt: IsoDateTime;
  endsAt: IsoDateTime;
  claimsChannel: string;
  premium?: number | null;
  currency?: string | null;
  planMonths?: number | null;
  components?: ClaimComponent[];
  maxClaimAmount?: number | null;
  waitingDays?: number | null;
  waitingKm?: number | null;
  startKm?: number | null;
  maxKm?: number | null;
  /** Poliza: documento emitido y fechas verificadas contra ese documento (design D13). */
  documentUrl?: string | null;
  datesVerified?: boolean | null;
}

export interface AddCoverageOfferRequest {
  label: string;
  coverages?: string | null;
  planMonths?: number | null;
  price: number;
  deductible?: number | null;
  currency: string;
  validUntil?: IsoDateTime | null;
  documentUrl?: string | null;
  terms?: string | null;
}

export interface MoveClaimRequest {
  to: ClaimStatus;
  note?: string | null;
  clause?: string | null;
  authorizedAmount?: number | null;
  deductible?: number | null;
  workshop?: string | null;
  preexistingAuthorization?: string | null;
}

/** Sello de garantia del anuncio: solo con una garantia vigente (numero, inicio y canal de reclamos). */
export interface PublicListingWarranty {
  listingId: Uuid;
  active: boolean;
  endsAt: IsoDateTime | null;
  planMonths: number | null;
  components: ClaimComponent[];
}

export interface IncludedWarranty {
  id: Uuid;
  listingId: Uuid;
  status: IncludedWarrantyStatus;
  surcharge: number;
  currency: string;
  planMonths: number;
  termsVersion: string;
  checkoutUrl: string | null;
  paidAt: IsoDateTime | null;
  certificationValidUntil: IsoDateTime | null;
  sellsWithWarranty: boolean;
  soldAt: IsoDateTime | null;
  contractId: Uuid | null;
  closedAt: IsoDateTime | null;
  closeReason: string | null;
  createdAt: IsoDateTime;
}

export interface BackofficeIncludedWarranty {
  included: IncludedWarranty;
  sellerId: Uuid;
  buyerId: Uuid | null;
  premiumStatus: string | null;
  premiumAmount: number | null;
  premiumCurrency: string | null;
  premiumDueAt: IsoDateTime | null;
  premiumId: Uuid | null;
}

export interface RegisterIncludedSaleRequest {
  buyerEmail: string;
  saleDate: IsoDateTime;
  mileage?: number | null;
}

// ---------- Mi Garaje (add-mi-garaje) ----------

/** DECLARED: lo que escribio el propietario. VERIFIED: numero y fechas revisados por el backoffice con el documento. */
export const GARAGE_INSURANCE_STATUSES = ['DECLARED', 'VERIFIED'] as const;
export type GarageInsuranceStatus = (typeof GARAGE_INSURANCE_STATUSES)[number];

/** Informe guardado: una orden de verificacion entregada o una inspeccion completada de un anuncio propio. */
export const GARAGE_REPORT_KINDS = ['VERIFICATION', 'INSPECTION'] as const;
export type GarageReportKind = (typeof GARAGE_REPORT_KINDS)[number];

