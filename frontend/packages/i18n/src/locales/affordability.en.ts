import type { LocaleShape } from './es';
import type { affordabilityEs } from './affordability.es';

// add-que-carro-me-alcanza (English).

export const affordabilityEn: LocaleShape<typeof affordabilityEs> = {
  title: 'Which car can I afford?',
  subtitle: 'With the payment, down payment and term from the comparison above, these are the listed cars within reach.',
  anchor: 'No car in mind yet? See which car you can afford',
  updating: 'Calculating…',
  form: {
    monthlyPayment: 'Another monthly payment (optional)',
    monthlyPaymentInput: 'Monthly payment in {{currency}}',
    suggested: 'We use the payment of the best offer above: {{amount}} a month.',
    fromComparator: 'Down payment of {{down}} and a {{count}}-month term, from the comparison above.',
  },
  profile: {
    using: 'Based on your financial profile you can pay up to {{amount}} a month.',
    typeOther: 'Type another payment',
    useProfile: 'Use my financial profile',
    noProfile: 'Complete your financial profile and we will use your payment capacity.',
    complete: 'Complete my profile',
    signedOut: 'Sign in and, with your financial profile, we will use your payment capacity.',
    signIn: 'Sign in',
  },
  result: {
    upTo: 'You can afford cars up to {{amount}}',
    detail: 'Down payment of {{down}} plus a loan of {{loan}} over {{count}} months: {{payment}} a month.',
    product: 'With {{product}} from {{bank}} at {{rate}} a year, the initial rate the comparison uses.',
    none: 'With these values no bank finances a car. Try a larger down payment, another payment or another term.',
    needPayment: 'Type a car price above, or here the monthly payment you can afford.',
  },
  cars: {
    title: 'Listed cars within your budget, from the cheapest up to your limit',
    payment: 'Estimated payment: {{amount}} a month',
    covered: 'The down payment covers the price',
    fromYear: 'Only {{year}} models or newer: the vehicle age that bank finances over {{count}} months.',
    seeAll: 'See all',
    empty: 'There are no listed cars up to that price yet.',
  },
  disclaimer:
    'Estimate with the conditions banks publish on Motoria: it is not an offer and does not check your credit history. The age of the vehicle, the insurance and the bank exchange rate may change the result.',
  searchChip: 'Within my budget',
  searchChipActive: 'Within my budget · up to {{amount}}',
};
