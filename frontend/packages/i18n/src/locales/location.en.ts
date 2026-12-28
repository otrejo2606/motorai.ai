import type { LocaleShape } from './es';
import type { locationEs } from './location.es';

// add-ubicacion-cercania (English).

export const locationEn: LocaleShape<typeof locationEs> = {
  buttonPrefix: 'Near',
  buttonEmpty: 'Enter your location',
  buttonAria: 'Change your location (now: {{place}})',
  dialogTitle: 'Your location',
  intro: 'With your location we show the nearest cars first and the approximate distance to each one.',
  current: 'Current location: {{place}}',
  change: 'Change location',
  useCurrent: 'Use my current location',
  useCurrentExplain:
    'Your browser will ask for permission. The browser gets the location (via GPS, Wi‑Fi or the network) and we use it once to find your nearest canton; then we discard it. We do not store your coordinates or track your location in the background.',
  locating: 'Finding your location…',
  errors: {
    DENIED: 'Permission to use your location was not given. You can choose your canton manually below.',
    UNSUPPORTED: 'This browser cannot provide your location. Choose your canton manually below.',
    UNAVAILABLE: 'We could not get your location right now. Try again or choose your canton manually.',
    TIMEOUT: 'Getting your location took too long. Try again or choose your canton manually.',
    LOOKUP: 'We could not find your canton. Choose it manually below.',
  },
  manualTitle: 'Or choose your canton',
  province: 'Province',
  canton: 'Canton',
  cantonPlaceholder: 'Select the canton',
  district: 'District (optional)',
  anyDistrict: 'Whole canton',
  save: 'Save location',
  clear: 'Delete my location',
  savedLocally: 'It is saved only in this browser.',
  savedAccount: 'It is saved in this browser and in your account (only the canton and district).',
  accountSaveFailed: 'We saved your location in this browser, but could not save it to your account.',
  accountDeleteFailed: 'We deleted your location from this browser, but could not delete it from your account.',
  retryAccount: 'Retry',
  closeAnyway: 'Close',
  privacyLink: 'How we use your location',
  distance: '~{{km}} km away',
  distanceFromYou: '~{{km}} km from you',
  distanceFromYouUnder1: 'less than 1 km from you',
  distanceUnder1: 'less than 1 km away',
  nearbyTitle: 'Cars near you',
  nearbySubtitle: 'Within {{km}} km of {{place}}, nearest first.',
  nearbySeeAll: 'See all nearby',
  radiusLabel: 'Distance',
  radiusAny: 'Any distance',
  radiusOption: 'Within {{km}} km',
  setForNearby: 'Enter your location to see the nearest',
  setForNearbyShort: 'See the nearest',
  cantonMissingNotice:
    'This listing does not say its canton yet. Choose it so nearby buyers find it and see how far away it is.',
  sellHint:
    'The canton helps nearby buyers find your car. We only show the canton and an approximate distance, never your address.',
  privacy: {
    title: 'Your location on Motoria',
    intro: 'What we use your location for, what we store and how to delete it.',
    yours: 'Your saved location',
    none: 'You have no saved location.',
    cleared: 'We deleted your location from this browser and from your account.',
    clearing: 'Deleting your location…',
    clearedLocal: 'We deleted your location from this browser.',
    clearedBrowserOnly: 'We deleted your location from this browser, but could not delete it from your account. It stays saved in your account until the deletion completes.',
    retryDelete: 'Retry deleting it from my account',
    saveFailed: 'Your location is saved in this browser, but we could not save it to your account. Other devices may show a different one or none.',
    retrySave: 'Retry saving it to my account',
    points: {
      use: 'We only use your location to sort listings by distance, filter by distance and show the approximate distance to each car, partner workshop or store.',
      browser:
        'If you choose «Use my current location», your browser asks for permission and gets the position via GPS, Wi‑Fi or the network. We round it to about 1 km, find the nearest canton and discard it. We do not use services that guess your location from your IP address.',
      stored:
        'We only store the canton and, if you choose it, the district: in this browser and, if you are signed in, in your account. Never your coordinates or your address.',
      listings:
        'Listings show the canton chosen by the seller, and distances are measured from a reference point of that canton or district, not from the seller’s location.',
      noTracking: 'We do not track your location in the background or share it with sellers or other companies.',
      delete: 'You can change or delete it at any time from «Near» in the header or from this page.',
    },
  },
};
