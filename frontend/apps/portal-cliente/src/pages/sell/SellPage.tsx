import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useProfile } from '@motoria/api';
import { Alert, PageTitle, Stepper } from '@motoria/ui';
import {
  SELL_STAGES,
  SELL_STEPS,
  isSellStep,
  stageEntrySteps,
  stagePosition,
  stageTarget,
  stepBlock,
  wizardProgress,
  type LeaveGuard,
  type SellStep,
  type WizardIds,
} from './wizard';
import './sell-stages.css';
import { PlateStep } from './PlateStep';
import { RegistryLookupStep } from './RegistryLookupStep';
import { RegistryStep } from './RegistryStep';
import { RegistryStatusStep } from './RegistryStatusStep';
import { VehicleReviewStep } from './VehicleReviewStep';
import { DeclaredDataStep } from './DeclaredDataStep';
import { EquipmentStep } from './EquipmentStep';
import { PhotosStep } from './PhotosStep';
import { SaleStep } from './SaleStep';
import { SubmitStep } from './SubmitStep';

function resolveStep(requested: SellStep, ids: WizardIds): SellStep {
  if (requested !== 'plate' && !ids.vehicleId) return 'plate';
  // El equipamiento, la venta y citas, las fotos, la consulta al registro y el envio necesitan el borrador del anuncio
  // (datos declarados).
  if (
    (requested === 'equipment' ||
      requested === 'sale' ||
      requested === 'photos' ||
      requested === 'lookup' ||
      requested === 'submit') &&
    !ids.listingId
  ) {
    return 'data';
  }
  return requested;
}

// Paso mas avanzado visitado en este flujo (design D17). Va en sessionStorage para sobrevivir a una recarga; si el
// navegador no lo deja, queda solo en memoria. No es estado de negocio: solo decide que pasos del indicador se abren.
const FURTHEST_KEY = 'motoria.sell.furthest.';

function readStoredFurthest(flow: string): number {
  try {
    const raw = window.sessionStorage.getItem(FURTHEST_KEY + flow);
    const value = raw === null ? -1 : Number(raw);
    return Number.isInteger(value) ? value : -1;
  } catch {
    return -1;
  }
}

function writeStoredFurthest(flow: string, value: number): void {
  try {
    window.sessionStorage.setItem(FURTHEST_KEY + flow, String(value));
  } catch {
    // Sin almacenamiento del navegador: el valor queda en memoria (furthestMemory).
  }
}

export function SellPage() {
  const { t } = useTranslation();
  const [searchParams, setSearchParams] = useSearchParams();
  const profile = useProfile();

  const ids: WizardIds = {
    vehicleId: searchParams.get('vehicleId') ?? undefined,
    listingId: searchParams.get('listingId') ?? undefined,
    category: searchParams.get('category') ?? undefined,
  };
  const rawStep = searchParams.get('step');
  const step = resolveStep(isSellStep(rawStep) ? rawStep : 'plate', ids);
  const currentIndex = SELL_STEPS.indexOf(step);

  const go = useCallback(
    (next: SellStep, nextIds?: WizardIds) => {
      const params = new URLSearchParams(searchParams);
      params.set('step', next);
      const merged = { ...ids, ...nextIds };
      if (merged.vehicleId) params.set('vehicleId', merged.vehicleId);
      if (merged.listingId) params.set('listingId', merged.listingId);
      if (merged.category) params.set('category', merged.category);
      setSearchParams(params);
      window.scrollTo({ top: 0 });
    },
    [ids, searchParams, setSearchParams],
  );

  const flow = ids.listingId ?? ids.vehicleId ?? 'new';
  const furthestMemory = useRef<Record<string, number>>({});
  const furthest = Math.max(currentIndex, readStoredFurthest(flow), furthestMemory.current[flow] ?? -1);
  useEffect(() => {
    furthestMemory.current[flow] = furthest;
    writeStoredFurthest(flow, furthest);
  }, [flow, furthest]);

  // Guarda del paso actual (hoy solo «Equipamiento»): guarda lo pendiente antes de salir por el indicador de pasos.
  const leaveGuard = useRef<LeaveGuard | null>(null);
  const registerLeaveGuard = useCallback((guard: LeaveGuard | null) => {
    leaveGuard.current = guard;
  }, []);
  const [leaving, setLeaving] = useState(false);

  const selectStep = async (next: SellStep) => {
    if (leaving || next === step) return;
    const guard = leaveGuard.current;
    if (guard) {
      setLeaving(true);
      let canLeave = false;
      try {
        canLeave = await guard();
      } finally {
        setLeaving(false);
      }
      if (!canLeave) return;
    }
    go(next);
  };

  // Cuatro etapas visibles sobre los diez pasos (ninguno se quito): la barra muestra las etapas y, debajo, las partes
  // de la etapa actual con su avance.
  const position = stagePosition(step);
  const stageTargets = SELL_STAGES.map((_, index) => stageTarget(index, ids, currentIndex, furthest));
  const stageSteps = SELL_STAGES.map((stage, index) => ({
    key: stage.key,
    label: t('sell.stages.' + stage.key),
    disabledReason: stageTargets[index].block ? t('sell.stepper.blocked.' + stageTargets[index].block) : null,
  }));
  const parts = stageEntrySteps(position.stage).map((entry, index) => {
    const block = stepBlock(SELL_STEPS.indexOf(entry), ids, currentIndex, furthest);
    return {
      step: entry,
      label: t('sell.parts.' + entry),
      current: index === position.part,
      done: index < position.part,
      reason: index === position.part || !block ? null : t('sell.stepper.blocked.' + block),
    };
  });
  const progress = wizardProgress(step);

  const wizard = { vehicleId: ids.vehicleId, listingId: ids.listingId, category: ids.category, go, registerLeaveGuard };
  const needsIdentity = profile.data !== undefined && profile.data.identityLevel === 'LEVEL_1';

  return (
    <>
      <PageTitle subtitle={t('sell.subtitle')}>{t('sell.title')}</PageTitle>
      <Stepper
        steps={stageSteps}
        current={position.stage}
        label={t('sell.stepper.label')}
        busy={leaving}
        onSelect={(index) => {
          void selectStep(stageTargets[index].step);
        }}
      />
      <div className="m-sell-stage">
        <p className="m-sell-stage__where">
          <strong>
            {t('sell.stageOf', { current: position.stage + 1, total: SELL_STAGES.length })}
            {': '}
            {t('sell.stages.' + SELL_STAGES[position.stage].key)}
          </strong>
          {parts.length > 1 ? ' · ' + t('sell.partOf', { current: position.part + 1, total: parts.length }) : ''}
        </p>
        <div
          className="m-sell-stage__bar"
          role="progressbar"
          aria-label={t('sell.progressLabel')}
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={progress}
          aria-valuetext={t('sell.progressText', { percent: progress })}
        >
          <span style={{ width: progress + '%' }} />
        </div>
        {parts.length > 1 ? (
          <ol className="m-sell-stage__parts" aria-label={t('sell.partsLabel')}>
            {parts.map((part) => (
              <li key={part.step}>
                <button
                  type="button"
                  className={
                    'm-sell-stage__part' +
                    (part.current ? ' m-sell-stage__part--current' : part.done ? ' m-sell-stage__part--done' : '')
                  }
                  aria-current={part.current ? 'step' : undefined}
                  aria-disabled={part.reason || leaving ? true : undefined}
                  title={part.reason ?? part.label}
                  onClick={() => {
                    if (part.reason || part.current) return;
                    void selectStep(part.step);
                  }}
                >
                  {part.label}
                  {part.reason ? <span className="m-visually-hidden"> ({part.reason})</span> : null}
                </button>
              </li>
            ))}
          </ol>
        ) : null}
        <p className="m-field__hint">{t('sell.autosaveHint')}</p>
      </div>
      <p className="m-visually-hidden" role="status">
        {leaving ? t('sell.stepper.saving') : ''}
      </p>
      {needsIdentity ? (
        <Alert tone="warning" title={t('sell.identityRequiredTitle')}>
          <p>
            {t('sell.identityRequiredBody')} <Link to="/identity">{t('sell.identityLink')}</Link>
          </p>
        </Alert>
      ) : null}
      {step === 'plate' ? <PlateStep {...wizard} /> : null}
      {step === 'data' ? <DeclaredDataStep {...wizard} /> : null}
      {step === 'equipment' ? <EquipmentStep {...wizard} /> : null}
      {step === 'sale' ? <SaleStep {...wizard} /> : null}
      {step === 'photos' ? <PhotosStep {...wizard} /> : null}
      {step === 'lookup' ? <RegistryLookupStep {...wizard} /> : null}
      {step === 'registry' ? <RegistryStep {...wizard} /> : null}
      {step === 'status' ? <RegistryStatusStep {...wizard} /> : null}
      {step === 'vehicle' ? <VehicleReviewStep {...wizard} /> : null}
      {step === 'submit' ? <SubmitStep {...wizard} /> : null}
    </>
  );
}
