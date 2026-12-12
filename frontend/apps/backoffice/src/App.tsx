import type { ReactNode } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { AppShell, AuthButtons, Loading, RequireAuth, RequireRole, useRoles, type NavItem } from '@motoria/ui';
import { ADMIN_ROLES, STAFF_ROLES, oidcSettings } from './config';
import { RegistryReviewsPage } from './pages/RegistryReviewsPage';
import { RegistryReviewDetailPage } from './pages/RegistryReviewDetailPage';
import { RegistryRequestsPage } from './pages/RegistryRequestsPage';
import { IdentityVerificationsPage } from './pages/IdentityVerificationsPage';
import { PersonRegistryPage } from './pages/PersonRegistryPage';
import { ListingsQueuePage } from './pages/ListingsQueuePage';
import { PhotoProtocolPage } from './pages/PhotoProtocolPage';
import { PhotoReviewsPage } from './pages/PhotoReviewsPage';
import { NotariesPage } from './pages/NotariesPage';
import { NotaryDetailPage } from './pages/NotaryDetailPage';
import { SafePointsPage } from './pages/SafePointsPage';
import { AppointmentsQueuePage } from './pages/AppointmentsQueuePage';
import { TransfersQueuePage } from './pages/TransfersQueuePage';
import { InspectionsPage } from './pages/InspectionsPage';
import { InspectionReviewPage } from './pages/InspectionReviewPage';
import { PartnersPage } from './pages/PartnersPage';
import { PartnerDetailPage } from './pages/PartnerDetailPage';
import { ChecklistPage } from './pages/ChecklistPage';
import { PricingInferencesPage } from './pages/PricingInferencesPage';
import { ReferencePricesPage } from './pages/ReferencePricesPage';
import { RunningCostsPage } from './pages/RunningCostsPage';
import { CatalogPage } from './pages/CatalogPage';
import { CatalogPendingPage } from './pages/CatalogPendingPage';
import { PaymentsPage } from './pages/PaymentsPage';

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

  const nav: NavItem[] = [];
  if (STAFF_ROLES.some((role) => roles.includes(role))) {
    nav.push(
      { to: '/registry-reviews', label: t('backoffice.nav.registryReviews') },
      { to: '/registry-requests', label: t('backoffice.nav.registryRequests') },
      { to: '/identity-verifications', label: t('backoffice.nav.identity') },
      { to: '/person-registry', label: t('backoffice.nav.personRegistry') },
      { to: '/listings', label: t('backoffice.nav.listings') },
      { to: '/photo-reviews', label: t('backoffice.nav.photoReviews') },
      { to: '/inspections', label: t('backoffice.nav.inspections') },
      { to: '/appointments', label: t('backoffice.nav.appointments') },
      { to: '/transfers', label: t('backoffice.nav.transfers') },
      { to: '/safe-points', label: t('backoffice.nav.safePoints') },
      { to: '/pricing/inferences', label: t('backoffice.nav.pricingInferences') },
      { to: '/payments', label: t('backoffice.nav.payments') },
    );
  }
  if (isAdmin) {
    nav.push(
      { to: '/photo-protocol', label: t('backoffice.nav.photoProtocol') },
      { to: '/notaries', label: t('notary.nav.backoffice') },
      { to: '/partners', label: t('backoffice.nav.partners') },
      { to: '/checklist', label: t('backoffice.nav.checklist') },
      { to: '/pricing/reference-prices', label: t('backoffice.nav.referencePrices') },
      { to: '/pricing/running-costs', label: t('backoffice.nav.runningCosts') },
      { to: '/catalog', label: t('catalog.nav.catalog') },
      { to: '/catalog/pending', label: t('catalog.nav.pending') },
    );
  }

  return (
    <AppShell brand={t('app.backofficeName')} nav={nav} actions={<AuthButtons />}>
      <Routes>
        <Route path="/" element={<Navigate to="/registry-reviews" replace />} />
        <Route
          path="/callback"
          element={
            auth.error ? (
              <RequireAuth>
                <Navigate to="/" replace />
              </RequireAuth>
            ) : auth.isAuthenticated ? (
              <Navigate to="/registry-reviews" replace />
            ) : (
              <Loading />
            )
          }
        />
        <Route path="/registry-reviews" element={<Staff><RegistryReviewsPage /></Staff>} />
        <Route path="/registry-reviews/:vehicleId" element={<Staff><RegistryReviewDetailPage /></Staff>} />
        <Route path="/registry-requests" element={<Staff><RegistryRequestsPage /></Staff>} />
        <Route path="/identity-verifications" element={<Staff><IdentityVerificationsPage /></Staff>} />
        <Route path="/person-registry" element={<Staff><PersonRegistryPage /></Staff>} />
        <Route path="/listings" element={<Staff><ListingsQueuePage /></Staff>} />
        <Route path="/photo-reviews" element={<Staff><PhotoReviewsPage /></Staff>} />
        <Route path="/appointments" element={<Staff><AppointmentsQueuePage /></Staff>} />
        <Route path="/transfers" element={<Staff><TransfersQueuePage /></Staff>} />
        <Route path="/safe-points" element={<Staff><SafePointsPage /></Staff>} />
        <Route path="/payments" element={<Staff><PaymentsPage canRefund={isAdmin} /></Staff>} />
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
        <Route path="/partners/:partnerId" element={<Admin><PartnerDetailPage /></Admin>} />
        <Route path="/checklist" element={<Admin><ChecklistPage /></Admin>} />
        <Route path="/pricing/inferences" element={<Staff><PricingInferencesPage /></Staff>} />
        <Route path="/pricing/reference-prices" element={<Admin><ReferencePricesPage /></Admin>} />
        <Route path="/pricing/running-costs" element={<Admin><RunningCostsPage /></Admin>} />
        <Route path="/catalog" element={<Admin><CatalogPage /></Admin>} />
        <Route path="/catalog/pending" element={<Admin><CatalogPendingPage /></Admin>} />
        <Route path="*" element={<Navigate to="/registry-reviews" replace />} />
      </Routes>
    </AppShell>
  );
}
