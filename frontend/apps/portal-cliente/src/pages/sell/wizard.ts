/**
 * Orden del asistente. Los diez pasos se agrupan en cuatro etapas visibles (SELL_STAGES): «Su carro» (placa y datos
 * del anuncio), «Fotos» (las tomas del protocolo), «Detalles y precio» (equipamiento, y venta y citas) y «Verificar y
 * enviar» (consulta al Registro Nacional por convenio; solo si el registro no pudo responder se pide el informe PDF y
 * se espera su revision; luego la ficha verificada y el envio). Ningun paso se quito: los valores de ?step= son los
 * mismos de siempre, y por eso un enlace guardado sigue abriendo su paso.
 */
export const SELL_STEPS = [
  'plate',
  'data',
  'photos',
  'equipment',
  'sale',
  'lookup',
  'registry',
  'status',
  'vehicle',
  'submit',
] as const;
export type SellStep = (typeof SELL_STEPS)[number];

export interface WizardIds {
  vehicleId?: string;
  listingId?: string;
  /** Tipo de vehiculo elegido con la placa (add-motos-cuadraciclos), hasta que exista el borrador. */
  category?: string;
}

/**
 * Lo que un paso hace antes de que el asistente lo deje por el indicador de pasos (design D17): guarda lo pendiente y
 * devuelve true para seguir, o false para quedarse (validacion o guardado fallido; el paso muestra el error).
 */
export type LeaveGuard = () => Promise<boolean>;

/** Estado del asistente; los ids viajan en la URL (no son secretos) para poder retomar el flujo. */
export interface WizardProps {
  vehicleId?: string;
  listingId?: string;
  category?: string;
  go: (step: SellStep, ids?: WizardIds) => void;
  /** El paso registra su guarda al montarse y la quita (null) al desmontarse. */
  registerLeaveGuard?: (guard: LeaveGuard | null) => void;
}

/**
 * Etapas visibles del asistente. Cada etapa tiene partes; una parte agrupa los pasos que el vendedor ve como uno solo
 * (la consulta al registro, el informe PDF de contingencia y su revision son «Registro Nacional»). La clave de la
 * parte es su primer paso, que es tambien el que se abre al elegirla.
 */
export const SELL_STAGES = [
  { key: 'car', parts: [['plate'], ['data']] },
  { key: 'photos', parts: [['photos']] },
  { key: 'details', parts: [['equipment'], ['sale']] },
  { key: 'verify', parts: [['lookup', 'registry', 'status'], ['vehicle'], ['submit']] },
] as const satisfies readonly { key: string; parts: readonly (readonly SellStep[])[] }[];
export type SellStageKey = (typeof SELL_STAGES)[number]['key'];

export interface StagePosition {
  /** Indice de la etapa (0 a 3). */
  stage: number;
  /** Indice de la parte dentro de la etapa. */
  part: number;
  /** Partes de la etapa. */
  parts: number;
}

/** Etapa y parte de un paso. */
export function stagePosition(step: SellStep): StagePosition {
  for (let stage = 0; stage < SELL_STAGES.length; stage += 1) {
    const parts: readonly (readonly SellStep[])[] = SELL_STAGES[stage].parts;
    const part = parts.findIndex((steps) => steps.includes(step));
    if (part >= 0) return { stage, part, parts: parts.length };
  }
  return { stage: 0, part: 0, parts: 1 };
}

/** Primer paso de cada parte de una etapa. */
export function stageEntrySteps(stage: number): SellStep[] {
  const parts: readonly (readonly SellStep[])[] = SELL_STAGES[stage].parts;
  return parts.map((steps) => steps[0]);
}

/**
 * Paso que se abre al elegir una etapa en la barra: la parte mas avanzada de esa etapa que ya se puede abrir (para
 * retomar donde se quedo) o, si ninguna se puede, la primera con su motivo de bloqueo.
 */
export function stageTarget(
  stage: number,
  ids: WizardIds,
  current: number,
  furthest: number,
): { step: SellStep; block: StepBlock | null } {
  const entries = stageEntrySteps(stage);
  const reached = Math.max(furthest, current);
  let open: SellStep | null = null;
  for (const entry of entries) {
    const index = SELL_STEPS.indexOf(entry);
    if (stepBlock(index, ids, current, furthest) === null && (open === null || index <= reached)) open = entry;
  }
  if (open) return { step: open, block: null };
  return { step: entries[0], block: stepBlock(SELL_STEPS.indexOf(entries[0]), ids, current, furthest) };
}

/** Avance total en porcentaje (0 a 100) segun la parte actual; cada etapa pesa lo mismo. */
export function wizardProgress(step: SellStep): number {
  const position = stagePosition(step);
  return Math.round(((position.stage + position.part / position.parts) / SELL_STAGES.length) * 100);
}

export function isSellStep(value: string | null): value is SellStep {
  return value !== null && (SELL_STEPS as readonly string[]).includes(value);
}

/** Pasos que necesitan el borrador del anuncio (lo crea «Datos del anuncio»). */
const NEEDS_DRAFT: readonly SellStep[] = ['equipment', 'sale', 'photos', 'lookup', 'submit'];

/** Motivo por el que un paso del indicador aun no se puede abrir (sell.stepper.blocked.MOTIVO en i18n). */
export type StepBlock = 'needsVehicle' | 'needsDraft' | 'notReached';

/**
 * Reglas del indicador de pasos clicable (design D17): se puede abrir cualquier paso ya visitado y el siguiente del
 * actual, siempre que tenga sus requisitos (vehiculo creado por la placa; borrador para los pasos de NEEDS_DRAFT). Son
 * las mismas condiciones que resolveStep de SellPage, para que el indicador no ofrezca un paso que luego se redirige.
 */
export function stepBlock(index: number, ids: WizardIds, current: number, furthest: number): StepBlock | null {
  const step = SELL_STEPS[index];
  if (step !== 'plate' && !ids.vehicleId) return 'needsVehicle';
  if (NEEDS_DRAFT.includes(step) && !ids.listingId) return 'needsDraft';
  if (index > Math.max(furthest, current) && index !== current + 1) return 'notReached';
  return null;
}

/** Ruta para retomar un anuncio desde "Mis anuncios". */
export function resumePath(step: SellStep, ids: WizardIds): string {
  const params = new URLSearchParams({ step });
  if (ids.vehicleId) params.set('vehicleId', ids.vehicleId);
  if (ids.listingId) params.set('listingId', ids.listingId);
  return '/sell?' + params.toString();
}
