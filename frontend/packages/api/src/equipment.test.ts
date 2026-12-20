import { describe, expect, it } from 'vitest';
import {
  RV_FEATURES,
  VEHICLE_FEATURES,
  bodyTypesFor,
  featureApplies,
  featureCategory,
  featureFitsFamily,
  vehicleFamily,
} from './equipment';

// add-casas-rodantes: mismas reglas que ListingCategory, BodyType y VehicleFamilyFeatures del backend.
describe('casas rodantes', () => {
  it('RV es su propia familia', () => {
    expect(vehicleFamily('RV')).toBe('RV');
    expect(vehicleFamily('TRUCK')).toBe('CAR');
    expect(vehicleFamily(null)).toBe('CAR');
  });

  it('ofrece solo carrocerias de casa rodante y los carros no las ven', () => {
    expect(bodyTypesFor('RV')).toEqual(['MOTORHOME', 'CAMPER_VAN', 'CARAVAN', 'OTHER']);
    expect(bodyTypesFor('CAR')).not.toContain('MOTORHOME');
    expect(bodyTypesFor('CAR')).toContain('VAN');
  });

  it('el habitaculo solo aplica a casas rodantes', () => {
    const living = VEHICLE_FEATURES.filter((feature) => featureCategory(feature) === 'LIVING');
    expect(living).toContain('KITCHENETTE');
    for (const feature of living) {
      expect(featureFitsFamily(feature, 'RV')).toBe(true);
      expect(featureFitsFamily(feature, 'CAR')).toBe(false);
      expect(featureFitsFamily(feature, 'MOTORCYCLE')).toBe(false);
      expect(featureFitsFamily(feature, 'ATV')).toBe(false);
    }
  });

  it('una casa rodante no lleva equipamiento propio de carro, moto ni comercial', () => {
    const context = { commercial: false, electric: false, cargoBodyType: null, family: 'RV' as const };
    expect(featureApplies('SOLAR_PANELS', context)).toBe(true);
    expect(featureApplies('SIDE_AWNING', context)).toBe(true);
    expect(featureApplies('PANORAMIC_ROOF', context)).toBe(false);
    expect(featureApplies('TOP_CASE', context)).toBe(false);
    expect(featureApplies('TACHOGRAPH', context)).toBe(false);
    expect(RV_FEATURES.every((feature) => VEHICLE_FEATURES.includes(feature))).toBe(true);
  });
});
