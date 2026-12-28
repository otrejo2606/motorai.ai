// @vitest-environment jsdom
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { initI18n } from '@motoria/i18n';
import { inviteTokenFromHash, isExternalCase, normalizeExternalPlate, type CaseDetail, type CaseSummary, type ExternalCaseCreated, type InvitePreview } from '@motoria/api';
import { notaryCaseErrorsEs, notaryCaseEs } from '../../../../../packages/i18n/src/locales/notaryCase.es';
import {
  OTHER,
  emptyExternalCase,
  externalCaseRequest,
  forgetInviteToken,
  isIdNumber,
  rememberInviteToken,
  storedInviteToken,
  validateExternalCase,
  whatsAppShareUrl,
  type ExternalCaseDraft,
} from './externalCaseLogic';

const TOKEN = 'tok_0123456789-abcdefghijklmnopqrstuvwxyzABCD';

const openCase = vi.fn();
const acceptInvite = vi.fn();
const signIn = vi.fn();
const signUp = vi.fn();
const resendInvite = vi.fn();
const cancelCase = vi.fn();
let notaryDetail: CaseDetail | undefined;
let created: ExternalCaseCreated | undefined;
let cases: CaseSummary[] = [];
let auth = { isAuthenticated: true, isLoading: false, activeNavigator: undefined as string | undefined };
let preview: { data?: InvitePreview; isLoading: boolean; error: unknown } = { data: undefined, isLoading: false, error: null };
const previewCalls: Array<{ token: string; enabled: boolean }> = [];

vi.mock('react-oidc-context', () => ({ useAuth: () => auth }));

vi.mock('@motoria/ui', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@motoria/ui')>()),
  useSignIn: () => signIn,
  useSignUp: () => signUp,
}));

vi.mock('@motoria/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@motoria/api')>();
  return {
    ...actual,
    useCatalogMakes: () => ({ data: [{ code: 'toyota', name: 'Toyota' }], error: null }),
    useCatalogModels: (make: string | undefined) => ({ data: make === 'toyota' ? [{ code: 'corolla', name: 'Corolla' }] : [], error: null }),
    useOpenExternalCase: () => ({ mutate: openCase, data: created, isPending: false, error: null }),
    useNotaryCases: () => ({ data: cases, isLoading: false, error: null }),
    useInvitePreview: (token: string, enabled: boolean) => {
      previewCalls.push({ token, enabled });
      return enabled ? preview : { data: undefined, isLoading: false, error: null };
    },
    useAcceptInvite: () => ({ mutate: acceptInvite, isPending: false, error: null }),
    useNotaryCase: () => ({ data: notaryDetail, isLoading: false, error: null }),
    useNotaryCaseEvents: () => ({ data: [], isLoading: false, error: null }),
    useNotaryCaseLinks: () => ({ draftPdf: vi.fn(), document: vi.fn() }),
    useNotaryDraftDiff: () => ({ data: undefined }),
    useDeedTemplates: () => ({ data: [], isLoading: false, error: null }),
    useUploadWithProgress: () => ({ mutation: { mutate: vi.fn(), isPending: false, error: null }, progress: null }),
    useNotaryCaseAction: () =>
      new Proxy(
        {},
        {
          get: (_target, name) => ({
            mutate: name === 'resendInvite' ? resendInvite : name === 'cancel' ? cancelCase : vi.fn(),
            reset: vi.fn(),
            isPending: false,
            error: null,
          }),
        },
      ),
  };
});

const { ExternalCasePage } = await import('./ExternalCasePage');
const { NotaryCasesPage } = await import('./NotaryCasesPage');
const { TransferInvitePage } = await import('./TransferInvitePage');
const { NotaryCasePage } = await import('./NotaryCasePage');

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

beforeEach(() => {
  created = undefined;
  cases = [];
  auth = { isAuthenticated: true, isLoading: false, activeNavigator: undefined };
  preview = { data: undefined, isLoading: false, error: null };
  previewCalls.length = 0;
  sessionStorage.clear();
  window.history.replaceState(null, '', '/');
});

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

function valid(): ExternalCaseDraft {
  return {
    ...emptyExternalCase(),
    plate: 'dem-471',
    make: 'toyota',
    model: 'corolla',
    year: '2018',
    price: '9.800.000',
    seller: { fullName: 'Persona Vendedora', idType: 'NATIONAL_ID', idNumber: '1-0234-0567', email: 'vende@ejemplo.test', phone: '+506 8888 1111' },
    buyer: { fullName: 'Persona Compradora', idType: 'PASSPORT', idNumber: 'ab123456', email: 'compra@ejemplo.test', phone: '' },
    partiesAuthorized: true,
  };
}

describe('reglas del trámite externo', () => {
  it('acepta un formulario completo y arma la petición normalizada', () => {
    expect(validateExternalCase(valid(), 2027)).toEqual([]);
    expect(externalCaseRequest(valid(), 'Toyota', 'Corolla')).toEqual({
      plate: 'DEM471',
      brand: 'Toyota',
      model: 'Corolla',
      year: 2018,
      declaredPrice: 9800000,
      currency: 'CRC',
      costPayer: 'BUYER',
      seller: { fullName: 'Persona Vendedora', idType: 'NATIONAL_ID', idNumber: '102340567', email: 'vende@ejemplo.test', phone: '+506 8888 1111' },
      buyer: { fullName: 'Persona Compradora', idType: 'PASSPORT', idNumber: 'AB123456', email: 'compra@ejemplo.test', phone: null },
      partiesAuthorized: true,
    });
  });

  it('usa el texto escrito cuando la marca o el modelo no están en el catálogo', () => {
    const draft = { ...valid(), make: OTHER, makeText: ' Lada ', model: OTHER, modelText: 'Niva' };
    expect(validateExternalCase(draft, 2027)).toEqual([]);
    expect(externalCaseRequest(draft, '', '')).toMatchObject({ brand: 'Lada', model: 'Niva' });
    expect(validateExternalCase({ ...draft, makeText: ' ' }, 2027)).toContain('make');
  });

  it('señala cada dato que falta, sin enviar nada', () => {
    const errors = validateExternalCase(emptyExternalCase(), 2027);
    expect(errors).toEqual(
      expect.arrayContaining(['plate', 'make', 'model', 'year', 'price', 'seller.fullName', 'seller.idNumber', 'seller.email', 'buyer.idNumber', 'partiesAuthorized']),
    );
    expect(errors).not.toContain('seller.phone');
    expect(errors).not.toContain('sameParty');
  });

  it('valida el número según el tipo de identificación', () => {
    expect(isIdNumber('NATIONAL_ID', '1-0234-0567')).toBe(true);
    expect(isIdNumber('NATIONAL_ID', '012340567')).toBe(false);
    expect(isIdNumber('NATIONAL_ID', '12345')).toBe(false);
    expect(isIdNumber('RESIDENT_ID', '155812345678')).toBe(true);
    expect(isIdNumber('RESIDENT_ID', '102340567')).toBe(false);
    expect(isIdNumber('PASSPORT', 'ab 123456')).toBe(true);
    expect(isIdNumber('PASSPORT', 'ab')).toBe(false);
  });

  it('rechaza año, precio, correo y teléfono inválidos y que las dos partes sean la misma persona', () => {
    expect(validateExternalCase({ ...valid(), year: '2030' }, 2027)).toEqual(['year']);
    expect(validateExternalCase({ ...valid(), year: '18' }, 2027)).toEqual(['year']);
    expect(validateExternalCase({ ...valid(), price: '0' }, 2027)).toEqual(['price']);
    expect(validateExternalCase({ ...valid(), plate: 'A' }, 2027)).toEqual(['plate']);
    const badContact = { ...valid(), buyer: { ...valid().buyer, email: 'sin-arroba', phone: '123' } };
    expect(validateExternalCase(badContact, 2027)).toEqual(['buyer.email', 'buyer.phone']);
    const same = { ...valid(), buyer: { ...valid().buyer, idType: 'NATIONAL_ID' as const, idNumber: '102340567' } };
    expect(validateExternalCase(same, 2027)).toEqual(['sameParty']);
    expect(validateExternalCase({ ...valid(), partiesAuthorized: false }, 2027)).toEqual(['partiesAuthorized']);
  });

  it('normaliza la placa y reconoce el origen', () => {
    expect(normalizeExternalPlate(' dem-471 ')).toBe('DEM471');
    expect(isExternalCase({ origin: 'EXTERNAL' })).toBe(true);
    expect(isExternalCase({ origin: 'LISTING' })).toBe(false);
    expect(isExternalCase({})).toBe(false);
  });

  it('toma el token solo del fragmento y solo si tiene forma de token', () => {
    expect(inviteTokenFromHash('#' + TOKEN)).toBe(TOKEN);
    expect(inviteTokenFromHash('')).toBe('');
    expect(inviteTokenFromHash('#corto')).toBe('');
    expect(inviteTokenFromHash('#<script>alert(1)</script>aaaaaaaaaaaaaaaaaaaa')).toBe('');
  });

  it('guarda el token en la pestaña y lo olvida al terminar', () => {
    rememberInviteToken('', sessionStorage);
    expect(storedInviteToken(sessionStorage)).toBe('');
    rememberInviteToken(TOKEN, sessionStorage);
    expect(storedInviteToken(sessionStorage)).toBe(TOKEN);
    expect(localStorage.getItem('motoria.transferInvite')).toBeNull();
    forgetInviteToken(sessionStorage);
    expect(storedInviteToken(sessionStorage)).toBe('');
    sessionStorage.setItem('motoria.transferInvite', 'no es un token');
    expect(storedInviteToken(sessionStorage)).toBe('');
  });

  it('arma el enlace para compartir por WhatsApp sin destinatario', () => {
    const url = whatsAppShareUrl('Hola', 'https://motoria.test/transfers/invite#' + TOKEN);
    expect(url.startsWith('https://wa.me/?text=Hola%20https%3A%2F%2Fmotoria.test')).toBe(true);
    expect(url).toContain('%23' + TOKEN);
  });
});

describe('textos del trámite externo', () => {
  it('tratan de usted: sin voseo ni tuteo', () => {
    const texts: string[] = [];
    const collect = (value: unknown) => {
      if (typeof value === 'string') texts.push(value);
      else if (value && typeof value === 'object') Object.values(value).forEach(collect);
    };
    collect(notaryCaseEs.external);
    collect(notaryCaseEs.invite);
    collect(Object.entries(notaryCaseErrorsEs).filter(([key]) => key.includes('EXTERNAL') || key.includes('INVITE') || key === 'CASE_PARTIES_NOT_LINKED').map(([, text]) => text));
    expect(texts.length).toBeGreaterThan(80);
    const informal = /\b(vos|tu|tus|ti|contigo|podés|querés|tenés|ingresá|abrí|escribí|elegí|revisá|pedí|puedes|quieres|tienes|ingresa tu|escribe|elige|revisa|pide)\b/i;
    expect(texts.filter((text) => informal.test(text))).toEqual([]);
  });

  it('dicen que el vehículo no tiene sello ni certificación de Motoria', () => {
    expect(notaryCaseEs.external.noSealTitle).toMatch(/sin sello ni certificación de Motoria/);
    expect(notaryCaseEs.external.noSealBody).toMatch(/no lo inspeccionó ni verificó/);
  });
});

function showForm() {
  render(
    <MemoryRouter initialEntries={['/notary/cases/new']}>
      <ExternalCasePage />
    </MemoryRouter>,
  );
}

function type(label: RegExp | string, value: string, within_: HTMLElement = document.body) {
  fireEvent.change(within(within_).getByLabelText(label), { target: { value } });
}

describe('formulario «Nuevo trámite externo»', () => {
  it('avisa que el vehículo no tiene sello ni certificación de Motoria', () => {
    showForm();
    expect(screen.getByRole('heading', { level: 1, name: 'Traspaso de un vehículo fuera de Motoria' })).toBeTruthy();
    expect(screen.getByText('Vehículo sin sello ni certificación de Motoria.')).toBeTruthy();
    expect(screen.getByText(/Motoria no lo inspeccionó ni verificó su placa/)).toBeTruthy();
  });

  it('muestra cada error junto a su campo y no envía nada', () => {
    showForm();
    fireEvent.click(screen.getByRole('button', { name: 'Abrir el expediente e invitar a las partes' }));

    expect(openCase).not.toHaveBeenCalled();
    expect(screen.getByText('Escriba la placa: de 3 a 12 letras y números.')).toBeTruthy();
    expect(screen.getByText('Elija o escriba la marca.')).toBeTruthy();
    expect(screen.getByText('Escriba un precio mayor que cero.')).toBeTruthy();
    expect(screen.getAllByText('Escriba el nombre completo.')).toHaveLength(2);
    expect(screen.getAllByText('Escriba un correo válido.')).toHaveLength(2);
    expect(screen.getByText('Debe declarar que las partes lo autorizaron.')).toBeTruthy();
    expect(screen.getByText(/Hay \d+ datos por corregir\./)).toBeTruthy();
    expect((screen.getByLabelText(/^Placa/) as HTMLInputElement).getAttribute('aria-invalid')).toBe('true');
  });

  it('envía el expediente con la marca y el modelo del catálogo', async () => {
    showForm();
    type(/^Placa/, 'dem-471');
    type(/^Año/, '2018');
    fireEvent.change(screen.getByRole('combobox', { name: /Marca/ }), { target: { value: 'toy' } });
    fireEvent.click(await screen.findByRole('option', { name: 'Toyota' }));
    fireEvent.change(screen.getByRole('combobox', { name: /Modelo/ }), { target: { value: 'cor' } });
    fireEvent.click(await screen.findByRole('option', { name: 'Corolla' }));
    type(/^Precio declarado/, '9800000');
    const seller = screen.getByRole('region', { name: 'Vendedor' });
    type(/^Nombre completo/, 'Persona Vendedora', seller);
    type(/^Número de identificación/, '102340567', seller);
    type(/^Correo electrónico/, 'vende@ejemplo.test', seller);
    const buyer = screen.getByRole('region', { name: 'Comprador' });
    type(/^Nombre completo/, 'Persona Compradora', buyer);
    type(/^Número de identificación/, '203450678', buyer);
    type(/^Correo electrónico/, 'compra@ejemplo.test', buyer);
    fireEvent.click(screen.getByLabelText(/Declaro que el vendedor y el comprador me encargaron/));
    fireEvent.click(screen.getByRole('button', { name: 'Abrir el expediente e invitar a las partes' }));

    expect(openCase).toHaveBeenCalledTimes(1);
    expect(openCase.mock.calls[0][0]).toMatchObject({
      plate: 'DEM471',
      brand: 'Toyota',
      model: 'Corolla',
      year: 2018,
      declaredPrice: 9800000,
      currency: 'CRC',
      seller: { idNumber: '102340567', email: 'vende@ejemplo.test', phone: null },
      buyer: { fullName: 'Persona Compradora' },
      partiesAuthorized: true,
    });
  });

  it('muestra los enlaces de invitación una sola vez al abrir el expediente', () => {
    created = {
      id: 'case-1',
      caseNumber: 'TR-2026-0200',
      invites: [
        { party: 'SELLER', url: 'https://motoria.test/transfers/invite#' + TOKEN, expiresAt: '2027-01-05T15:00:00Z', emailed: true },
        { party: 'BUYER', url: 'https://motoria.test/transfers/invite#otro' + TOKEN, expiresAt: '2027-01-05T15:00:00Z', emailed: false },
      ],
    };
    showForm();

    expect(screen.getByRole('heading', { name: 'Expediente TR-2026-0200 abierto' })).toBeTruthy();
    expect(screen.getByText(/Motoria no los vuelve a mostrar/)).toBeTruthy();
    expect((screen.getByLabelText(/Enlace del vendedor/) as HTMLInputElement).value).toContain('#' + TOKEN);
    expect(screen.getByText('Motoria envió la invitación a su correo.')).toBeTruthy();
    expect(screen.getByText('No se pudo enviar el correo: comparta usted el enlace.')).toBeTruthy();
    const share = screen.getAllByRole('link', { name: 'Compartir por WhatsApp' })[0] as HTMLAnchorElement;
    expect(share.href.startsWith('https://wa.me/?text=')).toBe(true);
    expect(share.rel).toContain('noopener');
    expect((screen.getByRole('link', { name: 'Ir al expediente' }) as HTMLAnchorElement).getAttribute('href')).toBe('/notary/cases/case-1');
  });
});

describe('bandeja del notario', () => {
  const summary = (overrides: Partial<CaseSummary>): CaseSummary => ({
    id: 'c-1',
    caseNumber: 'TR-2026-0142',
    title: 'Mitsubishi Outlander 2016',
    plate: 'DEMO001',
    status: 'DRAFTING',
    stage: 'DRAFT',
    scheduledAt: null,
    acceptedCount: 0,
    reviewVersion: null,
    openChangeRequests: 0,
    documentsToReview: 0,
    sellerName: 'Vendedor Demo',
    buyerName: 'Ana Comprador',
    notaryName: null,
    statusChangedAt: null,
    createdAt: '2026-12-18T15:00:00Z',
    ...overrides,
  });

  it('ofrece «Nuevo trámite externo» y muestra el origen de cada expediente', () => {
    cases = [
      summary({}),
      summary({ id: 'c-2', caseNumber: 'TR-2026-0143', title: 'Toyota Corolla 2018', plate: 'DEMO471', origin: 'EXTERNAL', partiesLinked: 1 }),
    ];
    render(
      <MemoryRouter initialEntries={['/notary/cases']}>
        <NotaryCasesPage />
      </MemoryRouter>,
    );

    expect((screen.getByRole('link', { name: 'Nuevo trámite externo' }) as HTMLAnchorElement).getAttribute('href')).toBe('/notary/cases/new');
    expect(screen.getByRole('columnheader', { name: 'Origen' })).toBeTruthy();
    const rows = screen.getAllByRole('row');
    expect(within(rows[1]).getByText('Venta en Motoria')).toBeTruthy();
    expect(within(rows[2]).getByText('Trámite externo')).toBeTruthy();
    expect(within(rows[2]).getByText('1 de 2 partes entró')).toBeTruthy();
    expect(within(rows[1]).queryByText(/de 2 partes/)).toBeNull();
  });
});

function showInvite(path = '/transfers/invite') {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/transfers/invite" element={<TransferInvitePage />} />
        <Route path="/transfers/:transferId/review" element={<p>expediente abierto</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

const OPEN: InvitePreview = {
  state: 'OPEN',
  transferId: null,
  caseNumber: 'TR-2026-0143',
  party: 'BUYER',
  invitedName: 'Persona Compradora',
  maskedIdNumber: '•••••0678',
  notaryName: 'Lic. Notaria de ejemplo',
  officeName: 'Notaría de ejemplo',
  plate: 'DEMO471',
  brand: 'Toyota',
  model: 'Corolla',
  year: 2018,
  consentVersion: '2026-12',
  expiresAt: '2027-01-05T15:00:00Z',
};

describe('pantalla de la parte: aceptar la invitación', () => {
  it('sin token dice que el enlace no es válido y no consulta nada', () => {
    showInvite();
    expect(screen.getByText('Este enlace no es válido.')).toBeTruthy();
    expect(previewCalls.every((call) => !call.enabled || call.token === '')).toBe(true);
  });

  it('guarda el token, lo quita de la dirección y pide entrar o crear la cuenta', () => {
    auth = { isAuthenticated: false, isLoading: false, activeNavigator: undefined };
    window.history.replaceState(null, '', '/transfers/invite#' + TOKEN);
    showInvite();

    expect(window.location.hash).toBe('');
    expect(storedInviteToken(sessionStorage)).toBe(TOKEN);
    expect(previewCalls.some((call) => call.enabled)).toBe(false);
    fireEvent.click(screen.getByRole('button', { name: 'Crear cuenta' }));
    expect(signUp).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByRole('button', { name: /Iniciar sesión|Ingresar/ }));
    expect(signIn).toHaveBeenCalledWith('/transfers/invite');
  });

  it('al volver del inicio de sesión muestra quién invita, a qué y que el vehículo no tiene sello', () => {
    rememberInviteToken(TOKEN, sessionStorage);
    preview = { data: OPEN, isLoading: false, error: null };
    showInvite();

    expect(previewCalls.at(-1)).toEqual({ token: TOKEN, enabled: true });
    expect(screen.getByText('Expediente TR-2026-0143')).toBeTruthy();
    expect(screen.getByText('Lic. Notaria de ejemplo · Notaría de ejemplo')).toBeTruthy();
    expect(screen.getByText('Toyota Corolla 2018 · Placa DEMO471')).toBeTruthy();
    expect(screen.getByText('Persona Compradora · •••••0678')).toBeTruthy();
    expect(screen.getByText('Vehículo sin sello ni certificación de Motoria.')).toBeTruthy();
    expect(screen.getByText(/Autorizo a Motoria a compartir mi nombre, teléfono y correo con el notario/)).toBeTruthy();
    expect(screen.getByText('Texto versión 2026-12')).toBeTruthy();
  });

  it('no acepta sin el consentimiento y, con él, envía el token y la versión leída', () => {
    rememberInviteToken(TOKEN, sessionStorage);
    preview = { data: OPEN, isLoading: false, error: null };
    showInvite();
    const submit = screen.getByRole('button', { name: 'Aceptar la invitación y entrar al expediente' });

    fireEvent.click(submit);
    expect(acceptInvite).not.toHaveBeenCalled();
    expect(screen.getByText('Para entrar al expediente debe autorizar compartir sus datos con la notaría.')).toBeTruthy();

    fireEvent.click(screen.getByLabelText('Leí el texto y autorizo compartir mis datos con esta notaría.'));
    fireEvent.click(submit);
    expect(acceptInvite).toHaveBeenCalledTimes(1);
    expect(acceptInvite.mock.calls[0][0]).toEqual({ token: TOKEN, consentVersion: '2026-12' });

    // Al aceptar: se olvida el token y se abre el expediente de la parte.
    acceptInvite.mock.calls[0][1].onSuccess({ transferId: 't-9', party: 'BUYER' });
    expect(storedInviteToken(sessionStorage)).toBe('');
  });

  it('si esta cuenta ya la aceptó, lleva directo al expediente', async () => {
    rememberInviteToken(TOKEN, sessionStorage);
    preview = { data: { ...OPEN, state: 'LINKED', transferId: 't-9' }, isLoading: false, error: null };
    showInvite();

    expect(screen.getByText('Usted ya aceptó esta invitación.')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Abrir el expediente' }));
    expect(await screen.findByText('expediente abierto')).toBeTruthy();
    expect(storedInviteToken(sessionStorage)).toBe('');
  });

  it('con un enlace vencido o usado explica qué hacer', () => {
    rememberInviteToken(TOKEN, sessionStorage);
    preview = { data: undefined, isLoading: false, error: null };
    showInvite();
    expect(screen.getByText('Si el enlace venció o ya se usó, pida a la notaría que le genere uno nuevo.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Aceptar la invitación y entrar al expediente' })).toBeNull();
  });
});

function externalDetail(overrides: Partial<CaseDetail> = {}): CaseDetail {
  return {
    id: 'c-2',
    caseNumber: 'TR-2026-0143',
    title: 'Toyota Corolla 2018',
    status: 'NOTARY_ASSIGNED',
    stage: 'FILE',
    viewerRole: 'NOTARY',
    createdAt: '2026-12-20T15:00:00Z',
    statusChangedAt: null,
    cancellationReason: null,
    origin: 'EXTERNAL',
    vehicle: { plate: 'DEMO471', brand: 'Toyota', style: null, model: 'Corolla', year: '2018', vin: null, color: null, listingPrice: 9800000, listingCurrency: 'CRC' },
    seller: { role: 'SELLER', fullName: 'Persona Vendedora', idType: 'NATIONAL_ID', idNumber: '102340567', identityVerified: false, consentInForce: true, contact: null, linked: true },
    buyer: {
      role: 'BUYER',
      fullName: 'Persona Compradora',
      idType: 'NATIONAL_ID',
      idNumber: '203450678',
      identityVerified: false,
      consentInForce: false,
      contact: { fullName: 'Persona Compradora', phone: null, email: 'compra@ejemplo.test' },
      linked: false,
    },
    invites: [
      { party: 'BUYER', state: 'PENDING', email: 'compra@ejemplo.test', phone: null, lastSentAt: '2026-12-20T15:00:00Z', expiresAt: '2027-01-03T15:00:00Z', sendsLeft: 4, linkedAt: null },
      { party: 'SELLER', state: 'LINKED', email: 'vende@ejemplo.test', phone: null, lastSentAt: '2026-12-20T15:00:00Z', expiresAt: '2027-01-03T15:00:00Z', sendsLeft: 4, linkedAt: '2026-12-21T15:00:00Z' },
    ],
    notary: { applicationId: 'n-1', fullName: 'Lic. Notaria de ejemplo', officeName: 'Notaría de ejemplo', officeProvince: null, professionalPhone: null, professionalEmail: null },
    terms: { agreedPrice: null, fiscalValue: null, costPayer: 'BUYER', feeOverride: null, feeOverrideReason: null, feeReviewStatus: null, feeReviewNote: null },
    checks: [],
    documents: [],
    requiredDocuments: [],
    draft: { latestVersion: null, reviewVersion: null, reviewSentAt: null, body: null, bodyVersion: null, pendingFields: [], versions: [], editable: true },
    acceptance: { version: null, pdfSha256: null, parties: [], code: null, channels: [], options: [] },
    fees: {
      base: null, referenceFees: null, notaryFees: null, vatPct: null, vat: null, transferTaxPct: null, transferTax: null, registryAndStamps: null,
      total: null, currency: 'CRC', payer: 'BUYER', feeOverrideReason: null, source: null, shares: [], myShare: null, paidAt: null, paidVia: null, invoiceNumber: null,
    },
    signing: { mode: 'IN_PERSON', scheduledAt: null, place: null, deedNumber: null, protocolRef: null, signedOn: null, digitalAvailable: false },
    registry: { presentationNumber: null, presentedOn: null, defects: null, defectNotedOn: null, registeredOn: null },
    changeRequests: [],
    eventCount: 4,
    actions: ['EDIT_TERMS', 'CHECKS', 'DOCUMENTS', 'EDIT_DRAFT', 'RESEND_INVITE', 'CANCEL'],
    ...overrides,
  };
}

function showCase() {
  render(
    <MemoryRouter initialEntries={['/notary/cases/c-2']}>
      <Routes>
        <Route path="/notary/cases/:caseId" element={<NotaryCasePage />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('expediente externo visto por su notario', () => {
  it('dice que no tiene sello de Motoria y qué parte aún no entra', () => {
    notaryDetail = externalDetail();
    showCase();

    expect(screen.getByRole('note').textContent).toContain('Vehículo sin sello ni certificación de Motoria.');
    expect(screen.getAllByText('Trámite externo').length).toBeGreaterThan(0);
    expect(screen.getByText(/Invitación enviada: aún no entra al expediente/)).toBeTruthy();
    expect(screen.getAllByRole('button', { name: 'Generar enlace nuevo' })).toHaveLength(1);
  });

  it('genera un enlace nuevo para la parte pendiente y lo muestra una sola vez', () => {
    notaryDetail = externalDetail();
    showCase();
    fireEvent.click(screen.getByRole('button', { name: 'Generar enlace nuevo' }));
    const dialog = screen.getByRole('dialog');
    expect(within(dialog).getByText(/Le quedan 4 envíos para esta parte\./)).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText(/^Correo electrónico/), { target: { value: 'nuevo@ejemplo.test' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Generar y enviar' }));

    expect(resendInvite).toHaveBeenCalledTimes(1);
    expect(resendInvite.mock.calls[0][0]).toEqual({ party: 'BUYER', email: 'nuevo@ejemplo.test' });
  });

  it('el notario cancela su expediente con un motivo', () => {
    notaryDetail = externalDetail();
    showCase();
    fireEvent.click(screen.getByRole('button', { name: 'Cancelar el expediente' }));
    const dialog = screen.getByRole('dialog');
    const submit = within(dialog).getByRole('button', { name: 'Cancelar el expediente' }) as HTMLButtonElement;
    expect(submit.disabled).toBe(true);
    fireEvent.change(within(dialog).getByLabelText(/^Motivo/), { target: { value: 'Las partes desistieron' } });
    fireEvent.click(submit);

    expect(cancelCase).toHaveBeenCalledTimes(1);
    expect(cancelCase.mock.calls[0][0]).toBe('Las partes desistieron');
  });

  it('un expediente de una venta en Motoria no ofrece cancelar ni enlaces', () => {
    notaryDetail = externalDetail({ origin: 'LISTING', invites: [], actions: ['EDIT_TERMS', 'CHECKS'], seller: { ...externalDetail().seller }, buyer: { ...externalDetail().buyer, linked: true } });
    showCase();

    expect(screen.queryByRole('note')).toBeNull();
    expect(screen.queryByRole('button', { name: 'Cancelar el expediente' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Generar enlace nuevo' })).toBeNull();
  });
});
