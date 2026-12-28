import type { FieldErrors } from 'react-hook-form';
import type { NotaryFormValues } from './notaryForm';

export const NOTARY_STEPS = ['person', 'bar', 'dnn', 'office', 'policy', 'documents', 'review'] as const;
export type NotaryStepKey = (typeof NOTARY_STEPS)[number];

type FieldName = keyof NotaryFormValues;

/** Campos de cada paso, en el orden en que se muestran (para saltar al primero con error). */
export const STEP_FIELDS: Record<NotaryStepKey, readonly FieldName[]> = {
  person: ['fullName', 'idType', 'idNumber', 'professionalEmail', 'professionalPhone'],
  bar: [
    'barCardNumber',
    'barAdmissionDate',
    'barStandingCertificateDate',
    'barStandingValidUntil',
    'barStandingDeclared',
  ],
  dnn: [
    'dnnNotaryCode',
    'dnnEnabledSince',
    'dnnCertificateExpiresOn',
    'dnnNoSuspensionDeclared',
    'digitalSignature',
    'digitalSignatureExpiresOn',
  ],
  office: [
    'officeName',
    'officeProvince',
    'officeCanton',
    'officeDistrict',
    'officePhone',
    'officeAddress',
    'officeHours',
    'serviceModalities',
    'offersDigitalDeed',
    'coverageProvinces',
  ],
  policy: ['policyInsurer', 'policyNumber', 'policyAmount', 'policyCurrency', 'policyValidFrom', 'policyValidUntil'],
  documents: [],
  review: ['dataConsent', 'termsAccepted'],
};

export interface StepIssue {
  step: NotaryStepKey;
  stepIndex: number;
  field: FieldName;
  /** Ruta registrada en react-hook-form para enfocar el campo (por ejemplo officeHours.0.closesAt). */
  path: string;
  /** Clave i18n del mensaje de validacion. */
  message: string;
}

type ErrorNode = { message?: unknown; [key: string]: unknown } | undefined;

/** Primera hoja con mensaje dentro de un error anidado (arreglos de horarios), con su ruta. */
function firstLeaf(node: unknown, path: string): { path: string; message: string } | null {
  if (!node || typeof node !== 'object') return null;
  const error = node as ErrorNode;
  if (typeof error?.message === 'string' && error.message !== '') return { path, message: error.message };
  const entries = Array.isArray(node)
    ? node.map((value, index) => [String(index), value] as const)
    : Object.entries(node);
  for (const [key, child] of entries) {
    if (key === 'ref' || key === 'type' || key === 'types' || key === 'root') continue;
    const leaf = firstLeaf(child, path + '.' + key);
    if (leaf) return leaf;
  }
  return null;
}

/** Errores del formulario agrupados por paso y en orden de pantalla: el primero es el que se debe abrir y enfocar. */
export function collectStepIssues(errors: FieldErrors<NotaryFormValues>): StepIssue[] {
  const issues: StepIssue[] = [];
  NOTARY_STEPS.forEach((step, stepIndex) => {
    for (const field of STEP_FIELDS[step]) {
      const leaf = firstLeaf(errors[field], field);
      if (leaf) issues.push({ step, stepIndex, field, path: leaf.path, message: leaf.message });
    }
  });
  return issues;
}
