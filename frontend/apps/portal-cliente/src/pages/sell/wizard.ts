/**
 * Orden del asistente (add-consulta-credid-vehiculos): placa, datos declarados y fotos primero; luego la consulta al
 * Registro Nacional por convenio (Credid). Solo si el registro no pudo responder se pide el informe PDF (contingencia)
 * y se espera su revision; al final, la ficha verificada y el envio. El equipamiento, el marchamo, la RTV y la ficha
 * tecnica van despues de los datos declarados (add-caracteristicas-vehiculo). «Venta y citas» (traspaso con notario
 * aliado, quien lo paga y el horario para mostrar el vehiculo) va despues del equipamiento (add-citas-y-compraventa).
 */
export const SELL_STEPS = [
  'plate',
  'data',
  'equipment',
  'sale',
  'photos',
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
