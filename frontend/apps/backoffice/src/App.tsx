import type { ReactNode } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { AdminShell, Loading, RequireAuth, RequireRole, UserMenu, useRoles, type AdminNavGroup } from '@motoria/ui';
import { ADMIN_ROLES, STAFF_ROLES, appConfig, oidcSettings } from './config';
import { RegistryReviewsPage } from './pages/RegistryReviewsPage';
import { RegistryReviewDetailPage } from './pages/RegistryReviewDetailPage';
import { RegistryRequestsPage } from './pages/RegistryRequestsPage';
import { IdentityVerificationsPage } from './pages/IdentityVerificationsPage';
import { PersonRegistryPage } from './pages/PersonRegistryPage';
import { ListingsQueuePage } from './pages/ListingsQueuePage';
import { ListingReviewPage } from './pages/ListingReviewPage';
import { PhotoProtocolPage } from './pages/PhotoProtocolPage';
import { PhotoReviewsPage } from './pages/PhotoReviewsPage';
import { SuspendedTrustSealsPage } from './pages/SuspendedTrustSealsPage';
import { ListingQuestionsReviewPage } from './pages/ListingQuestionsReviewPage';
import { TiveCardsPage } from './pages/TiveCardsPage';
import { TiveReviewPage } from './pages/TiveReviewPage';
import { NotariesPage } from './pages/NotariesPage';
import { NotaryDetailPage } from './pages/NotaryDetailPage';
import { SafePointsPage } from './pages/SafePointsPage';
import { AppointmentsQueuePage } from './pages/AppointmentsQueuePage';
import { TransfersQueuePage } from './pages/TransfersQueuePage';
import { NotaryCaseDetailPage, NotarySettingsPage } from './pages/notary-cases/NotaryCaseAdminPage';
import { InspectionsPage } from './pages/InspectionsPage';
import { InspectionReviewPage } from './pages/InspectionReviewPage';
import { PartnersPage } from './pages/PartnersPage';
import { AuditLogPage } from './pages/AuditLogPage';
import { ExchangeRatesPage } from './pages/ExchangeRatesPage';
import { PartnerDetailPage } from './pages/PartnerDetailPage';
import { ChecklistPage } from './pages/ChecklistPage';
import { PricingInferencesPage } from './pages/PricingInferencesPage';
import { ReferencePricesPage } from './pages/ReferencePricesPage';
import { RunningCostsPage } from './pages/RunningCostsPage';
import { CatalogPage } from './pages/CatalogPage';
import { DtcCodesPage } from './pages/DtcCodesPage';
import { CatalogPendingPage } from './pages/CatalogPendingPage';
import { PaymentsPage } from './pages/PaymentsPage';
import { VerificationOrderDetailPage } from './pages/VerificationOrderDetailPage';
import { VerificationOrdersPage } from './pages/VerificationOrdersPage';
import { DashboardPage } from './pages/DashboardPage';
import { SocialPostsPage } from './pages/SocialPostsPage';
import { SocialPostDetailPage } from './pages/SocialPostDetailPage';
import { SocialVideosPage } from './pages/SocialVideosPage';
import { SocialVideoDetailPage } from './pages/SocialVideoDetailPage';
import { BanksPage } from './pages/BanksPage';
import { CreditApplicationsPage } from './pages/CreditApplicationsPage';
import { FinancingSettlementsPage } from './pages/FinancingSettlementsPage';
import { CoverageRequestsPage } from './pages/coverage/CoverageRequestsPage';
import { CoverageRequestDetailPage } from './pages/coverage/CoverageRequestDetailPage';
import { CoverageClaimsPage } from './pages/coverage/CoverageClaimsPage';
import { CoverageClaimDetailPage } from './pages/coverage/CoverageClaimDetailPage';
import { CoveragePartnersPage } from './pages/coverage/CoveragePartnersPage';
import { IncludedWarrantiesPage } from './pages/coverage/IncludedWarrantiesPage';
import { ReconciliationPage } from './pages/coverage/ReconciliationPage';
import { InsuranceQuotesPage } from './pages/coverage/InsuranceQuotesPage';
import { InsuranceQuoteDetailPage } from './pages/coverage/InsuranceQuoteDetailPage';
import { GaragePage } from './pages/garage/GaragePage';
import { WhatsAppPage } from './pages/whatsapp/WhatsAppPage';
import { AssistedSaleDetailPage, AssistedSalesPage } from './pages/AssistedSalesPage';
import { OmniaBrainPage } from './pages/omniabrain/OmniaBrainPage';
import { HighEndAdminPage } from './pages/highend/HighEndAdminPage';
import { PartsAdminPage } from './pages/parts/PartsAdminPage';
import { FiscalStatsPage } from './pages/fiscal/FiscalStatsPage';
import { BluebookCoveragePage } from './pages/bluebook/BluebookCoveragePage';
import { ServicesAdminPage } from './pages/ServicesAdminPage';

function Admin({ children }: { children: ReactNode }) {
  return (
    <RequireRole anyOf={ADMIN_ROLES} rolesClaim={oidcSettings.rolesClaim}>
      {children}
    </RequireRole>
  );
}

function Staff({ children }: { children: ReactNode }) {
  return (
    <RequireRole anyOf={STAFF_ROLES} rolesClaim={oidcSettings.rolesClaim}>
      {children}
    </RequireRole>
  );
}

export function App() {
  const { t } = useTranslation();
  const auth = useAuth();
  const roles = useRoles(oidcSettings.rolesClaim);
  const isAdmin = ADMIN_ROLES.some((role) => roles.includes(role));

  const isStaff = STAFF_ROLES.some((role) => roles.includes(role));

  // Menu lateral agrupado por tarea: primero las bandejas que esperan una decision, luego la operacion diaria, la red de
  // aliados, las consultas y, solo para el ADMIN, la configuracion.
  const groups: AdminNavGroup[] = [];
  if (isStaff) {
    groups.push(
      {
        id: 'home',
        label: '',
        items: [{ to: '/dashboard', label: t('backoffice.dashboard.nav'), icon: 'dashboard' }],
      },
      {
        id: 'review',
        label: t('backoffice.navGroups.review'),
        items: [
          { to: '/listings', label: t('backoffice.nav.listings'), icon: 'listings', hint: t('backoffice.navHints.listings') },
          { to: '/inspections', label: t('backoffice.nav.inspections'), icon: 'inspection', hint: t('backoffice.navHints.inspections') },
          { to: '/photo-reviews', label: t('backoffice.nav.photoReviews'), icon: 'photo', hint: t('backoffice.navHints.photoReviews') },
          // add-sello-trust-verified D7: revision profesional de los sellos suspendidos.
          { to: '/trust-seals', label: t('trustSeal.suspendedTitle'), icon: 'pending', hint: t('trustSeal.suspendedSubtitle') },
          { to: '/tive-cards', label: t('tive.bo.nav'), icon: 'inspection', hint: t('tive.bo.navHint') },
          { to: '/listing-questions', label: t('listingQuestions.bo.nav'), icon: 'chat', hint: t('listingQuestions.bo.navHint') },
          { to: '/identity-verifications', label: t('backoffice.nav.identity'), icon: 'identity', hint: t('backoffice.navHints.identity') },
          { to: '/registry-reviews', label: t('backoffice.nav.registryReviews'), icon: 'registry', hint: t('backoffice.navHints.registryReviews') },
          { to: '/registry-requests', label: t('backoffice.nav.registryRequests'), icon: 'request', hint: t('backoffice.navHints.registryRequests') },
        ],
      },
      {
        id: 'operations',
        label: t('backoffice.navGroups.operations'),
        items: [
          { to: '/appointments', label: t('backoffice.nav.appointments'), icon: 'calendar', hint: t('backoffice.navHints.appointments') },
          { to: '/transfers', label: t('backoffice.nav.transfers'), icon: 'transfer', hint: t('backoffice.navHints.transfers') },
          // add-modulo-notarios: arancel de referencia y plantillas globales de escritura.
          { to: '/notary-settings', label: t('notaryCase.bo.nav'), icon: 'registry', hint: t('notaryCase.bo.navHint') },
          { to: '/payments', label: t('backoffice.nav.payments'), icon: 'payment', hint: t('backoffice.navHints.payments') },
          { to: '/verifications', label: t('backoffice.nav.verifications'), icon: 'inspection', hint: t('backoffice.navHints.verifications') },
          // add-plan-maestro-comercial: venta asistida «Cierre Seguro».
          { to: '/assisted-sales', label: t('commercial.bo.nav'), icon: 'transfer', hint: t('commercial.bo.navHint') },
          // add-gama-alta-coleccion: segmentos, colección, valoraciones, depósitos y asesor.
          { to: '/gama-alta', label: t('highEnd.backoffice.nav'), icon: 'listings', hint: t('highEnd.backoffice.rules.title') },
          // add-whatsapp-asistente: canal oficial de WhatsApp (asistente, operadores y simulador).
          { to: '/whatsapp', label: t('whatsapp.nav'), icon: 'chat', hint: t('whatsapp.navHint') },
          // add-integracion-omniabrain: contratos, facturacion, cobro y reclamos en OmniaBrain.
          { to: '/integrations/omniabrain', label: t('omniabrain.nav'), icon: 'payment', hint: t('omniabrain.navHint') },
          { to: '/safe-points', label: t('backoffice.nav.safePoints'), icon: 'pin', hint: t('backoffice.navHints.safePoints') },
          { to: '/social-posts', label: t('backoffice.nav.socialPosts'), icon: 'social', hint: t('backoffice.navHints.socialPosts') },
          { to: '/social-videos', label: t('backoffice.nav.socialVideos'), icon: 'video', hint: t('backoffice.navHints.socialVideos') },
          { to: '/financing/banks', label: t('backoffice.nav.banks'), icon: 'bank', hint: t('backoffice.navHints.banks') },
          { to: '/financing/credit-applications', label: t('backoffice.nav.creditApplications'), icon: 'credit', hint: t('backoffice.navHints.creditApplications') },
          { to: '/financing/settlements', label: t('backoffice.nav.financingSettlements'), icon: 'payment', hint: t('backoffice.navHints.financingSettlements') },
          // add-tipo-cambio-bccr: tasa diaria del BCCR, cargas y registro manual.
          { to: '/exchange-rates', label: t('exchangeRate.bo.nav'), icon: 'chart', hint: t('exchangeRate.bo.navHint') },
          { to: '/accesorios', label: t('parts.admin.title'), icon: 'price', hint: t('parts.admin.tabs.settlements') + ' · ' + t('parts.admin.tabs.stores') },
          // add-servicios-carro: reservas, cotizaciones, servicios publicados y comisiones.
          { to: '/servicios', label: t('carServices.bo.nav'), icon: 'calendar', hint: t('carServices.bo.navHint') },
        ],
      },
    );
    // add-respaldo-aliados: solicitudes a aliados, casos de averia, garantias incluidas y conciliacion mensual.
    groups.push({
      id: 'coverage',
      label: t('coverage.nav.group'),
      items: [
        { to: '/coverage/quotes', label: t('coverage.nav.quotes'), icon: 'request', hint: t('coverage.nav.hintQuotes') },
        { to: '/coverage/requests', label: t('coverage.nav.requests'), icon: 'request', hint: t('coverage.nav.hintRequests') },
        { to: '/coverage/claims', label: t('coverage.nav.claims'), icon: 'inspection', hint: t('coverage.nav.hintClaims') },
        { to: '/coverage/included', label: t('coverage.nav.included'), icon: 'checklist', hint: t('coverage.nav.hintIncluded') },
        { to: '/coverage/reconciliation', label: t('coverage.nav.reconciliation'), icon: 'chart', hint: t('coverage.nav.hintReconciliation') },
        { to: '/coverage/partners', label: t('coverage.nav.partners'), icon: 'partner', hint: t('coverage.nav.hintPartners') },
        // add-mi-garaje: carros registrados, seguros declarados, avisos y contactos con la corredora desde el garaje.
        { to: '/garage', label: t('garage.bo.nav'), icon: 'chart', hint: t('garage.bo.navHint') },
      ],
    });
    if (isAdmin) {
      groups.push({
        id: 'network',
        label: t('backoffice.navGroups.network'),
        items: [
          { to: '/partners', label: t('backoffice.nav.partners'), icon: 'partner', hint: t('backoffice.navHints.partners') },
          { to: '/notaries', label: t('notary.nav.backoffice'), icon: 'notary', hint: t('backoffice.navHints.notaries') },
        ],
      });
    }
    groups.push({
      id: 'insights',
      label: t('backoffice.navGroups.insights'),
      items: [
        { to: '/person-registry', label: t('backoffice.nav.personRegistry'), icon: 'person', hint: t('backoffice.navHints.personRegistry') },
        { to: '/pricing/inferences', label: t('backoffice.nav.pricingInferences'), icon: 'chart', hint: t('backoffice.navHints.pricingInferences') },
        // add-valor-fiscal-estadisticas: desviacion del valor de mercado frente al valor fiscal (solo agregados).
        { to: '/pricing/fiscal-value', label: t('fiscalStats.nav'), icon: 'chart', hint: t('fiscalStats.navHint') },
        // add-bluebook: cobertura de la guía de precios (qué modelos y años tienen muestra suficiente).
        { to: '/pricing/bluebook', label: t('bluebook.admin.nav'), icon: 'chart', hint: t('bluebook.admin.lead') },
      ],
    });
  }
  if (isAdmin) {
    groups.push({
      id: 'settings',
      label: t('backoffice.navGroups.settings'),
      items: [
        { to: '/pricing/reference-prices', label: t('backoffice.nav.referencePrices'), icon: 'price', hint: t('backoffice.navHints.referencePrices') },
        { to: '/pricing/running-costs', label: t('backoffice.nav.runningCosts'), icon: 'fuel', hint: t('backoffice.navHints.runningCosts') },
        { to: '/catalog', label: t('catalog.nav.catalog'), icon: 'catalog', hint: t('backoffice.navHints.catalog'), end: true },
        { to: '/catalog/pending', label: t('catalog.nav.pending'), icon: 'pending', hint: t('backoffice.navHints.catalogPending') },
        { to: '/catalog/obd-codes', label: t('obdCatalog.nav'), icon: 'checklist', hint: t('obdCatalog.navHint') },
        { to: '/photo-protocol', label: t('backoffice.nav.photoProtocol'), icon: 'protocol', hint: t('backoffice.navHints.photoProtocol') },
        { to: '/checklist', label: t('backoffice.nav.checklist'), icon: 'checklist', hint: t('backoffice.navHints.checklist') },
        { to: '/audit-log', label: t('backoffice.nav.auditLog'), icon: 'checklist', hint: t('backoffice.navHints.auditLog') },
      ],
    });
  }

  return (
    <AdminShell
      brand={t('app.backofficeName')}
      groups={groups}
      environment={appConfig.environmentLabel}
      actions={<UserMenu rolesClaim={oidcSettings.rolesClaim} accountUrl={oidcSettings.authority ? oidcSettings.authority + '/account' : ''} />}
    >
      <Routes>
        <Route path="/" element={<Navigate to="/dashboard" replace />} />
        <Route
          path="/callback"
          element={
            auth.error ? (
              <RequireAuth>
                <Navigate to="/" replace />
              </RequireAuth>
            ) : auth.isAuthenticated ? (
              <Navigate to="/dashboard" replace />
            ) : (
              <Loading />
            )
          }
        />
        <Route path="/dashboard" element={<Staff><DashboardPage groups={groups} /></Staff>} />
        <Route path="/registry-reviews" element={<Staff><RegistryReviewsPage /></Staff>} />
        <Route path="/registry-reviews/:vehicleId" element={<Staff><RegistryReviewDetailPage /></Staff>} />
        <Route path="/registry-requests" element={<Staff><RegistryRequestsPage /></Staff>} />
        <Route path="/identity-verifications" element={<Staff><IdentityVerificationsPage /></Staff>} />
        <Route path="/person-registry" element={<Staff><PersonRegistryPage /></Staff>} />
        <Route path="/listings" element={<Staff><ListingsQueuePage /></Staff>} />
        <Route path="/listings/:listingId" element={<Staff><ListingReviewPage /></Staff>} />
        <Route path="/photo-reviews" element={<Staff><PhotoReviewsPage /></Staff>} />
        <Route path="/trust-seals" element={<Staff><SuspendedTrustSealsPage /></Staff>} />
        <Route path="/listing-questions" element={<Staff><ListingQuestionsReviewPage /></Staff>} />
        <Route path="/tive-cards" element={<Staff><TiveCardsPage /></Staff>} />
        <Route path="/tive-cards/:cardId" element={<Staff><TiveReviewPage /></Staff>} />
        <Route path="/appointments" element={<Staff><AppointmentsQueuePage /></Staff>} />
        <Route path="/transfers" element={<Staff><TransfersQueuePage /></Staff>} />
        <Route path="/transfers/:transferId/case" element={<Staff><NotaryCaseDetailPage /></Staff>} />
        <Route path="/notary-settings" element={<Staff><NotarySettingsPage /></Staff>} />
        <Route path="/safe-points" element={<Staff><SafePointsPage /></Staff>} />
        <Route path="/payments" element={<Staff><PaymentsPage canRefund={isAdmin} /></Staff>} />
        <Route path="/accesorios" element={<Staff><PartsAdminPage isAdmin={isAdmin} /></Staff>} />
        <Route path="/servicios" element={<Staff><ServicesAdminPage isAdmin={isAdmin} /></Staff>} />
        <Route path="/verifications" element={<Staff><VerificationOrdersPage /></Staff>} />
        <Route path="/verifications/:id" element={<Staff><VerificationOrderDetailPage canRefund={isAdmin} /></Staff>} />
        <Route path="/whatsapp" element={<Staff><WhatsAppPage /></Staff>} />
        <Route path="/assisted-sales" element={<Staff><AssistedSalesPage /></Staff>} />
        <Route path="/gama-alta" element={<Staff><HighEndAdminPage isAdmin={isAdmin} /></Staff>} />
        <Route path="/assisted-sales/:id" element={<Staff><AssistedSaleDetailPage isAdmin={isAdmin} /></Staff>} />
        <Route path="/integrations/omniabrain" element={<Staff><OmniaBrainPage isAdmin={isAdmin} /></Staff>} />
        <Route path="/whatsapp/:id" element={<Staff><WhatsAppPage /></Staff>} />
        <Route path="/social-posts" element={<Staff><SocialPostsPage /></Staff>} />
        <Route path="/social-posts/:id" element={<Staff><SocialPostDetailPage /></Staff>} />
        <Route path="/social-videos" element={<Staff><SocialVideosPage /></Staff>} />
        <Route path="/social-videos/:id" element={<Staff><SocialVideoDetailPage /></Staff>} />
        <Route path="/financing/banks" element={<Staff><BanksPage canEdit={isAdmin} /></Staff>} />
        <Route path="/financing/credit-applications" element={<Staff><CreditApplicationsPage /></Staff>} />
        <Route path="/financing/settlements" element={<Staff><FinancingSettlementsPage isAdmin={isAdmin} /></Staff>} />
        <Route path="/exchange-rates" element={<Staff><ExchangeRatesPage /></Staff>} />
        <Route path="/coverage/quotes" element={<Staff><InsuranceQuotesPage /></Staff>} />
        <Route path="/coverage/quotes/:id" element={<Staff><InsuranceQuoteDetailPage /></Staff>} />
        <Route path="/coverage/requests" element={<Staff><CoverageRequestsPage /></Staff>} />
        <Route path="/coverage/requests/:id" element={<Staff><CoverageRequestDetailPage /></Staff>} />
        <Route path="/coverage/claims" element={<Staff><CoverageClaimsPage /></Staff>} />
        <Route path="/coverage/claims/:id" element={<Staff><CoverageClaimDetailPage /></Staff>} />
        <Route path="/coverage/included" element={<Staff><IncludedWarrantiesPage /></Staff>} />
        <Route path="/coverage/reconciliation" element={<Staff><ReconciliationPage canEdit /></Staff>} />
        <Route path="/coverage/partners" element={<Staff><CoveragePartnersPage canEdit={isAdmin} /></Staff>} />
        <Route path="/garage" element={<Staff><GaragePage /></Staff>} />
        <Route
          path="/photo-protocol"
          element={
            <RequireRole anyOf={ADMIN_ROLES} rolesClaim={oidcSettings.rolesClaim}>
              <PhotoProtocolPage />
            </RequireRole>
          }
        />
        <Route path="/notaries" element={<Admin><NotariesPage /></Admin>} />
        <Route path="/notaries/:applicationId" element={<Admin><NotaryDetailPage /></Admin>} />
        <Route path="/inspections" element={<Staff><InspectionsPage /></Staff>} />
        <Route path="/inspections/:inspectionId" element={<Staff><InspectionReviewPage /></Staff>} />
        <Route path="/partners" element={<Admin><PartnersPage /></Admin>} />
        <Route path="/audit-log" element={<Admin><AuditLogPage /></Admin>} />
        <Route path="/partners/:partnerId" element={<Admin><PartnerDetailPage /></Admin>} />
        <Route path="/checklist" element={<Admin><ChecklistPage /></Admin>} />
        <Route path="/pricing/inferences" element={<Staff><PricingInferencesPage /></Staff>} />
        <Route path="/pricing/fiscal-value" element={<Staff><FiscalStatsPage /></Staff>} />
        <Route path="/pricing/bluebook" element={<Staff><BluebookCoveragePage canRun={isAdmin} /></Staff>} />
        <Route path="/pricing/reference-prices" element={<Admin><ReferencePricesPage /></Admin>} />
        <Route path="/pricing/running-costs" element={<Admin><RunningCostsPage /></Admin>} />
        <Route path="/catalog" element={<Admin><CatalogPage /></Admin>} />
        <Route path="/catalog/pending" element={<Admin><CatalogPendingPage /></Admin>} />
        <Route path="/catalog/obd-codes" element={<Admin><DtcCodesPage /></Admin>} />
        <Route path="*" element={<Navigate to="/dashboard" replace />} />
      </Routes>
    </AdminShell>
  );
}
