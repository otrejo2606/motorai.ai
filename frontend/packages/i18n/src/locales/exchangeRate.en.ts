// add-tipo-cambio-bccr: daily BCCR exchange rate (portal and backoffice).

import type { exchangeRateEs, exchangeRateErrorsEs } from './exchangeRate.es';
import type { LocaleShape } from './es';

export const exchangeRateErrorsEn: LocaleShape<typeof exchangeRateErrorsEs> = {
  FX_RATE_INVALID:
    'Check the rate: buy and sell between ₡100 and ₡2000, buy not above sell, and a date between a year ago and tomorrow.',
};

export const exchangeRateEn: LocaleShape<typeof exchangeRateEs> = {
  listing: {
    equivalentCrc: '≈ {{amount}} today',
    equivalentUsd: '≈ {{amount}} today',
    less30: '{{amount}} less than 30 days ago because of the exchange rate',
    more30: '{{amount}} more than 30 days ago because of the exchange rate',
    same30: 'the same as 30 days ago',
    sourceBccr: 'BCCR reference exchange rate of {{date}}, {{side}}.',
    sourceManual: 'Reference exchange rate of {{date}}, {{side}} (entered by Motoria).',
    sourceDemo: 'Example exchange rate (demo) of {{date}}: not BCCR data.',
    approximate: 'Approximate amount: the bank or the seller apply their own exchange rate.',
  },
  side: {
    SELL: 'sell',
    BUY: 'buy',
  },
  source: {
    BCCR: 'BCCR',
    MANUAL: 'Manual',
    DEMO: 'Example (demo)',
  },
  bo: {
    nav: 'Exchange rate',
    navHint: 'Daily BCCR rate, loads and manual entry',
    title: 'Exchange rate',
    subtitle:
      'BCCR reference rate (colones per dollar) used by the conversions of the site. It is loaded every day; if the BCCR fails, you can enter it by hand.',
    current: 'Rate in force',
    none: 'No rate has been loaded yet: conversions use the configured fallback value.',
    rateOf: '{{rate}} per dollar ({{side}}) of {{date}}',
    buySell: 'Buy {{buy}} · Sell {{sell}}',
    stale: 'The rate in force is several days old: check the loads.',
    variations: 'Change',
    variation: '{{days}} d: {{change}} ({{percent}})',
    configured: 'BCCR service configured',
    notConfigured:
      'The BCCR service has no e-mail and token (MOTORIA_BCCR_EMAIL and MOTORIA_BCCR_TOKEN): the daily load does not query the BCCR.',
    dailyDisabled: 'The conversions of the site do not use the daily rate (MOTORIA_FX_DAILY_RATE_ENABLED=false).',
    lastRun: 'Last load',
    noRuns: 'No loads yet.',
    loadNow: 'Load now',
    loading: 'Querying the BCCR…',
    runs: 'Recent loads',
    history: 'History (last 90 days)',
    when: 'When',
    trigger: 'Origin',
    outcome: 'Result',
    range: 'Dates',
    days: 'Days',
    detail: 'Detail',
    date: 'Date',
    buy: 'Buy',
    sell: 'Sell',
    sourceLabel: 'Source',
    note: 'Note',
    by: 'By',
    triggers: {
      SCHEDULE: 'Scheduled',
      CATCH_UP: 'Gap filling',
      MANUAL: 'Load now',
    },
    outcomes: {
      OK: 'Loaded',
      UP_TO_DATE: 'Up to date',
      EMPTY: 'No data',
      SKIPPED: 'Not configured',
      FAILED: 'Failed',
    },
    manual: {
      title: 'Enter a manual rate',
      help: 'Only if the BCCR does not answer. Copy the reference rate published by the BCCR; a later BCCR load for the same date replaces it.',
      date: 'Date',
      buy: 'Buy (₡ per dollar)',
      sell: 'Sell (₡ per dollar)',
      note: 'Note (optional)',
      submit: 'Save rate',
      saved: 'Rate saved.',
    },
  },
};
