import { Link, Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  AppShell,
  AuthButtons,
  ErrorBoundary,
  RequireAuth,
  RequireRole,
  RouteSuspense,
  SignInCallback,
  SignOutButton,
  initialsOf,
  lazyNamed,
  useRoles,
  type NavItem,
} from '@motoria/ui';
import {
  BANK_ROLES,
  DATA_DELETION_PATH,
  DEALER_ROLES,
  PARTNER_ROLES,
  PRIVACY_PATH,
  SELLER_ROLES,
  TERMS_PATH,
  oidcSettings,
} from './config';
import { HomePage } from './pages/home/HomePage';
import { SiteFooter } from './components/SiteFooter';
import { NotFoundPage } from './pages/NotFoundPage';
import { NotificationBell } from './pages/market/NotificationBell';
import { ReferralCapture } from './pages/market/ReferralCapture';
import { RouteMetaDefaults } from './seo';
import { PortalBreadcrumbs } from './breadcrumbs';
import { LANDING_SLUGS } from './pages/categorias/categoryLandings';
import { LocationButton } from './components/location/LocationButton';

// Cada pantalla se descarga al visitar su ruta (React.lazy): el paquete inicial solo trae el armazón y el inicio.
const VehicleReportPage = lazyNamed(() => import('./pages/report/VehicleReportPage'), 'VehicleReportPage');
const BluebookPage = lazyNamed(() => import('./pages/bluebook/BluebookPage'), 'BluebookPage');
const SearchPage = lazyNamed(() => import('./pages/search/SearchPage'), 'SearchPage');
const PaymentPage = lazyNamed(() => import('./pages/payments/PaymentPage'), 'PaymentPage');
const MyPaymentsPage = lazyNamed(() => import('./pages/payments/MyPaymentsPage'), 'MyPaymentsPage');
const CertificationPage = lazyNamed(() => import('./pages/certify/CertificationPage'), 'CertificationPage');
const InspectionReportPage = lazyNamed(() => import('./pages/certify/InspectionReportPage'), 'InspectionReportPage');
const PartnerApplyPage = lazyNamed(() => import('./pages/partner/PartnerApplyPage'), 'PartnerApplyPage');
const PartnerAppointmentsPage = lazyNamed(() => import('./pages/partner/PartnerAppointmentsPage'), 'PartnerAppointmentsPage');
const PartnerCapturePage = lazyNamed(() => import('./pages/partner/PartnerCapturePage'), 'PartnerCapturePage');
const ListingDetailPage = lazyNamed(() => import('./pages/ListingDetailPage'), 'ListingDetailPage');
const SafetyTipsPage = lazyNamed(() => import('./pages/SafetyTipsPage'), 'SafetyTipsPage');
const MyListingsPage = lazyNamed(() => import('./pages/MyListingsPage'), 'MyListingsPage');
const PromotePage = lazyNamed(() => import('./pages/promote/PromotePage'), 'PromotePage');
const ProfilePage = lazyNamed(() => import('./pages/ProfilePage'), 'ProfilePage');
const ConsentsPage = lazyNamed(() => import('./pages/ConsentsPage'), 'ConsentsPage');
const IdentityPage = lazyNamed(() => import('./pages/IdentityPage'), 'IdentityPage');
const SellPage = lazyNamed(() => import('./pages/sell/SellPage'), 'SellPage');
const NotaryApplicationPage = lazyNamed(() => import('./pages/notary/NotaryApplicationPage'), 'NotaryApplicationPage');
const NotaryTransfersPage = lazyNamed(() => import('./pages/notary/NotaryTransfersPage'), 'NotaryTransfersPage');
const NotaryCasesPage = lazyNamed(() => import('./pages/notary-case/NotaryCasesPage'), 'NotaryCasesPage');
const NotaryCasePage = lazyNamed(() => import('./pages/notary-case/NotaryCasePage'), 'NotaryCasePage');
const ExternalCasePage = lazyNamed(() => import('./pages/notary-case/ExternalCasePage'), 'ExternalCasePage');
const TransferInvitePage = lazyNamed(() => import('./pages/notary-case/TransferInvitePage'), 'TransferInvitePage');
const NotaryTemplatesPage = lazyNamed(() => import('./pages/notary-case/NotaryTemplatesPage'), 'NotaryTemplatesPage');
const PartyReviewPage = lazyNamed(() => import('./pages/notary-case/PartyReviewPage'), 'PartyReviewPage');
const MyAppointmentsPage = lazyNamed(() => import('./pages/appointments/MyAppointmentsPage'), 'MyAppointmentsPage');
const MyTransfersPage = lazyNamed(() => import('./pages/appointments/MyTransfersPage'), 'MyTransfersPage');
const AssistantPage = lazyNamed(() => import('./pages/pricing/AssistantPage'), 'AssistantPage');
const ComparePage = lazyNamed(() => import('./pages/pricing/ComparePage'), 'ComparePage');
const VerifyPage = lazyNamed(() => import('./pages/verify/VerifyPage'), 'VerifyPage');
const NotificationsPage = lazyNamed(() => import('./pages/market/NotificationsPage'), 'NotificationsPage');
const FavoritesPage = lazyNamed(() => import('./pages/market/FavoritesPage'), 'FavoritesPage');
const AlertsPage = lazyNamed(() => import('./pages/market/AlertsPage'), 'AlertsPage');
const ReferralsPage = lazyNamed(() => import('./pages/market/ReferralsPage'), 'ReferralsPage');
const ListingStatsPage = lazyNamed(() => import('./pages/market/ListingStatsPage'), 'ListingStatsPage');
const AssistedSalePage = lazyNamed(() => import('./pages/market/AssistedSalePage'), 'AssistedSalePage');
const AgenciesPage = lazyNamed(() => import('./pages/agencies/AgenciesPage'), 'AgenciesPage');
const DealerImportPage = lazyNamed(() => import('./pages/market/DealerImportPage'), 'DealerImportPage');
const AvailabilityPage = lazyNamed(() => import('./pages/market/AvailabilityPage'), 'AvailabilityPage');
const MyVerificationsPage = lazyNamed(() => import('./pages/verify/MyVerificationsPage'), 'MyVerificationsPage');
const MyReportPage = lazyNamed(() => import('./pages/verify/MyReportPage'), 'MyReportPage');
const MyCoveragePage = lazyNamed(() => import('./pages/coverage/MyCoveragePage'), 'MyCoveragePage');
const MyGaragePage = lazyNamed(() => import('./pages/garage/MyGaragePage'), 'MyGaragePage');
const SharedReportPage = lazyNamed(() => import('./pages/verify/SharedReportPage'), 'SharedReportPage');
const CreditSimulatorPage = lazyNamed(() => import('./pages/credit/CreditSimulatorPage'), 'CreditSimulatorPage');
const FinancialProfilePage = lazyNamed(() => import('./pages/credit/FinancialProfilePage'), 'FinancialProfilePage');
const MyCreditApplicationsPage = lazyNamed(() => import('./pages/credit/MyCreditApplicationsPage'), 'MyCreditApplicationsPage');
const BankPortalPage = lazyNamed(() => import('./pages/bank/BankPortalPage'), 'BankPortalPage');
const BankApplicationPage = lazyNamed(() => import('./pages/bank/BankApplicationPage'), 'BankApplicationPage');
const CarrosRedirect = lazyNamed(() => import('./pages/search/CarrosRedirect'), 'CarrosRedirect');
const HighEndPage = lazyNamed(() => import('./pages/highend/HighEndPage'), 'HighEndPage');
const CategoryLandingPage = lazyNamed(() => import('./pages/categorias/CategoryLandingPage'), 'CategoryLandingPage');
const SellerHighEndPage = lazyNamed(() => import('./pages/highend/SellerHighEndCard'), 'SellerHighEndPage');
const AccessoriesHomePage = lazyNamed(() => import('./pages/accesorios/AccessoriesHomePage'), 'AccessoriesHomePage');
const CategoryPage = lazyNamed(() => import('./pages/accesorios/CategoryPage'), 'CategoryPage');
const ProductPage = lazyNamed(() => import('./pages/accesorios/ProductPage'), 'ProductPage');
const CartPage = lazyNamed(() => import('./pages/accesorios/CartPage'), 'CartPage');
const ForVehiclePage = lazyNamed(() => import('./pages/accesorios/ForVehiclePage'), 'ForVehiclePage');
const MyOrdersPage = lazyNamed(() => import('./pages/accesorios/MyOrdersPage'), 'MyOrdersPage');
const StoreApplyPage = lazyNamed(() => import('./pages/accesorios/StorePage'), 'StoreApplyPage');
const StorePage = lazyNamed(() => import('./pages/accesorios/StorePage'), 'StorePage');
const ServicesPage = lazyNamed(() => import('./pages/servicios/ServicesPage'), 'ServicesPage');
const ServiceDetailPage = lazyNamed(() => import('./pages/servicios/ServiceDetailPage'), 'ServiceDetailPage');
const QuoteComparePage = lazyNamed(() => import('./pages/servicios/QuotePages'), 'QuoteComparePage');
const QuoteRequestPage = lazyNamed(() => import('./pages/servicios/QuotePages'), 'QuoteRequestPage');
const PackPage = lazyNamed(() => import('./pages/servicios/PackPage'), 'PackPage');
const MyServicesPage = lazyNamed(() => import('./pages/servicios/MyServicesPage'), 'MyServicesPage');
const PartnerServicesPage = lazyNamed(() => import('./pages/servicios/PartnerServicesPage'), 'PartnerServicesPage');
const LocationPrivacyPage = lazyNamed(() => import('./pages/LocationPrivacyPage'), 'LocationPrivacyPage');
const DataDeletionPage = lazyNamed(() => import('./pages/DataDeletionPage'), 'DataDeletionPage');
const PrivacyPage = lazyNamed(() => import('./pages/LegalPages'), 'PrivacyPage');
const TermsPage = lazyNamed(() => import('./pages/LegalPages'), 'TermsPage');

/** /llantas (enlaces anteriores) lleva a la categoría Llantas con los mismos parámetros. */
function LlantasRedirect() {
  const { search } = useLocation();
  return <Navigate replace to={'/accesorios/llantas' + search} />;
}

export function App() {
  const { t } = useTranslation();
  const auth = useAuth();
  const roles = useRoles(oidcSettings.rolesClaim);
  const isSeller = SELLER_ROLES.some((role) => roles.includes(role));
  const isPartner = PARTNER_ROLES.some((role) => roles.includes(role));
  const isBank = BANK_ROLES.some((role) => roles.includes(role));

  const location = useLocation();
  const isNotary = roles.includes('NOTARY');
  // Módulo de notarios (/notary/cases, /notary/templates): la cabecera del portal se vuelve la barra «motoria Notarios»
  // (una sola cabecera, sin la general apilada encima).
  const inNotaryModule = isNotary && /^\/notary\/(cases|templates)(\/|$)/.test(location.pathname);
  const notaryView = new URLSearchParams(location.search).get('view');
  const onNotaryCases = location.pathname.startsWith('/notary/cases');
  const notaryNav: NavItem[] = [
    { to: '/notary/cases', label: t('notaryCase.shell.cases'), active: onNotaryCases && !notaryView },
    { to: '/notary/cases?view=agenda', label: t('notaryCase.shell.agenda'), active: onNotaryCases && notaryView === 'agenda' },
    { to: '/notary/templates', label: t('notaryCase.shell.templates') },
    { to: '/notary/cases?view=fees', label: t('notaryCase.shell.fees'), active: onNotaryCases && notaryView === 'fees' },
  ];
  // Menú principal corto para que la cabecera quepa en una línea desde 1280 px: «Comprar» agrupa las vitrinas; lo de
  // la cuenta y los roles (Mi Garaje, Mis pedidos, Panel de la tienda, Notarios...) vive en el menú de la cuenta.
  const nav: NavItem[] = [
    {
      to: '/search',
      label: t('nav.buy'),
      children: [
        { to: '/search', label: t('highEnd.buyTabs.all'), end: true },
        { to: '/gama-alta', label: t('highEnd.nav') },
        // add-portadas-categorias: cada categoría abre su portada.
        ...LANDING_SLUGS.map((slug) => ({ to: '/' + slug, label: t('landing.' + slug + '.name') })),
        { to: '/assistant', label: t('nav.assistant') },
        { to: '/compare', label: t('nav.compare') },
        // add-bluebook: «¿Cuánto vale su carro?».
        { to: '/guia-de-precios', label: t('bluebook.nav') },
      ],
    },
    { to: '/sell', label: t('nav.sell') },
    { to: '/financiamiento', label: t('nav.financing') },
    { to: '/verificar', label: t('nav.verify') },
    // add-marketplace-accesorios: llantas, aros, baterías, aceites, frenos, luces, audio y más de tiendas aliadas.
    { to: '/accesorios', label: t('parts.nav') },
    // add-servicios-carro: detailing, latonería y pintura, wrap, polarizado y PPF con aliados verificados.
    { to: '/servicios', label: t('carServices.nav') },
  ];
  // Menu de la cuenta agrupado por actividad: compras, ventas, citas y traspasos, financiamiento, cuenta y profesionales.
  const account: NavItem[] = [];
  if (auth.isAuthenticated) {
    const buying = t('nav.groups.buying');
    account.push(
      { to: '/mi-garaje', label: t('nav.myGarage'), group: buying },
      { to: '/favorites', label: t('nav.favorites'), group: buying },
      { to: '/alerts', label: t('nav.alerts'), group: buying },
      { to: '/mis-verificaciones', label: t('nav.myVerifications'), group: buying },
      { to: '/mis-respaldos', label: t('nav.myCoverage'), group: buying },
      { to: '/accesorios/pedidos', label: t('parts.navOrders'), group: buying },
      { to: '/mis-servicios', label: t('carServices.navMine'), group: buying },
    );
  }
  if (isSeller) {
    account.push({ to: '/my-listings', label: t('nav.myListings'), group: t('nav.groups.selling') });
  }
  if (auth.isAuthenticated) {
    const deals = t('nav.groups.appointments');
    const financing = t('nav.groups.financing');
    const mine = t('nav.groups.account');
    const professional = t('nav.groups.professional');
    account.push(
      { to: '/my-appointments', label: t('nav.myAppointments'), group: deals },
      { to: '/my-transfers', label: t('nav.myTransfers'), group: deals },
      { to: '/credit/profile', label: t('nav.creditProfile'), group: financing },
      { to: '/credit/applications', label: t('nav.creditApplications'), group: financing },
      { to: '/mis-pagos', label: t('nav.myPayments'), group: mine },
      { to: '/notifications', label: t('nav.notifications'), group: mine },
      { to: '/profile', label: t('nav.profile'), group: mine },
      { to: '/identity', label: t('nav.identity'), group: mine },
      { to: '/consents', label: t('nav.consents'), group: mine },
      { to: '/referrals', label: t('nav.referrals'), group: mine },
    );
    if (isNotary) {
      account.push({ to: '/notary/cases', label: t('nav.notaryTransfers'), group: professional });
    }
    account.push({ to: '/notary', label: t('notary.nav.portal'), group: professional });
    // «Afíliese como aliado» no se ofrece a quien ya es aliado.
    if (!isPartner) {
      account.push({ to: '/partners/apply', label: t('nav.partnerApply'), group: professional });
    }
    if (isPartner) {
      account.push({ to: '/partner', label: t('nav.partnerPortal'), group: professional });
      account.push({ to: '/partner/servicios', label: t('carServices.navPartner'), group: professional });
    }
    if (isBank) {
      account.push({ to: '/bank', label: t('nav.bankPortal'), group: professional });
    }
    account.push(
      roles.includes('STORE')
        ? { to: '/tienda', label: t('parts.navStore'), group: professional }
        : { to: '/tienda/solicitud', label: t('parts.navApply'), group: professional },
    );
  }

  // Entrada directa al panel de trabajo de cada rol de aliado: antes solo se llegaba por el menú de la cuenta.
  const panelPath = isBank
    ? '/bank'
    : isPartner
      ? '/partner'
      : isNotary
        ? '/notary/cases'
        : roles.includes('STORE')
          ? '/tienda'
          : null;

  const profile = auth.user?.profile;
  const displayName = String(profile?.given_name ?? profile?.name ?? profile?.email ?? '');
  const accountLabel = auth.isAuthenticated ? (
    <span className="m-account__who">
      <span className="m-user__avatar m-account__avatar" aria-hidden="true">
        {initialsOf(displayName)}
      </span>
      <span className="m-account__name">{t('common.account')}</span>
    </span>
  ) : undefined;

  return (
    <AppShell
      brand={t('app.portalName')}
      brandSuffix={inNotaryModule ? t('notaryCase.shell.brand') : undefined}
      tone={inNotaryModule ? 'dark' : 'light'}
      accountLabel={accountLabel}
      accountFooter={<SignOutButton />}
      // «Vender» siempre visible en el menú: sin sesión o sin rol, /sell explica cómo empezar (RequireRole).
      nav={inNotaryModule ? notaryNav : nav}
      accountNav={account}
      footer={<SiteFooter />}
      actions={
        <>
          {/* add-ubicacion-cercania: «Cerca de: Escazú ▾», compacto; no aplica en el módulo de notarios. */}
          {inNotaryModule ? null : <LocationButton compact />}
          {panelPath && !inNotaryModule ? (
            <Link className="m-btn m-btn--secondary m-header__panel" to={panelPath}>
              {t('nav.myPanel')}
            </Link>
          ) : null}
          <NotificationBell />
          <AuthButtons allowSignUp signOutInMenu />
        </>
      }
    >
      <ReferralCapture />
      <RouteMetaDefaults />
      {/* Migas de pan arriba del título de cada página interna (no en el inicio). */}
      <PortalBreadcrumbs />
      <ErrorBoundary resetKey={location.pathname}>
      <RouteSuspense>
      <Routes>
        <Route path="/" element={<HomePage />} />
        <Route path="/search" element={<SearchPage />} />
        <Route path="/gama-alta" element={<HighEndPage />} />
        <Route
          path="/my-listings/:id/gama-alta"
          element={
            <RequireAuth>
              <SellerHighEndPage />
            </RequireAuth>
          }
        />
        <Route path="/ubicacion" element={<LocationPrivacyPage />} />
        <Route path={DATA_DELETION_PATH} element={<DataDeletionPage />} />
        <Route path={PRIVACY_PATH} element={<PrivacyPage />} />
        <Route path={TERMS_PATH} element={<TermsPage />} />
        {/* add-seo-portal: paginas por marca, modelo y provincia; los buscadores reciben HTML del backend. */}
        <Route path="/carros/*" element={<CarrosRedirect />} />
        <Route path="/carros" element={<CarrosRedirect />} />
        {/* add-portadas-categorias: portada propia de cada categoría; su buscador lleva a /search con los filtros. */}
        {LANDING_SLUGS.map((slug) => (
          <Route key={slug} path={'/' + slug} element={<CategoryLandingPage key={slug} slug={slug} />} />
        ))}
        <Route path="/listings/:id" element={<ListingDetailPage />} />
        <Route path="/consejos-seguridad" element={<SafetyTipsPage />} />
        {/* Simulador de credito: publico; la capacidad de pago aparece con sesion y perfil financiero. */}
        <Route path="/listings/:id/financing" element={<CreditSimulatorPage />} />
        <Route path="/financiamiento" element={<CreditSimulatorPage />} />
        <Route
          path="/credit/profile"
          element={
            <RequireAuth>
              <FinancialProfilePage />
            </RequireAuth>
          }
        />
        <Route
          path="/credit/applications"
          element={
            <RequireAuth>
              <MyCreditApplicationsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/bank"
          element={
            <RequireRole anyOf={BANK_ROLES} rolesClaim={oidcSettings.rolesClaim}>
              <BankPortalPage />
            </RequireRole>
          }
        />
        <Route
          path="/bank/applications/:id"
          element={
            <RequireRole anyOf={BANK_ROLES} rolesClaim={oidcSettings.rolesClaim}>
              <BankApplicationPage />
            </RequireRole>
          }
        />
        <Route path="/compare" element={<ComparePage />} />
        {/* add-marketplace-accesorios */}
        <Route path="/accesorios" element={<AccessoriesHomePage />} />
        <Route path="/accesorios/buscar" element={<CategoryPage />} />
        <Route path="/accesorios/carrito" element={<CartPage />} />
        {/* add-accesorios-compatibles */}
        <Route path="/accesorios/para-su-carro" element={<ForVehiclePage />} />
        <Route path="/accesorios/producto/:id" element={<ProductPage />} />
        <Route
          path="/accesorios/pedidos"
          element={
            <RequireAuth>
              <MyOrdersPage />
            </RequireAuth>
          }
        />
        <Route path="/accesorios/:category" element={<CategoryPage />} />
        {/* add-servicios-carro */}
        <Route path="/servicios" element={<ServicesPage />} />
        <Route path="/servicios/cotizar" element={<QuoteRequestPage />} />
        <Route path="/servicios/servicio/:id" element={<ServiceDetailPage />} />
        <Route path="/servicios/pack/:id" element={<PackPage />} />
        <Route path="/servicios/:category" element={<ServicesPage />} />
        <Route
          path="/mis-servicios"
          element={
            <RequireAuth>
              <MyServicesPage />
            </RequireAuth>
          }
        />
        <Route
          path="/mis-servicios/cotizaciones/:id"
          element={
            <RequireAuth>
              <QuoteComparePage />
            </RequireAuth>
          }
        />
        <Route
          path="/partner/servicios"
          element={
            <RequireRole anyOf={PARTNER_ROLES} rolesClaim={oidcSettings.rolesClaim}>
              <PartnerServicesPage />
            </RequireRole>
          }
        />
        <Route path="/llantas" element={<LlantasRedirect />} />
        <Route
          path="/tienda"
          element={
            <RequireRole anyOf={['STORE']} rolesClaim={oidcSettings.rolesClaim}>
              <StorePage />
            </RequireRole>
          }
        />
        <Route
          path="/tienda/solicitud"
          element={
            <RequireAuth>
              <StoreApplyPage />
            </RequireAuth>
          }
        />
        <Route path="/verificar" element={<VerifyPage />} />
        <Route path="/agencias" element={<AgenciesPage />} />
        <Route path="/informe/:token" element={<SharedReportPage />} />
        {/* add-informe-vehiculo: «Informe Motoria». Por anuncio es público (solo anuncios publicados); los otros dos, del usuario. */}
        <Route path="/informe-motoria/anuncio/:id" element={<VehicleReportPage door="listing" />} />
        {/* add-bluebook: «¿Cuánto vale su carro?». Pública; por modelo y por año es indexable cuando hay muestra suficiente. */}
        <Route path="/guia-de-precios" element={<BluebookPage />} />
        <Route path="/guia-de-precios/:marca/:modelo" element={<BluebookPage />} />
        <Route path="/guia-de-precios/:marca/:modelo/:anio" element={<BluebookPage />} />
        <Route
          path="/informe-motoria/verificacion/:id"
          element={
            <RequireAuth>
              <VehicleReportPage door="verification" />
            </RequireAuth>
          }
        />
        <Route
          path="/informe-motoria/garaje/:id"
          element={
            <RequireAuth>
              <VehicleReportPage door="garage" />
            </RequireAuth>
          }
        />
        <Route
          path="/mis-verificaciones"
          element={
            <RequireAuth>
              <MyVerificationsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/mi-garaje"
          element={
            <RequireAuth>
              <MyGaragePage />
            </RequireAuth>
          }
        />
        <Route
          path="/mis-respaldos"
          element={
            <RequireAuth>
              <MyCoveragePage />
            </RequireAuth>
          }
        />
        <Route
          path="/mis-verificaciones/:orderId/informe"
          element={
            <RequireAuth>
              <MyReportPage />
            </RequireAuth>
          }
        />
        {/* Enlace de un clic del correo «¿Sigue disponible?»: publico, solo lee al abrir. */}
        <Route path="/availability/:token" element={<AvailabilityPage />} />
        <Route
          path="/notifications"
          element={
            <RequireAuth>
              <NotificationsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/favorites"
          element={
            <RequireAuth>
              <FavoritesPage />
            </RequireAuth>
          }
        />
        <Route
          path="/alerts"
          element={
            <RequireAuth>
              <AlertsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/referrals"
          element={
            <RequireAuth>
              <ReferralsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/my-listings/:listingId/venta-asistida"
          element={
            <RequireRole anyOf={SELLER_ROLES} rolesClaim={oidcSettings.rolesClaim}>
              <AssistedSalePage />
            </RequireRole>
          }
        />
        <Route
          path="/my-listings/:listingId/stats"
          element={
            <RequireRole anyOf={SELLER_ROLES} rolesClaim={oidcSettings.rolesClaim}>
              <ListingStatsPage />
            </RequireRole>
          }
        />
        <Route
          path="/dealer/import"
          element={
            <RequireRole anyOf={DEALER_ROLES} rolesClaim={oidcSettings.rolesClaim}>
              <DealerImportPage />
            </RequireRole>
          }
        />
        <Route
          path="/mis-pagos"
          element={
            <RequireAuth>
              <MyPaymentsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/payments/:chargeId"
          element={
            <RequireAuth>
              <PaymentPage />
            </RequireAuth>
          }
        />
        <Route
          path="/assistant"
          element={
            <RequireAuth>
              <AssistantPage />
            </RequireAuth>
          }
        />
        <Route path="/inspections/:id/report" element={<InspectionReportPage />} />
        <Route
          path="/listings/:listingId/certification"
          element={
            <RequireRole anyOf={SELLER_ROLES} rolesClaim={oidcSettings.rolesClaim}>
              <CertificationPage />
            </RequireRole>
          }
        />
        <Route
          path="/partners/apply"
          element={
            <RequireAuth>
              <PartnerApplyPage />
            </RequireAuth>
          }
        />
        <Route
          path="/partner"
          element={
            <RequireRole anyOf={PARTNER_ROLES} rolesClaim={oidcSettings.rolesClaim}>
              <PartnerAppointmentsPage />
            </RequireRole>
          }
        />
        <Route
          path="/partner/inspections/:inspectionId"
          element={
            <RequireRole anyOf={PARTNER_ROLES} rolesClaim={oidcSettings.rolesClaim}>
              <PartnerCapturePage />
            </RequireRole>
          }
        />
        {/* El retorno tras iniciar sesión lo decide MotoriaAuthProvider (returnTo); esta ruta solo espera. */}
        <Route path="/callback" element={<SignInCallback fallback="/" />} />
        <Route
          path="/sell"
          element={
            <RequireRole anyOf={SELLER_ROLES} rolesClaim={oidcSettings.rolesClaim}>
              <SellPage />
            </RequireRole>
          }
        />
        <Route
          path="/my-listings"
          element={
            <RequireRole anyOf={SELLER_ROLES} rolesClaim={oidcSettings.rolesClaim}>
              <MyListingsPage />
            </RequireRole>
          }
        />
        <Route
          path="/my-listings/:listingId/promote"
          element={
            <RequireRole anyOf={SELLER_ROLES} rolesClaim={oidcSettings.rolesClaim}>
              <PromotePage />
            </RequireRole>
          }
        />
        <Route
          path="/profile"
          element={
            <RequireAuth>
              <ProfilePage />
            </RequireAuth>
          }
        />
        <Route
          path="/identity"
          element={
            <RequireAuth>
              <IdentityPage />
            </RequireAuth>
          }
        />
        <Route
          path="/consents"
          element={
            <RequireAuth>
              <ConsentsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/notary"
          element={
            <RequireAuth>
              <NotaryApplicationPage />
            </RequireAuth>
          }
        />
        <Route
          path="/notary/transfers"
          element={
            <RequireRole anyOf={['NOTARY']} rolesClaim={oidcSettings.rolesClaim}>
              <NotaryTransfersPage />
            </RequireRole>
          }
        />
        {/* add-modulo-notarios: expediente notarial del notario y revision del borrador por las partes. */}
        <Route
          path="/notary/cases"
          element={
            <RequireRole anyOf={['NOTARY']} rolesClaim={oidcSettings.rolesClaim}>
              <NotaryCasesPage />
            </RequireRole>
          }
        />
        <Route
          path="/notary/cases/new"
          element={
            <RequireRole anyOf={['NOTARY']} rolesClaim={oidcSettings.rolesClaim}>
              <ExternalCasePage />
            </RequireRole>
          }
        />
        <Route
          path="/notary/cases/:caseId"
          element={
            <RequireRole anyOf={['NOTARY']} rolesClaim={oidcSettings.rolesClaim}>
              <NotaryCasePage />
            </RequireRole>
          }
        />
        <Route
          path="/notary/templates"
          element={
            <RequireRole anyOf={['NOTARY']} rolesClaim={oidcSettings.rolesClaim}>
              <NotaryTemplatesPage />
            </RequireRole>
          }
        />
        {/* Pública: guarda el token del enlace antes del inicio de sesión (add-tramite-notarial-externo). */}
        <Route path="/transfers/invite" element={<TransferInvitePage />} />
        <Route
          path="/transfers/:transferId/review"
          element={
            <RequireAuth>
              <PartyReviewPage />
            </RequireAuth>
          }
        />
        <Route
          path="/my-appointments"
          element={
            <RequireAuth>
              <MyAppointmentsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/my-transfers"
          element={
            <RequireAuth>
              <MyTransfersPage />
            </RequireAuth>
          }
        />
        <Route path="*" element={<NotFoundPage />} />
      </Routes>
      </RouteSuspense>
      </ErrorBoundary>
    </AppShell>
  );
}
