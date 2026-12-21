import type {
  AttributionKind,
  ClaimComponent,
  ClaimStatus,
  CoveragePartnerType,
  CoverageProduct,
  CoverageRequestStatus,
  IncludedWarrantyStatus,
  LineStatus,
  ReconciliationStatus,
  RuleEvent,
  RuleMode,
  TrustSealStatus,
  TrustSealSuspensionReason,
  ReviewModuleKey,
  ReviewModuleTone,
  ReviewSource,
  VerificationLevel,
  VerificationStatus,
  VerificationVerdict,
  AlertCode,
  AppointmentStatus,
  BodyType,
  CertificationLevel,
  ChecklistCategory,
  ChecklistOutcome,
  DamageSeverity,
  DamageType,
  FailEffect,
  InspectionLevel,
  InspectionStatus,
  PartnerAppointmentStatus,
  PartnerKind,
  PartnerService,
  PartnerStatus,
  VehiclePanel,
  TransferCostPayer,
  TransferParty,
  TransferStatus,
  WeekDay,
  CabType,
  CargoBodyType,
  Drivetrain,
  ExteriorColor,
  InteriorColor,
  ListingSort,
  SheetLevel,
  VehicleCondition,
  VehicleFeature,
  VehicleFeatureCategory,
  VehicleOrigin,
  VehicleUsage,
  BuyerPriority,
  BuyerUsage,
  ConfidenceLevel,
  PriceEstimateStatus,
  PriceFactorCode,
  PricePosition,
  PricingUseCase,
  RecommendationReason,
  CatalogDecision,
  CatalogDriveType,
  CatalogFuelType,
  CatalogImportErrorCode,
  CatalogPendingLevel,
  CatalogPendingOrigin,
  CatalogPendingStatus,
  CatalogSource,
  CatalogTransmission,
  CatalogVehicleType,
  ChargePurpose,
  PromotionPlan,
  PromotionStatus,
  SocialNetwork,
  SocialPostStatus,
  SocialVideoAvatar,
  SocialVideoKind,
  SocialVideoStatus,
  SocialVideoVoice,
  VideoNetwork,
  SocialPublisherKind,
  ListingStatus,
  NotificationType,
  ParseWarning,
  PromotionCreditSource,
  PromotionCreditStatus,
  PromotionSource,
  RoundupTheme,
  SocialPostKind,
  SoldVia,
  CapacityResult,
  CreditApplicationStatus,
  LoanProductKind,
  LeadStatus,
  QualificationReason,
  RemunerationMode,
  CommissionKind,
  FinancingSettlementStatus,
  EmploymentType,
  LoanIssue,
  RateType,
} from '@motoria/api';
import type { Messages } from '@motoria/i18n';
import type { DeclaredStatusKind } from './icons/FeatureIcon';
import type { SpecField } from './icons/SpecIcon';

// Comprobacion de tipos (add-caracteristicas-vehiculo, design D6): las claves de i18n de cada catalogo deben ser
// exactamente sus codigos. Si se agrega un codigo en equipment.ts sin su texto en es.ts (o sobra uno), el tipo de la
// constante es false y el typecheck falla. en.ts ya esta atado a es.ts por Messages. No se usa en tiempo de ejecucion.

type Same<A, B> = [A] extends [B] ? ([B] extends [A] ? true : false) : false;

/** true si cada miembro de A esta en B (A es subconjunto de B). */
type Subset<A, B> = [A] extends [B] ? true : false;

export const I18N_CATALOG_COVERAGE: {
  features: Same<keyof Messages['features'], VehicleFeature>;
  categories: Same<keyof Messages['featureCategories'], VehicleFeatureCategory>;
  bodyType: Same<keyof Messages['specs']['bodyType'], BodyType>;
  drivetrain: Same<keyof Messages['specs']['drivetrain'], Drivetrain>;
  usage: Same<keyof Messages['specs']['usage'], VehicleUsage>;
  cargoBodyType: Same<keyof Messages['specs']['cargoBodyType'], CargoBodyType>;
  cabType: Same<keyof Messages['specs']['cabType'], CabType>;
  exteriorColor: Same<keyof Messages['specs']['exteriorColor'], ExteriorColor>;
  interiorColor: Same<keyof Messages['specs']['interiorColor'], InteriorColor>;
  origin: Same<keyof Messages['specs']['origin'], VehicleOrigin>;
  declaredStatusShort: Same<keyof Messages['declaredStatus']['short'], DeclaredStatusKind>;
  sheetLevel: Same<keyof Messages['sell']['equipment']['level'], SheetLevel>;
  /** Cada dato de la ficha tecnica (SpecFieldIcon) tiene su etiqueta fields.CAMPO. */
  specFieldLabels: Subset<SpecField, keyof Messages['fields']>;
  /** add-busqueda-dinamica: sinonimos solo de codigos que existen; uno por cada traccion; estado y ordenes completos. */
  featureKeywords: Subset<keyof Messages['featureKeywords'], VehicleFeature>;
  drivetrainKeywords: Same<keyof Messages['drivetrainKeywords'], Drivetrain>;
  condition: Same<keyof Messages['condition'], VehicleCondition>;
  sort: Same<keyof Messages['sort'], ListingSort>;
  /** add-citas-y-compraventa: estados de cita y de traspaso, quien paga, partes y dias de la semana. */
  appointmentStatus: Same<keyof Messages['appointments']['status'], AppointmentStatus>;
  appointmentWeekday: Same<keyof Messages['appointments']['weekday'], WeekDay>;
  transferStatus: Same<keyof Messages['transfers']['status'], TransferStatus>;
  transferPayer: Same<keyof Messages['transfers']['payer'], TransferCostPayer>;
  transferParty: Same<keyof Messages['transfers']['party'], TransferParty>;
  /** add-inspeccion-ia-certificacion: niveles, estados, aliados, alertas, danos y lista mecanica. */
  certificationLevel: Same<keyof Messages['certificationLevel'], CertificationLevel>;
  inspectionLevel: Same<keyof Messages['inspectionLevel'], InspectionLevel>;
  inspectionStatus: Same<keyof Messages['inspectionStatus'], InspectionStatus>;
  partnerAppointmentStatus: Same<keyof Messages['partnerAppointmentStatus'], PartnerAppointmentStatus>;
  partnerStatus: Same<keyof Messages['partnerStatus'], PartnerStatus>;
  partnerKind: Same<keyof Messages['partnerKind'], PartnerKind>;
  partnerService: Same<keyof Messages['partnerService'], PartnerService>;
  alertCode: Same<keyof Messages['alertCode'], AlertCode>;
  panel: Same<keyof Messages['panel'], VehiclePanel>;
  damageType: Same<keyof Messages['damageType'], DamageType>;
  damageSeverity: Same<keyof Messages['damageSeverity'], DamageSeverity>;
  checklistOutcome: Same<keyof Messages['checklistOutcome'], ChecklistOutcome>;
  checklistCategory: Same<keyof Messages['checklistCategory'], ChecklistCategory>;
  failEffect: Same<keyof Messages['failEffect'], FailEffect>;
  /** add-comparador-precio: estado, posicion, confianza, factores, uso, prioridades, razones y tipo de registro. */
  estimateStatus: Same<keyof Messages['pricing']['estimateStatus'], PriceEstimateStatus>;
  pricePosition: Same<keyof Messages['pricing']['position'], PricePosition>;
  confidenceLevel: Same<keyof Messages['pricing']['confidenceLevel'], ConfidenceLevel>;
  priceFactor: Same<keyof Messages['pricing']['factor'], PriceFactorCode>;
  buyerUsage: Same<keyof Messages['pricing']['usage'], BuyerUsage>;
  buyerPriority: Same<keyof Messages['pricing']['priority'], BuyerPriority>;
  recommendationReason: Same<keyof Messages['pricing']['reason'], RecommendationReason>;
  pricingUseCase: Same<keyof Messages['pricing']['useCase'], PricingUseCase>;
  /**
   * add-catalogo-vehiculos: tipos de vehiculo, fuentes, niveles, estados y origen de los pendientes, decisiones, listas
   * cerradas de las versiones y errores del CSV. Los nombres de marca y modelo no se traducen.
   */
  catalogVehicleType: Same<keyof Messages['catalog']['vehicleType'], CatalogVehicleType>;
  catalogSource: Same<keyof Messages['catalog']['source'], CatalogSource>;
  catalogPendingLevel: Same<keyof Messages['catalog']['pendingLevel'], CatalogPendingLevel>;
  catalogPendingStatus: Same<keyof Messages['catalog']['pendingStatus'], CatalogPendingStatus>;
  catalogPendingOrigin: Same<keyof Messages['catalog']['pendingOrigin'], CatalogPendingOrigin>;
  catalogDecision: Same<keyof Messages['catalog']['decision'], CatalogDecision>;
  catalogFuelType: Same<keyof Messages['catalog']['fuelType'], CatalogFuelType>;
  catalogDriveType: Same<keyof Messages['catalog']['driveType'], CatalogDriveType>;
  catalogTransmission: Same<keyof Messages['catalog']['transmission'], CatalogTransmission>;
  catalogImportError: Same<keyof Messages['catalog']['importError'], CatalogImportErrorCode>;
  /** add-promocion-redes: conceptos de cobro, planes y estados del destacado, redes, estados y publicadores. */
  chargePurpose: Same<keyof Messages['chargePurpose'], ChargePurpose>;
  promotionPlan: Same<keyof Messages['promotionPlan'], PromotionPlan>;
  promotionStatus: Same<keyof Messages['promotionStatus'], PromotionStatus>;
  socialNetwork: Same<keyof Messages['socialNetwork'], SocialNetwork>;
  socialPostStatus: Same<keyof Messages['socialPostStatus'], SocialPostStatus>;
  socialPublisher: Same<keyof Messages['socialPosts']['publisherKind'], SocialPublisherKind>;
  /** add-videos-redes: estados, tipos, avatares, voces y redes del video. */
  socialVideoStatus: Same<keyof Messages['socialVideoStatus'], SocialVideoStatus>;
  socialVideoKind: Same<keyof Messages['socialVideoKind'], SocialVideoKind>;
  socialVideoAvatar: Same<keyof Messages['socialVideoAvatar'], SocialVideoAvatar>;
  socialVideoVoice: Same<keyof Messages['socialVideoVoice'], SocialVideoVoice>;
  videoNetwork: Same<keyof Messages['videoNetwork'], VideoNetwork>;
  /**
   * add-captacion-mercado: estados del anuncio (suma PAUSED), origen del destacado y de los creditos, venta, tipos de
   * aviso, tipos y temas de pieza y avisos del texto importado.
   */
  listingStatus: Same<keyof Messages['listingStatus'], ListingStatus>;
  promotionSource: Same<keyof Messages['promotionSource'], PromotionSource>;
  promotionCreditSource: Same<keyof Messages['promotionCreditSource'], PromotionCreditSource>;
  promotionCreditStatus: Same<keyof Messages['promotionCreditStatus'], PromotionCreditStatus>;
  soldVia: Same<keyof Messages['soldVia'], SoldVia>;
  notificationType: Same<keyof Messages['notificationType'], NotificationType>;
  socialPostKind: Same<keyof Messages['socialPostKind'], SocialPostKind>;
  roundupTheme: Same<keyof Messages['roundupTheme'], RoundupTheme>;
  parseWarning: Same<keyof Messages['parseWarning'], ParseWarning>;
  /** add-estudio-crediticio: tipo de tasa, tipo de ingreso, capacidad de pago, estados y avisos del simulador. */
  creditRateType: Same<keyof Messages['credit']['rateType'], RateType>;
  creditEmploymentType: Same<keyof Messages['credit']['employmentType'], EmploymentType>;
  creditCapacity: Same<keyof Messages['credit']['capacity'], CapacityResult>;
  creditStatus: Same<keyof Messages['credit']['status'], CreditApplicationStatus>;
  creditIssue: Same<keyof Messages['credit']['issue'], LoanIssue>;
  creditProductKind: Same<keyof Messages['credit']['productKind'], LoanProductKind>;
  creditLeadStatus: Same<keyof Messages['credit']['lead']['status'], LeadStatus>;
  creditQualificationReason: Same<keyof Messages['credit']['lead']['reason'], QualificationReason>;
  creditRemunerationMode: Same<keyof Messages['credit']['settlement']['mode'], RemunerationMode>;
  creditCommissionKind: Same<keyof Messages['credit']['settlement']['kind'], CommissionKind>;
  creditSettlementStatus: Same<keyof Messages['credit']['settlement']['status'], FinancingSettlementStatus>;
  /** add-sello-trust-verified y add-orden-verificacion. */
  trustSealStatus: Same<keyof Messages['trustSeal']['status'], TrustSealStatus>;
  trustSealSuspension: Same<keyof Messages['trustSeal']['suspension'], TrustSealSuspensionReason>;
  reviewModuleKey: Same<keyof Messages['reviewModules']['module'], ReviewModuleKey>;
  reviewModuleTone: Same<keyof Messages['reviewModules']['tone'], ReviewModuleTone>;
  reviewSource: Same<keyof Messages['reviewModules']['source'], ReviewSource>;
  reviewSourceBy: Same<keyof Messages['reviewModules']['by'], ReviewSource>;
  verificationLevel: Same<keyof Messages['verificationLevel'], VerificationLevel>;
  verificationStatus: Same<keyof Messages['verificationStatus'], VerificationStatus>;
  verificationVerdict: Same<keyof Messages['verificationVerdict'], VerificationVerdict>;
  /** add-respaldo-aliados. */
  coverageProduct: Same<keyof Messages['coverage']['product'], CoverageProduct>;
  coveragePartnerType: Same<keyof Messages['coverage']['partnerType'], CoveragePartnerType>;
  coverageStatus: Same<keyof Messages['coverage']['status'], CoverageRequestStatus>;
  claimStatus: Same<keyof Messages['coverage']['claimStatus'], ClaimStatus>;
  claimComponent: Same<keyof Messages['coverage']['component'], ClaimComponent>;
  includedStatus: Same<keyof Messages['coverage']['includedStatus'], IncludedWarrantyStatus>;
  ruleEvent: Same<keyof Messages['coverage']['ruleEvent'], RuleEvent>;
  ruleMode: Same<keyof Messages['coverage']['ruleMode'], RuleMode>;
  reconciliationStatus: Same<keyof Messages['coverage']['reconciliationStatus'], ReconciliationStatus>;
  lineStatus: Same<keyof Messages['coverage']['lineStatus'], LineStatus>;
  attributionKind: Same<keyof Messages['coverage']['attributionKind'], AttributionKind>;
} = {
  features: true,
  categories: true,
  bodyType: true,
  drivetrain: true,
  usage: true,
  cargoBodyType: true,
  cabType: true,
  exteriorColor: true,
  interiorColor: true,
  origin: true,
  declaredStatusShort: true,
  sheetLevel: true,
  specFieldLabels: true,
  featureKeywords: true,
  drivetrainKeywords: true,
  condition: true,
  sort: true,
  appointmentStatus: true,
  appointmentWeekday: true,
  transferStatus: true,
  transferPayer: true,
  transferParty: true,
  certificationLevel: true,
  inspectionLevel: true,
  inspectionStatus: true,
  partnerAppointmentStatus: true,
  partnerStatus: true,
  partnerKind: true,
  partnerService: true,
  alertCode: true,
  panel: true,
  damageType: true,
  damageSeverity: true,
  checklistOutcome: true,
  checklistCategory: true,
  failEffect: true,
  estimateStatus: true,
  pricePosition: true,
  confidenceLevel: true,
  priceFactor: true,
  buyerUsage: true,
  buyerPriority: true,
  recommendationReason: true,
  pricingUseCase: true,
  catalogVehicleType: true,
  catalogSource: true,
  catalogPendingLevel: true,
  catalogPendingStatus: true,
  catalogPendingOrigin: true,
  catalogDecision: true,
  catalogFuelType: true,
  catalogDriveType: true,
  catalogTransmission: true,
  catalogImportError: true,
  chargePurpose: true,
  promotionPlan: true,
  promotionStatus: true,
  socialNetwork: true,
  socialPostStatus: true,
  socialPublisher: true,
  socialVideoStatus: true,
  socialVideoKind: true,
  socialVideoAvatar: true,
  socialVideoVoice: true,
  videoNetwork: true,
  listingStatus: true,
  promotionSource: true,
  promotionCreditSource: true,
  promotionCreditStatus: true,
  soldVia: true,
  notificationType: true,
  socialPostKind: true,
  roundupTheme: true,
  parseWarning: true,
  creditRateType: true,
  creditEmploymentType: true,
  creditCapacity: true,
  creditStatus: true,
  creditIssue: true,
  creditProductKind: true,
  creditLeadStatus: true,
  creditQualificationReason: true,
  creditRemunerationMode: true,
  creditCommissionKind: true,
  creditSettlementStatus: true,
  trustSealStatus: true,
  trustSealSuspension: true,
  reviewModuleKey: true,
  reviewModuleTone: true,
  reviewSource: true,
  reviewSourceBy: true,
  verificationLevel: true,
  verificationStatus: true,
  verificationVerdict: true,
  coverageProduct: true,
  coveragePartnerType: true,
  coverageStatus: true,
  claimStatus: true,
  claimComponent: true,
  includedStatus: true,
  ruleEvent: true,
  ruleMode: true,
  reconciliationStatus: true,
  lineStatus: true,
  attributionKind: true,
};
