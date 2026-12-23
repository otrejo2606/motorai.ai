// add-ubicacion-cercania: «Cerca de», diálogo de ubicación, distancia, búsqueda y privacidad. Trato de «usted».

export const locationEs = {
  buttonPrefix: 'Cerca de',
  buttonEmpty: 'Ingrese su ubicación',
  buttonAria: 'Cambiar su ubicación (ahora: {{place}})',
  dialogTitle: 'Su ubicación',
  intro: 'Con su ubicación le mostramos primero los carros más cercanos y la distancia aproximada a cada uno.',
  current: 'Ubicación actual: {{place}}',
  change: 'Cambiar ubicación',
  useCurrent: 'Usar mi ubicación actual',
  useCurrentExplain:
    'Su navegador le pedirá permiso. La ubicación la obtiene el navegador (por GPS, Wi‑Fi o la red) y la usamos una sola vez para encontrar su cantón más cercano; luego la descartamos. No guardamos sus coordenadas ni seguimos su ubicación en segundo plano.',
  locating: 'Buscando su ubicación…',
  errors: {
    DENIED: 'No se dio permiso para usar su ubicación. Puede elegir su cantón a mano aquí abajo.',
    UNSUPPORTED: 'Este navegador no permite obtener la ubicación. Elija su cantón a mano aquí abajo.',
    UNAVAILABLE: 'No pudimos obtener su ubicación en este momento. Inténtelo de nuevo o elija su cantón a mano.',
    TIMEOUT: 'Obtener su ubicación tardó demasiado. Inténtelo de nuevo o elija su cantón a mano.',
    LOOKUP: 'No pudimos encontrar su cantón. Elíjalo a mano aquí abajo.',
  },
  manualTitle: 'O elija su cantón',
  province: 'Provincia',
  canton: 'Cantón',
  cantonPlaceholder: 'Seleccione el cantón',
  district: 'Distrito (opcional)',
  anyDistrict: 'Todo el cantón',
  save: 'Guardar ubicación',
  clear: 'Borrar mi ubicación',
  savedLocally: 'Se guarda solo en este navegador.',
  savedAccount: 'Se guarda en este navegador y en su cuenta (solo el cantón y el distrito).',
  privacyLink: 'Cómo usamos su ubicación',
  distance: 'a ~{{km}} km',
  distanceFromYou: 'a ~{{km}} km de usted',
  distanceFromYouUnder1: 'a menos de 1 km de usted',
  distanceUnder1: 'a menos de 1 km',
  nearbyTitle: 'Carros cerca de usted',
  nearbySubtitle: 'A menos de {{km}} km de {{place}}, los más cercanos primero.',
  nearbySeeAll: 'Ver todos los cercanos',
  radiusLabel: 'Distancia',
  radiusAny: 'Cualquier distancia',
  radiusOption: 'A menos de {{km}} km',
  setForNearby: 'Indique su ubicación para ver los más cercanos',
  setForNearbyShort: 'Ver los más cercanos',
  cantonMissingNotice:
    'Este anuncio todavía no indica el cantón. Elíjalo para que los compradores cercanos lo encuentren y vean a qué distancia está.',
  sellHint:
    'El cantón ayuda a que compradores cercanos encuentren su carro. Solo mostramos el cantón y una distancia aproximada, nunca su dirección.',
  privacy: {
    title: 'Su ubicación en Motoria',
    intro: 'Para qué usamos su ubicación, qué guardamos y cómo borrarla.',
    yours: 'Su ubicación guardada',
    none: 'No tiene una ubicación guardada.',
    cleared: 'Borramos su ubicación de este navegador y de su cuenta.',
    points: {
      use: 'Usamos su ubicación solo para ordenar los anuncios por cercanía, filtrar por distancia y mostrar la distancia aproximada a cada carro, taller aliado o tienda.',
      browser:
        'Si elige «Usar mi ubicación actual», su navegador le pide permiso y obtiene la posición por GPS, Wi‑Fi o la red. La redondeamos a cerca de 1 km, buscamos el cantón más cercano y la descartamos. No usamos servicios que adivinan su ubicación por la dirección IP.',
      stored:
        'Guardamos solo el cantón y, si lo elige, el distrito: en este navegador y, si inició sesión, en su cuenta. Nunca sus coordenadas ni su dirección.',
      listings:
        'En los anuncios mostramos el cantón que eligió el vendedor y calculamos la distancia desde un punto de referencia de ese cantón o distrito, no desde la ubicación del vendedor.',
      noTracking: 'No seguimos su ubicación en segundo plano ni la compartimos con vendedores u otras empresas.',
      delete: 'Puede cambiarla o borrarla cuando quiera desde «Cerca de» en el encabezado o desde esta página.',
    },
  },
};
