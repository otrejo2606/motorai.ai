import { describe, expect, it } from 'vitest';
import type { FieldErrors } from 'react-hook-form';
import type { NotaryFormValues } from './notaryForm';
import { NOTARY_STEPS, STEP_FIELDS, collectStepIssues } from './notarySteps';
import { emptyValues } from './notaryForm';

describe('collectStepIssues', () => {
  it('ordena los errores por paso y por campo, y apunta al primer horario con error', () => {
    const errors = {
      policyAmount: { type: 'custom', message: 'notary.validation.amount' },
      officeHours: [undefined, { closesAt: { type: 'custom', message: 'notary.validation.slot' } }],
      professionalEmail: { type: 'custom', message: 'notary.validation.email' },
    } as unknown as FieldErrors<NotaryFormValues>;
    const issues = collectStepIssues(errors);
    expect(issues.map((issue) => [issue.step, issue.path, issue.message])).toEqual([
      ['person', 'professionalEmail', 'notary.validation.email'],
      ['office', 'officeHours.1.closesAt', 'notary.validation.slot'],
      ['policy', 'policyAmount', 'notary.validation.amount'],
    ]);
    expect(issues[1]?.stepIndex).toBe(NOTARY_STEPS.indexOf('office'));
  });

  it('no devuelve nada sin errores', () => {
    expect(collectStepIssues({})).toEqual([]);
  });

  it('cada campo del formulario pertenece a un paso', () => {
    const mapped = Object.values(STEP_FIELDS).flat().sort();
    expect(mapped).toEqual(Object.keys(emptyValues()).sort());
  });
});
