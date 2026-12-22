import type { BodyType, Drivetrain, VehicleAttributeView, VehicleFeature } from '@motoria/api';
import { es, i18n } from '@motoria/i18n';

/**
 * «Seleccion rapida» del paso de equipamiento (add-caracteristicas-vehiculo, design D13): lo tipico de cada carroceria.
 * Es solo un atajo de interfaz, sin IA: marca sugerencias que el vendedor confirma o quita. Sin carroceria conocida no
 * se ofrece. Las caracteristicas que no aplican al vehiculo (comerciales, electricas) se descartan al aplicar.
 * Nunca sugiere «Extras y accesorios» (design D25): son de posventa y dependen de cada vehiculo, asi que no hay un
 * «tipico» que marcar; por eso la pickup ya no sugiere estribos, tiro ni protector de cajon, y EquipmentStep descarta
 * cualquier accesorio al aplicar.
 */
export const QUICK_PICKS: Partial<Record<BodyType, readonly VehicleFeature[]>> = {
  SEDAN: [
    'AIR_CONDITIONING',
    'POWER_WINDOWS',
    'POWER_MIRRORS',
    'CENTRAL_LOCKING',
    'RADIO',
    'BLUETOOTH',
    'USB_PORTS',
    'FRONT_AIRBAGS',
    'ABS_BRAKES',
    'POWER_STEERING',
    'SPARE_TIRE',
  ],
  HATCHBACK: [
    'AIR_CONDITIONING',
    'POWER_WINDOWS',
    'CENTRAL_LOCKING',
    'RADIO',
    'BLUETOOTH',
    'USB_PORTS',
    'FRONT_AIRBAGS',
    'ABS_BRAKES',
    'POWER_STEERING',
    'SPARE_TIRE',
  ],
  SUV: [
    'AIR_CONDITIONING',
    'POWER_WINDOWS',
    'POWER_MIRRORS',
    'CENTRAL_LOCKING',
    'TOUCHSCREEN',
    'BLUETOOTH',
    'REAR_CAMERA',
    'REAR_PARKING_SENSORS',
    'FRONT_AIRBAGS',
    'SIDE_AIRBAGS',
    'ABS_BRAKES',
    'STABILITY_CONTROL',
    'ALLOY_WHEELS',
    'ROOF_RAILS',
    'POWER_STEERING',
    'SPARE_TIRE',
  ],
  CROSSOVER: [
    'AIR_CONDITIONING',
    'POWER_WINDOWS',
    'POWER_MIRRORS',
    'CENTRAL_LOCKING',
    'TOUCHSCREEN',
    'BLUETOOTH',
    'REAR_CAMERA',
    'FRONT_AIRBAGS',
    'ABS_BRAKES',
    'STABILITY_CONTROL',
    'ALLOY_WHEELS',
    'POWER_STEERING',
  ],
  PICKUP: [
    'AIR_CONDITIONING',
    'POWER_WINDOWS',
    'CENTRAL_LOCKING',
    'RADIO',
    'BLUETOOTH',
    'FRONT_AIRBAGS',
    'ABS_BRAKES',
    'POWER_STEERING',
    'SPARE_TIRE',
  ],
  COUPE: [
    'AIR_CONDITIONING',
    'POWER_WINDOWS',
    'CENTRAL_LOCKING',
    'TOUCHSCREEN',
    'BLUETOOTH',
    'FRONT_AIRBAGS',
    'ABS_BRAKES',
    'ALLOY_WHEELS',
    'SPORT_SUSPENSION',
  ],
  CONVERTIBLE: [
    'AIR_CONDITIONING',
    'POWER_WINDOWS',
    'CENTRAL_LOCKING',
    'TOUCHSCREEN',
    'BLUETOOTH',
    'FRONT_AIRBAGS',
    'ABS_BRAKES',
    'ALLOY_WHEELS',
  ],
  WAGON: [
    'AIR_CONDITIONING',
    'POWER_WINDOWS',
    'CENTRAL_LOCKING',
    'RADIO',
    'BLUETOOTH',
    'FRONT_AIRBAGS',
    'ABS_BRAKES',
    'ROOF_RAILS',
    'POWER_STEERING',
    'SPARE_TIRE',
  ],
  MINIVAN: [
    'AIR_CONDITIONING',
    'POWER_WINDOWS',
    'CENTRAL_LOCKING',
    'TOUCHSCREEN',
    'BLUETOOTH',
    'REAR_CAMERA',
    'FRONT_AIRBAGS',
    'ABS_BRAKES',
    'ISOFIX',
    'POWER_STEERING',
  ],
  VAN: [
    'AIR_CONDITIONING',
    'POWER_WINDOWS',
    'CENTRAL_LOCKING',
    'RADIO',
    'FRONT_AIRBAGS',
    'ABS_BRAKES',
    'POWER_STEERING',
    'SPARE_TIRE',
    'BRANDING_READY',
  ],
  MICROBUS: [
    'AIR_CONDITIONING',
    'RADIO',
    'FRONT_AIRBAGS',
    'ABS_BRAKES',
    'POWER_STEERING',
    'SPARE_TIRE',
    'TACHOGRAPH',
  ],
  TRUCK: [
    'AIR_CONDITIONING',
    'RADIO',
    'ABS_BRAKES',
    'POWER_STEERING',
    'SPARE_TIRE',
    'TACHOGRAPH',
    'CARGO_TARP',
  ],
};

/**
 * Textos del idioma activo para los sinónimos. El inglés se descarga aparte; cuando el portal está en inglés ya está
 * cargado en i18n, y si no, valen los del español.
 */
function keywordSource(language: string): Pick<typeof es, 'featureKeywords' | 'drivetrainKeywords'> {
  if (language.startsWith('en')) {
    const bundle = i18n.getResourceBundle('en', 'translation') as typeof es | undefined;
    if (bundle?.featureKeywords && bundle.drivetrainKeywords) return bundle;
  }
  return es;
}

/** Quita tildes sin expresiones con escapes: descarta los signos diacriticos combinados (U+0300 a U+036F). */
export function foldText(value: string): string {
  return Array.from(value.normalize('NFD'))
    .filter((char) => {
      const code = char.codePointAt(0) ?? 0;
      return code < 0x300 || code > 0x36f;
    })
    .join('')
    .toLowerCase();
}

/**
 * Sinonimos de una caracteristica en el idioma activo (featureKeywords de i18n, add-busqueda-dinamica, design D8):
 * palabras que la gente usa y que no estan en el nombre, como «halogenos» para los faros antiniebla. Se leen del mapa
 * tipado y no con t(), para que un codigo sin sinonimos no devuelva la clave como texto.
 */
export function featureKeywords(language: string, feature: VehicleFeature): string {
  const map: Partial<Record<VehicleFeature, string>> = keywordSource(language).featureKeywords;
  return map[feature] ?? '';
}

/** true si el texto buscado (ya pasado por foldText) aparece en el nombre o en los sinonimos de una traccion. */
export function drivetrainMatches(drivetrain: Drivetrain, folded: string, label: string, language: string): boolean {
  if (folded === '') return false;
  const keywords = keywordSource(language).drivetrainKeywords;
  return foldText(label).includes(folded) || foldText(keywords[drivetrain]).includes(folded);
}

/**
 * true si el texto buscado (ya pasado por foldText) aparece en el nombre, en los sinonimos o en el codigo de la
 * caracteristica. La usan el paso de equipamiento del vendedor y el filtro de equipamiento de la busqueda.
 */
export function featureMatches(feature: VehicleFeature, folded: string, label: string, language: string): boolean {
  if (folded === '') return true;
  return (
    foldText(label).includes(folded) ||
    foldText(featureKeywords(language, feature)).includes(folded) ||
    feature.toLowerCase().includes(folded)
  );
}

/**
 * Carroceria deducida del estilo del registro (atributo STYLE), solo para ofrecer la seleccion rapida cuando el vendedor
 * aun no eligio la carroceria. Nunca se guarda: la carroceria la declara el vendedor.
 */
export function bodyTypeFromRegistry(attributes: readonly VehicleAttributeView[] | undefined): BodyType | null {
  const style = attributes?.find((attribute) => attribute.key === 'STYLE')?.value;
  if (!style) return null;
  const text = foldText(style);
  if (text.includes('pick')) return 'PICKUP';
  if (text.includes('sedan')) return 'SEDAN';
  if (text.includes('hatch')) return 'HATCHBACK';
  if (text.includes('microbus') || text.includes('buseta')) return 'MICROBUS';
  if (text.includes('todo terreno') || text.includes('suv') || text.includes('rural')) return 'SUV';
  if (text.includes('familiar') || text.includes('wagon')) return 'WAGON';
  if (text.includes('coupe')) return 'COUPE';
  if (text.includes('convertible') || text.includes('cabrio')) return 'CONVERTIBLE';
  if (text.includes('minivan')) return 'MINIVAN';
  if (text.includes('camion')) return 'TRUCK';
  if (text.includes('moto')) return 'MOTORCYCLE';
  return null;
}
