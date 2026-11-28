import { z } from 'zod';
import {
  NOTARY_ID_TYPES,
  POLICY_CURRENCIES,
  PROVINCES,
  SERVICE_MODALITIES,
  WEEK_DAYS,
  type NotaryApplication,
  type NotaryApplicationRequest,
  type NotaryIdType,
  type Province,
  type ServiceModality,
  type WeekDay,
} from '@motoria/api';

// Formulario de inscripcion del notario (add-inscripcion-notarios). Los formatos se revisan aqui para avisar pronto;
// el servidor vuelve a validar todo y responde con codigos NOTARY_*. Un borrador puede estar incompleto: ningun campo
// es obligatorio para guardar, solo para enviar.

const CEDULA = /^[1-9][0-9]{8}$/;
const DIMEX = /^[0-9]{11,12}$/;
const BAR_CARD = /^[0-9]{1,6}$/;
const DNN_CODE = /^[A-Za-z0-9][A-Za-z0-9-]{0,19}$/;
const PHONE = /^[+]?[0-9 ()-]{8,25}$/;
const EMAIL = /^[^@ ]+@[^@ ]+[.][^@ ]+$/;
const POLICY_NUMBER = /^[A-Za-z0-9][A-Za-z0-9 /.-]{0,59}$/;
const TIME = /^([01][0-9]|2[0-3]):[0-5][0-9]$/;
const AMOUNT = /^[0-9]{1,13}([.,][0-9]{1,2})?$/;

/** Solo letras y digitos, como el backend (IdNumberHasher.normalize). */
export function normalizeIdNumber(value: string): string {
  return value.replace(/[^0-9A-Za-z]/g, '').toUpperCase();
}

function optional(pattern: RegExp, message: string) {
  return z
    .string()
    .trim()
    .refine((value) => value === '' || pattern.test(value), message);
}

function phone(message: string) {
  return optional(PHONE, message).refine((value) => {
    if (value === '') return true;
    const digits = value.replace(/[^0-9]/g, '').length;
    return digits >= 8 && digits <= 15;
  }, message);
}

const slotSchema = z
  .object({
    day: z.enum(WEEK_DAYS),
    opensAt: z.string().regex(TIME, 'notary.validation.time'),
    closesAt: z.string().regex(TIME, 'notary.validation.time'),
  })
  .refine((slot) => slot.opensAt < slot.closesAt, { message: 'notary.validation.slot', path: ['closesAt'] });

export const notarySchema = z
  .object({
    fullName: z.string().trim().max(200, 'validation.tooLong'),
    idType: z.union([z.literal(''), z.enum(NOTARY_ID_TYPES)]),
    idNumber: z.string().trim().max(20, 'validation.tooLong'),
    professionalEmail: optional(EMAIL, 'notary.validation.email'),
    professionalPhone: phone('notary.validation.phone'),
    barCardNumber: optional(BAR_CARD, 'notary.validation.barCard'),
    barAdmissionDate: z.string(),
    barStandingDeclared: z.boolean(),
    barStandingCertificateDate: z.string(),
    barStandingValidUntil: z.string(),
    dnnNotaryCode: optional(DNN_CODE, 'notary.validation.dnnCode'),
    dnnEnabledSince: z.string(),
    dnnCertificateExpiresOn: z.string(),
    dnnNoSuspensionDeclared: z.boolean(),
    digitalSignature: z.boolean(),
    digitalSignatureExpiresOn: z.string(),
    officeName: z.string().trim().max(150, 'validation.tooLong'),
    officeProvince: z.union([z.literal(''), z.enum(PROVINCES)]),
    officeCanton: z.string().trim().max(80, 'validation.tooLong'),
    officeDistrict: z.string().trim().max(80, 'validation.tooLong'),
    officeAddress: z.string().trim().max(500, 'validation.tooLong'),
    officePhone: phone('notary.validation.phone'),
    officeHours: z.array(slotSchema).max(21),
    serviceModalities: z.array(z.enum(SERVICE_MODALITIES)),
    offersDigitalDeed: z.boolean(),
    coverageProvinces: z.array(z.enum(PROVINCES)),
    policyInsurer: z.string().trim().max(120, 'validation.tooLong'),
    policyNumber: optional(POLICY_NUMBER, 'notary.validation.policyNumber'),
    policyAmount: optional(AMOUNT, 'notary.validation.amount').refine(
      (value) => value === '' || Number(value.replace(',', '.')) > 0,
      'notary.validation.amount',
    ),
    policyCurrency: z.union([z.literal(''), z.enum(POLICY_CURRENCIES)]),
    policyValidFrom: z.string(),
    policyValidUntil: z.string(),
    dataConsent: z.boolean(),
    termsAccepted: z.boolean(),
  })
  .superRefine((values, context) => {
    const number = normalizeIdNumber(values.idNumber);
    if (number !== '') {
      if (values.idType === '') {
        context.addIssue({ code: z.ZodIssueCode.custom, path: ['idType'], message: 'notary.validation.idTypeRequired' });
      } else if (values.idType === 'NATIONAL_ID' && !CEDULA.test(number)) {
        context.addIssue({ code: z.ZodIssueCode.custom, path: ['idNumber'], message: 'notary.validation.cedula' });
      } else if (values.idType === 'RESIDENT_ID' && !DIMEX.test(number)) {
        context.addIssue({ code: z.ZodIssueCode.custom, path: ['idNumber'], message: 'notary.validation.dimex' });
      }
    }
    if (values.offersDigitalDeed && !values.digitalSignature) {
      context.addIssue({
        code: z.ZodIssueCode.custom,
        path: ['offersDigitalDeed'],
        message: 'notary.validation.deedNeedsSignature',
      });
    }
    if (values.dnnEnabledSince && values.dnnCertificateExpiresOn && values.dnnCertificateExpiresOn <= values.dnnEnabledSince) {
      context.addIssue({ code: z.ZodIssueCode.custom, path: ['dnnCertificateExpiresOn'], message: 'notary.validation.afterEnabled' });
    }
    if (
      values.barStandingCertificateDate &&
      values.barStandingValidUntil &&
      values.barStandingValidUntil < values.barStandingCertificateDate
    ) {
      context.addIssue({ code: z.ZodIssueCode.custom, path: ['barStandingValidUntil'], message: 'notary.validation.afterCertificate' });
    }
    if (values.policyValidFrom && values.policyValidUntil && values.policyValidUntil <= values.policyValidFrom) {
      context.addIssue({ code: z.ZodIssueCode.custom, path: ['policyValidUntil'], message: 'notary.validation.afterStart' });
    }
  });

export type NotaryFormValues = z.infer<typeof notarySchema>;

export const EMPTY_SLOT: { day: WeekDay; opensAt: string; closesAt: string } = {
  day: 'MONDAY',
  opensAt: '08:00',
  closesAt: '17:00',
};

export function emptyValues(): NotaryFormValues {
  return {
    fullName: '',
    idType: '',
    idNumber: '',
    professionalEmail: '',
    professionalPhone: '',
    barCardNumber: '',
    barAdmissionDate: '',
    barStandingDeclared: false,
    barStandingCertificateDate: '',
    barStandingValidUntil: '',
    dnnNotaryCode: '',
    dnnEnabledSince: '',
    dnnCertificateExpiresOn: '',
    dnnNoSuspensionDeclared: false,
    digitalSignature: false,
    digitalSignatureExpiresOn: '',
    officeName: '',
    officeProvince: '',
    officeCanton: '',
    officeDistrict: '',
    officeAddress: '',
    officePhone: '',
    officeHours: [EMPTY_SLOT],
    serviceModalities: [],
    offersDigitalDeed: false,
    coverageProvinces: [],
    policyInsurer: '',
    policyNumber: '',
    policyAmount: '',
    policyCurrency: '',
    policyValidFrom: '',
    policyValidUntil: '',
    dataConsent: false,
    termsAccepted: false,
  };
}

/** Valores del formulario desde la solicitud guardada; la cedula nunca vuelve en claro (solo sus 4 ultimos digitos). */
export function valuesFrom(application: NotaryApplication): NotaryFormValues {
  const consentCurrent =
    application.dataConsentVersion !== null && application.dataConsentVersion === application.currentDataConsentVersion;
  const termsCurrent =
    application.termsVersion !== null && application.termsVersion === application.currentTermsVersion;
  return {
    fullName: application.fullName ?? '',
    idType: application.idType ?? '',
    idNumber: '',
    professionalEmail: application.professionalEmail ?? '',
    professionalPhone: application.professionalPhone ?? '',
    barCardNumber: application.barCardNumber ?? '',
    barAdmissionDate: application.barAdmissionDate ?? '',
    barStandingDeclared: application.barStandingDeclared,
    barStandingCertificateDate: application.barStandingCertificateDate ?? '',
    barStandingValidUntil: application.barStandingValidUntil ?? '',
    dnnNotaryCode: application.dnnNotaryCode ?? '',
    dnnEnabledSince: application.dnnEnabledSince ?? '',
    dnnCertificateExpiresOn: application.dnnCertificateExpiresOn ?? '',
    dnnNoSuspensionDeclared: application.dnnNoSuspensionDeclared,
    digitalSignature: application.digitalSignature,
    digitalSignatureExpiresOn: application.digitalSignatureExpiresOn ?? '',
    officeName: application.officeName ?? '',
    officeProvince: application.officeProvince ?? '',
    officeCanton: application.officeCanton ?? '',
    officeDistrict: application.officeDistrict ?? '',
    officeAddress: application.officeAddress ?? '',
    officePhone: application.officePhone ?? '',
    officeHours: application.officeHours.length > 0 ? application.officeHours : [EMPTY_SLOT],
    serviceModalities: application.serviceModalities,
    offersDigitalDeed: application.offersDigitalDeed,
    coverageProvinces: application.coverageProvinces,
    policyInsurer: application.policyInsurer ?? '',
    policyNumber: application.policyNumber ?? '',
    policyAmount: application.policyAmount !== null ? String(application.policyAmount) : '',
    policyCurrency: application.policyCurrency ?? '',
    policyValidFrom: application.policyValidFrom ?? '',
    policyValidUntil: application.policyValidUntil ?? '',
    dataConsent: consentCurrent,
    termsAccepted: termsCurrent,
  };
}

function text(value: string): string | null {
  const trimmed = value.trim();
  return trimmed === '' ? null : trimmed;
}

function date(value: string): string | null {
  return value === '' ? null : value;
}

/** Cuerpo del PUT. Una cedula vacia conserva la guardada. */
export function toRequest(values: NotaryFormValues): NotaryApplicationRequest {
  const idNumber = normalizeIdNumber(values.idNumber);
  const amount = values.policyAmount.trim();
  return {
    fullName: text(values.fullName),
    idType: values.idType === '' ? null : (values.idType as NotaryIdType),
    idNumber: idNumber === '' ? null : idNumber,
    professionalEmail: text(values.professionalEmail),
    professionalPhone: text(values.professionalPhone),
    barCardNumber: text(values.barCardNumber),
    barAdmissionDate: date(values.barAdmissionDate),
    barStandingDeclared: values.barStandingDeclared,
    barStandingCertificateDate: date(values.barStandingCertificateDate),
    barStandingValidUntil: date(values.barStandingValidUntil),
    dnnNotaryCode: text(values.dnnNotaryCode)?.toUpperCase() ?? null,
    dnnEnabledSince: date(values.dnnEnabledSince),
    dnnCertificateExpiresOn: date(values.dnnCertificateExpiresOn),
    dnnNoSuspensionDeclared: values.dnnNoSuspensionDeclared,
    digitalSignature: values.digitalSignature,
    digitalSignatureExpiresOn: values.digitalSignature ? date(values.digitalSignatureExpiresOn) : null,
    officeName: text(values.officeName),
    officeProvince: values.officeProvince === '' ? null : (values.officeProvince as Province),
    officeCanton: text(values.officeCanton),
    officeDistrict: text(values.officeDistrict),
    officeAddress: text(values.officeAddress),
    officePhone: text(values.officePhone),
    officeHours: values.officeHours,
    serviceModalities: values.serviceModalities as ServiceModality[],
    offersDigitalDeed: values.digitalSignature && values.offersDigitalDeed,
    coverageProvinces: values.coverageProvinces as Province[],
    policyInsurer: text(values.policyInsurer),
    policyNumber: text(values.policyNumber),
    policyAmount: amount === '' ? null : Number(amount.replace(',', '.')),
    policyCurrency: values.policyCurrency === '' ? null : values.policyCurrency,
    policyValidFrom: date(values.policyValidFrom),
    policyValidUntil: date(values.policyValidUntil),
    // El formulario solo otorga consentimientos: retirarlos se hace con advertencia en el panel de consentimientos
    // (design D13). undefined no se envia y el backend conserva lo guardado.
    dataConsent: values.dataConsent ? true : undefined,
    termsAccepted: values.termsAccepted ? true : undefined,
  };
}
