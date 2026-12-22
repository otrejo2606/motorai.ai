/** Legal pages of the portal (/privacidad and /terminos). DRAFTS pending legal review: see legal.es.ts. */
export const legalEn = {
  draftTitle: 'Draft pending legal review',
  draftBody:
    'This text is a working draft: it describes how Motoria works today and has not yet been reviewed by a lawyer. It may change before its final version.',
  updated: 'Working version of {{date}}',
  seeAlso: 'See also:',
  contactTitle: 'How to contact us',
  contactEmail: 'For any question or request about your data, write to',
  contactGeneric: 'For any question or request about your data, write to us through the Motoria support channels from the email of your account.',
  links: {
    privacy: 'Privacy policy',
    terms: 'Terms and conditions',
    consents: 'Your consents',
    deletion: 'Delete my data',
  },
  privacy: {
    title: 'Privacy policy',
    intro: 'Which personal data Motoria processes, what it is used for, who it is shared with and how to exercise your rights.',
    sections: [
      {
        title: 'Who processes your data',
        body: [
          'Motoria runs this portal to buy, sell and verify vehicles in Costa Rica and is responsible for the processing of the personal data you provide here.',
        ],
      },
      {
        title: 'What data we collect',
        body: [
          'Account data: first name, last name, email and password (the password is stored encrypted by the sign-in service; Motoria does not see it). If you sign in with Google or Facebook we only receive your name and email.',
          'Identity data, when you ask to verify it in order to publish or for paperwork: identification number and type and the documents or images you upload for that verification.',
          'Contact data you choose to give: phone or WhatsApp number.',
          'Vehicle data: plate, serial number (VIN), declared mileage, features, price, description, photos and, if you provide it, the technical inspection card.',
          'Location: the canton or district you choose for your listing or to see nearby cars. If you use "near me", the browser sends an approximate point (rounded to about one kilometre) that is not kept as a movement history.',
          'Location inside photos: only used if you gave that consent, to validate the inspection. It is never published.',
          'Activity in the portal: saved listings, saved searches, questions and answers, appointments, credit applications, orders and payments (amount, date and status of the charge).',
          'Technical data needed to run and protect the service: date and time of access, IP address and audit records of sensitive actions.',
        ],
      },
      {
        title: 'Registry and third-party lookups',
        body: [
          'With the plate of the vehicle Motoria looks up registry information about the vehicle (for example, liens and annotations) to show in the listing and in the Motoria Report what that source states and on what date it was checked.',
          'With the VIN we query public manufacturer sources (VIN decoding and recall campaigns) that contain no personal data.',
          'The Motoria Report shows what each source states. A source reporting nothing does not mean nothing happened.',
        ],
      },
      {
        title: 'What we use your data for',
        body: [
          'To run your account, publish your listings, coordinate appointments between buyer and seller, process payments and handle your requests.',
          'To verify identity, ownership and vehicle condition, and to prevent fraud and misleading listings.',
          'To analyse vehicle photos with artificial intelligence tools (angles, visible damage, reading the odometer or documents). A Motoria analyst may review the result.',
          'To send you service notices. Promotions and optional notices are only sent if you authorise them.',
        ],
      },
      {
        title: 'What is published and what is not',
        body: [
          'A published listing shows the vehicle data, its photos, the price, the canton and whether the seller is a private person or a dealer.',
          'Your email, identification number, exact address and the full VIN are not published. Contact between buyer and seller happens through the means the portal offers.',
        ],
      },
      {
        title: 'Who we share data with',
        body: [
          'With financial institutions, insurance brokers, workshops, notaries or other partners, only when you request that service and grant the matching consent under "Your consents".',
          'With providers of technical services (hosting, sign-in, payment processing, messaging and image analysis), who process data on behalf of Motoria.',
          'With authorities, when a rule or an order from a competent authority requires it.',
          'Motoria does not sell your personal data.',
        ],
      },
      {
        title: 'How long we keep it',
        body: [
          'While your account is active and for as long as needed for the purposes described. Records the law requires us to keep (for example, payments and transfers) are kept only for the legal period.',
        ],
      },
      {
        title: 'Your rights (Law 8968)',
        body: [
          'Under Costa Rican Law 8968 on the protection of individuals regarding the processing of their personal data, you may request access to your data, its rectification when inaccurate and its deletion, and you may revoke at any time the consents you have given.',
          'You can withdraw your consents under "Your consents", delete your saved location and the cars in My Garage from your account, and request the deletion of your account under "Delete my data". Before handling a request we will confirm it is yours.',
        ],
      },
      {
        title: 'Changes to this policy',
        body: ['If this policy changes in an important way, we will let you know in the portal before the change applies.'],
      },
    ],
  },
  terms: {
    title: 'Terms and conditions',
    intro: 'The rules for using Motoria as a buyer, seller, dealer or partner.',
    sections: [
      {
        title: 'What Motoria is',
        body: [
          'Motoria is an online marketplace where private sellers and dealers publish vehicles and where buyers can review the evidence available for each one. Motoria does not own the vehicles listed and is not a party to the sale: the contract is between buyer and seller.',
        ],
      },
      {
        title: 'Your account',
        body: [
          'To publish, book appointments or request services you need an account with truthful data. You are responsible for keeping your password private and for what is done from your account.',
          'To publish a listing Motoria will ask you to verify your identity.',
        ],
      },
      {
        title: 'Rules for publishing',
        body: [
          'The seller states that they have the right to sell the vehicle and that the data they publish (mileage, condition, price, photos) is true and current.',
          'Motoria may ask for additional photos or documents, return a listing for correction, pause it or remove it when the information is inconsistent or misleading.',
          'If the declared mileage does not match the technical inspection card or the vehicle history in Motoria, the listing does not receive the trust seal until the difference is clarified.',
        ],
      },
      {
        title: 'What the verifications mean',
        body: [
          'The "What is verified" block, the Motoria Report and the trust seal show what Motoria was able to check in the sources consulted, with the date of each check. They are not a warranty about the mechanical condition of the vehicle or about facts those sources do not record.',
          'Motoria does not state that a vehicle has never had an accident. We always recommend inspecting the vehicle in person and with a mechanic you trust before buying.',
        ],
      },
      {
        title: 'Reference prices',
        body: [
          'The "fair price", the price comparison and the price guide are reference estimates calculated by Motoria from asking prices in listings; they are not sale prices or an appraisal, and they bind neither buyer nor seller.',
        ],
      },
      {
        title: 'Appointments and contact',
        body: [
          'Contact between buyer and seller happens through the portal. We recommend meeting in safe places and not handing over money before inspecting the vehicle and its documents.',
        ],
      },
      {
        title: 'Partner services',
        body: [
          'Financing, insurance, warranties, workshop services, notarial paperwork and accessory sales are provided by third-party partners under their own conditions. Motoria facilitates the request; approval and delivery depend on each partner.',
        ],
      },
      {
        title: 'Payments',
        body: [
          'Some Motoria services have a cost. The price is shown before paying. Refunds follow the conditions shown for each service.',
        ],
      },
      {
        title: 'Misuse',
        body: [
          'It is not allowed to list vehicles that do not exist, use another person\'s data, tamper with mileage or documents, or use the portal to contact other people for purposes unrelated to the sale. Motoria may suspend accounts that break these rules.',
        ],
      },
      {
        title: 'Personal data',
        body: ['The processing of your personal data is described in the Privacy policy.'],
      },
      {
        title: 'Changes and governing law',
        body: [
          'Motoria may update these terms; the version in force is the one published on this page. These terms are governed by the laws of the Republic of Costa Rica.',
        ],
      },
    ],
  },
};
