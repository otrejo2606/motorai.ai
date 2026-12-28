import { obdCodeTone } from './obd';
import { newDamageParts, trustSealReviewState, trustSealSuspensionKeys } from './trustSeal';
import type {
  InspectionReport,
  IsoDateTime,
  ListingTrustSeal,
  TrustSealReview,
  VerificationReport,
  VerificationVerdict,
} from './types';

// Modulos del informe y de la ficha (add-sello-trust-verified D8, Plan maestro seccion 9): cada modulo dice fecha,
// fuente (IA, persona, taller, Registro via proveedor, notaria) y un estado con significado. Verde solo para una
// revision completa sin observaciones, ambar para observaciones, rojo para alertas criticas y gris para pendiente.
// La interfaz siempre acompana el color con texto.

export const REVIEW_MODULE_KEYS = ['registry', 'body', 'mechanical', 'notary'] as const;
export type ReviewModuleKey = (typeof REVIEW_MODULE_KEYS)[number];

export const REVIEW_MODULE_TONES = ['complete', 'observation', 'critical', 'pending'] as const;
export type ReviewModuleTone = (typeof REVIEW_MODULE_TONES)[number];

/** Quien hizo la revision. */
export const REVIEW_SOURCES = ['AI', 'PERSON', 'WORKSHOP', 'REGISTRY_PROVIDER', 'NOTARY'] as const;
export type ReviewSource = (typeof REVIEW_SOURCES)[number];

/**
 * Un hallazgo del modulo. Lleva un codigo del sello (code), un dano por panel (panel + damageType) o un texto ya
 * escrito por una persona (text). photoUrl y date permiten ver la foto y la fecha de la revision.
 */
export interface ReviewModuleItem {
  tone: 'observation' | 'critical';
  code?: string;
  panel?: string;
  damageType?: string;
  severity?: string;
  checklistKey?: string | null;
  checklistCode?: string;
  obdCode?: string;
  /** Motivo de la suspension del sello que toca a este modulo (visible para todos). */
  suspensionReason?: string;
  text?: string;
  photoUrl?: string | null;
  date?: IsoDateTime | null;
  source?: ReviewSource;
}

export interface ReviewModule {
  key: ReviewModuleKey;
  tone: ReviewModuleTone;
  /** Fecha de la revision; null si esta pendiente. */
  date: IsoDateTime | null;
  /** Vigencia de la revision, si tiene. */
  validUntil?: IsoDateTime | null;
  /** true si la revision existio pero ya vencio (se muestra como pendiente de renovar). */
  expired?: boolean;
  sources: ReviewSource[];
  /** Nombre del taller o del proveedor, si se conoce. */
  sourceName?: string | null;
  items: ReviewModuleItem[];
  /** Texto libre de la persona que reviso (informe de verificacion). */
  summary?: string | null;
  /** Por que no hay evidencia (clave i18n bajo reviewModules.pending.*). */
  pendingReason?: 'missing' | 'expired' | 'notIncluded' | 'noData';
}

const CRITICAL_SEVERITIES = new Set(['SEVERE', 'STRUCTURAL']);

/** Tono del modulo segun sus hallazgos: rojo gana a ambar; sin hallazgos, verde. */
export function toneOf(items: ReviewModuleItem[]): ReviewModuleTone {
  if (items.some((item) => item.tone === 'critical')) return 'critical';
  if (items.length > 0) return 'observation';
  return 'complete';
}

function uniqueSources(sources: (ReviewSource | false | null | undefined)[]): ReviewSource[] {
  return REVIEW_SOURCES.filter((source) => sources.includes(source));
}

function pending(key: ReviewModuleKey, sources: ReviewSource[], pendingReason: ReviewModule['pendingReason']): ReviewModule {
  return { key, tone: 'pending', date: null, sources, items: [], pendingReason };
}

function verdictTone(verdict: VerificationVerdict | null): ReviewModuleTone {
  switch (verdict) {
    case 'CRITICAL':
      return 'critical';
    case 'OBSERVATIONS':
      return 'observation';
    case 'NO_FINDINGS':
      return 'complete';
    default:
      return 'observation';
  }
}

// ---------- Informe de inspeccion (certificacion) ----------

function damageItems(report: InspectionReport): ReviewModuleItem[] {
  const photoOf = (slot: string | null) => report.photos.find((photo) => photo.slot === slot)?.publicUrl ?? null;
  return report.findings.map((finding) => ({
    tone: CRITICAL_SEVERITIES.has(finding.severity) ? 'critical' : 'observation',
    panel: finding.panel,
    damageType: finding.damageType,
    severity: finding.severity,
    photoUrl: photoOf(finding.slot),
    date: report.analyzedAt ?? report.decidedAt,
    source: finding.source === 'ANALYST' ? 'PERSON' : 'AI',
  }));
}

/** Contraste del VIN y la placa leidos en la inspeccion con el Registro. */
export function registryModuleFromInspection(report: InspectionReport): ReviewModule {
  const sources = uniqueSources(['REGISTRY_PROVIDER', 'AI', report.reviewedByAnalyst && 'PERSON']);
  const results = [report.vinMatch, report.plateMatch];
  if (results.every((result) => result === null || result === 'UNKNOWN')) return pending('registry', sources, 'noData');
  const items: ReviewModuleItem[] = [];
  if (report.vinMatch === 'MISMATCH') items.push({ tone: 'critical', code: 'ALERT_VIN_MISMATCH' });
  if (report.plateMatch === 'MISMATCH') items.push({ tone: 'critical', code: 'ALERT_PLATE_MISMATCH' });
  if (report.vinMatch === 'UNREADABLE') items.push({ tone: 'observation', code: 'ALERT_VIN_UNREADABLE' });
  if (report.colorMatch === 'MISMATCH') items.push({ tone: 'observation', code: 'ALERT_COLOR_MISMATCH' });
  return { key: 'registry', tone: toneOf(items), date: report.analyzedAt ?? report.decidedAt, sources, items };
}

/** Carroceria con IA: danos por panel con su foto; una persona los revisa si el analista intervino. */
export function bodyModuleFromInspection(report: InspectionReport): ReviewModule {
  const items = damageItems(report);
  const person = report.reviewedByAnalyst || report.findings.some((finding) => finding.source === 'ANALYST');
  const sources = uniqueSources(['AI', person && 'PERSON']);
  const date = report.analyzedAt ?? report.decidedAt;
  if (!date) return pending('body', sources, 'missing');
  return { key: 'body', tone: toneOf(items), date, sources, items };
}

/** Inspeccion mecanica del taller: lista de chequeo y codigos OBD. Solo existe en una inspeccion en taller. */
export function mechanicalModuleFromInspection(report: InspectionReport): ReviewModule {
  const sources: ReviewSource[] = ['WORKSHOP'];
  if (report.mode !== 'PARTNER' || report.checklist.length === 0) {
    return { ...pending('mechanical', sources, report.mode !== 'PARTNER' ? 'notIncluded' : 'missing'), sourceName: report.partner?.name ?? null };
  }
  const items: ReviewModuleItem[] = [];
  for (const line of report.checklist) {
    if (line.result === 'FAIL' || line.result === 'ATTENTION') {
      items.push({ tone: 'observation', checklistKey: line.labelKey, checklistCode: line.code, text: line.notes ?? undefined, source: 'WORKSHOP' });
    }
  }
  // add-lectura-obd: critico en rojo (suspende el sello), observaciones en ambar; pendientes, historial e
  // informativos no cambian el tono (se ven en la tabla de codigos del informe).
  for (const obd of report.obdCodes) {
    const tone = obdCodeTone(obd);
    if (tone === 'info') continue;
    items.push({
      tone,
      obdCode: obd.code,
      severity: obd.severity ?? undefined,
      text: obd.description ?? obd.scannerDescription ?? undefined,
      source: 'WORKSHOP',
    });
  }
  for (const finding of damageItems(report)) {
    if (finding.tone === 'critical') items.push({ ...finding, source: 'WORKSHOP' });
  }
  return {
    key: 'mechanical',
    tone: toneOf(items),
    date: report.decidedAt,
    sources,
    sourceName: report.partner?.name ?? null,
    items,
  };
}

export function inspectionReportModules(report: InspectionReport): ReviewModule[] {
  return [registryModuleFromInspection(report), bodyModuleFromInspection(report), mechanicalModuleFromInspection(report)];
}

// ---------- Ficha del anuncio (sello + informe de la inspeccion certificada) ----------

function fromReview(review: TrustSealReview | null | undefined, key: ReviewModuleKey, sources: ReviewSource[], now: Date) {
  const state = trustSealReviewState(review, now);
  if (state === 'missing') return pending(key, sources, 'missing');
  if (state === 'expired') {
    return { ...pending(key, sources, 'expired'), date: review?.completedAt ?? null, validUntil: review?.validUntil ?? null, expired: true };
  }
  return null;
}

/** Modulo de cada codigo del sello: REGISTRY_* y el VIN van al Registro; MECHANICAL_* al taller; el resto a carroceria. */
export function sealCodeModule(code: string): ReviewModuleKey {
  if (code.startsWith('REGISTRY_') || code === 'LISTING_VIN_MISMATCH' || code === 'ALERT_VIN_MISMATCH') return 'registry';
  // MILEAGE_*: kilometraje por verificar (tarjeta de revisión técnica o historial).
  if (code.startsWith('MECHANICAL_') || code.startsWith('OBD_') || code.startsWith('MILEAGE_')) return 'mechanical';
  return 'body';
}

function sealItems(seal: ListingTrustSeal, key: ReviewModuleKey): ReviewModuleItem[] {
  const items: ReviewModuleItem[] = [];
  for (const code of seal.criticalReasons ?? []) {
    if (sealCodeModule(code) === key) items.push({ tone: 'critical', code, ...(newDamageParts(code) ?? {}) });
  }
  for (const code of seal.observations) {
    if (sealCodeModule(code) === key) items.push({ tone: 'observation', code, ...(newDamageParts(code) ?? {}) });
  }
  return items;
}

const SUSPENSION_MODULE: Record<string, ReviewModuleKey> = {
  REGISTRY_IMPEDIMENT: 'registry',
  VIN_MISMATCH: 'registry',
  MECHANICAL_RISK: 'mechanical',
  NEW_DAMAGE: 'body',
  CRITICAL_ALERT: 'body',
  MILEAGE_INCONSISTENCY: 'mechanical',
};

/** Motivos de suspension de este modulo: se muestran aunque el publico no vea los codigos. */
function suspensionReasonsFor(seal: ListingTrustSeal, key: ReviewModuleKey): string[] {
  if (seal.status !== 'SUSPENDED') return [];
  // MECHANICAL_RISK_TIVE: el riesgo mecanico viene de la tarjeta TIVE de DEKRA, no del taller.
  return trustSealSuspensionKeys(seal).filter((reason) => SUSPENSION_MODULE[reason.replace(/_TIVE$/, '')] === key);
}

/**
 * Modulos de la ficha: fechas y vigencias del sello; los danos con foto salen del informe de la inspeccion
 * certificada cuando esta disponible. Sin evidencia, el modulo queda pendiente.
 */
export function listingReviewModules(
  seal: ListingTrustSeal,
  report: InspectionReport | null | undefined,
  now: Date = new Date(),
): ReviewModule[] {
  const modules: ReviewModule[] = [];

  const registrySources: ReviewSource[] = ['REGISTRY_PROVIDER'];
  const registry = fromReview(seal.registry, 'registry', registrySources, now) ?? {
    key: 'registry' as const,
    tone: 'complete' as ReviewModuleTone,
    date: seal.registry.completedAt,
    validUntil: seal.registry.validUntil,
    sources: registrySources,
    items: sealItems(seal, 'registry'),
  };
  modules.push(registry);

  const reportItems = report ? damageItems(report) : [];
  const person = report ? report.reviewedByAnalyst || report.findings.some((f) => f.source === 'ANALYST') : false;
  const bodySources = uniqueSources(['AI', person && 'PERSON']);
  const body = fromReview(seal.aiInspection, 'body', bodySources, now) ?? {
    key: 'body' as const,
    tone: 'complete' as ReviewModuleTone,
    date: seal.aiInspection.completedAt,
    validUntil: seal.aiInspection.validUntil,
    sources: bodySources,
    // Con el informe se muestran los danos por panel con foto; sin el, los codigos del sello.
    items: reportItems.length > 0
      ? [...reportItems, ...sealItems(seal, 'body').filter((item) => !item.code?.startsWith('DAMAGE_'))]
      : sealItems(seal, 'body'),
  };
  modules.push(body);

  const mechanicalSources: ReviewSource[] = ['WORKSHOP'];
  const mechanical = fromReview(seal.mechanicalReview, 'mechanical', mechanicalSources, now) ?? {
    key: 'mechanical' as const,
    tone: 'complete' as ReviewModuleTone,
    date: seal.mechanicalReview.completedAt,
    validUntil: seal.mechanicalReview.validUntil,
    sources: mechanicalSources,
    sourceName: report?.mode === 'PARTNER' ? report.partner?.name ?? null : null,
    items: [
      ...(report?.mode === 'PARTNER' ? mechanicalModuleFromInspection(report).items : []),
      ...sealItems(seal, 'mechanical'),
    ],
  };
  modules.push(mechanical);

  return modules.map((module) => {
    const reasons = suspensionReasonsFor(seal, module.key);
    if (reasons.length === 0) return module.tone === 'pending' ? module : { ...module, tone: toneOf(module.items) };
    // Suspendido: el modulo pasa a rojo y dice por que, aunque su revision este pendiente o vencida.
    const items: ReviewModuleItem[] = [
      ...reasons.map((reason) => ({ tone: 'critical' as const, suspensionReason: reason })),
      ...module.items,
    ];
    return { ...module, tone: 'critical' as const, items, pendingReason: undefined };
  });
}

// ---------- Informe de verificacion compartible (/informe/:token) ----------

/**
 * Modulos del informe de una orden de verificacion. Registro: datos estructurados del proveedor. Carroceria y
 * mecanica: el informe de la inspeccion si se pudo leer; si no, el resumen escrito por la persona que reviso, con el
 * tono del veredicto.
 */
export function verificationReportModules(
  report: VerificationReport,
  inspection: InspectionReport | null | undefined,
): ReviewModule[] {
  const registrySources: ReviewSource[] = ['REGISTRY_PROVIDER'];
  const registryData = report.registry;
  let registry: ReviewModule;
  if (!registryData || registryData.answer === 'NO_DATA' || !registryData.status) {
    registry = pending('registry', registrySources, 'noData');
  } else {
    const items: ReviewModuleItem[] = registryData.transferBlocked
      ? (registryData.transferBlockReason ?? 'BLOCKED').split(',').map((code) => ({ tone: 'critical' as const, code: 'REGISTRY_' + code.trim() }))
      : [];
    if (registryData.status !== 'REGISTRY_VERIFIED') items.push({ tone: 'observation', code: 'REGISTRY_NOT_VERIFIED' });
    registry = { key: 'registry', tone: toneOf(items), date: registryData.checkedAt, sources: registrySources, items };
  }

  let body: ReviewModule;
  if (inspection) {
    body = { ...bodyModuleFromInspection(inspection), summary: report.aiSummary };
    if (report.aiSummary) body.sources = uniqueSources([...body.sources, 'PERSON']);
  } else if (report.aiSummary) {
    body = {
      key: 'body',
      tone: verdictTone(report.verdict),
      date: report.deliveredAt,
      sources: ['AI', 'PERSON'],
      items: [],
      summary: report.aiSummary,
    };
  } else {
    body = pending('body', ['AI', 'PERSON'], 'missing');
  }

  let mechanical: ReviewModule;
  if (report.level !== 'FULL') {
    mechanical = pending('mechanical', ['WORKSHOP'], 'notIncluded');
  } else if (inspection && inspection.mode === 'PARTNER' && inspection.checklist.length > 0) {
    mechanical = { ...mechanicalModuleFromInspection(inspection), summary: report.mechanicalSummary };
  } else if (report.mechanicalSummary) {
    mechanical = {
      key: 'mechanical',
      tone: verdictTone(report.verdict),
      date: report.deliveredAt,
      sources: ['WORKSHOP'],
      sourceName: report.partner?.name ?? null,
      items: [],
      summary: report.mechanicalSummary,
    };
  } else {
    mechanical = { ...pending('mechanical', ['WORKSHOP'], 'missing'), sourceName: report.partner?.name ?? null };
  }
  return [registry, body, mechanical];
}
