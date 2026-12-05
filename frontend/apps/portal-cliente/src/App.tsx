import { Navigate, Route, Routes } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { AppShell, AuthButtons, Loading, RequireAuth, RequireRole, useRoles, type NavItem } from '@motoria/ui';
import { PARTNER_ROLES, SELLER_ROLES, oidcSettings } from './config';
import { SearchPage } from './pages/search/SearchPage';
import { CertificationPage } from './pages/certify/CertificationPage';
import { InspectionReportPage } from './pages/certify/InspectionReportPage';
import { PartnerApplyPage } from './pages/partner/PartnerApplyPage';
import { PartnerAppointmentsPage } from './pages/partner/PartnerAppointmentsPage';
import { PartnerCapturePage } from './pages/partner/PartnerCapturePage';
import { ListingDetailPage } from './pages/ListingDetailPage';
import { MyListingsPage } from './pages/MyListingsPage';
import { ProfilePage } from './pages/ProfilePage';
import { ConsentsPage } from './pages/ConsentsPage';
import { IdentityPage } from './pages/IdentityPage';
import { SellPage } from './pages/sell/SellPage';
import { NotaryApplicationPage } from './pages/notary/NotaryApplicationPage';
import { NotaryTransfersPage } from './pages/notary/NotaryTransfersPage';
import { MyAppointmentsPage } from './pages/appointments/MyAppointmentsPage';
import { MyTransfersPage } from './pages/appointments/MyTransfersPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { AssistantPage } from './pages/pricing/AssistantPage';
import { ComparePage } from './pages/pricing/ComparePage';

export function App() {
  const { t } = useTranslation();
  const auth = useAuth();
  const roles = useRoles(oidcSettings.rolesClaim);
  const isSeller = SELLER_ROLES.some((role) => roles.includes(role));
  const isPartner = PARTNER_ROLES.some((role) => roles.includes(role));

  const nav: NavItem[] = [
    { to: '/', label: t('nav.home'), end: true },
    { to: '/compare', label: t('nav.compare') },
    { to: '/assistant', label: t('nav.assistant') },
  ];
  if (isSeller) {
    nav.push({ to: '/sell', label: t('nav.sell') }, { to: '/my-listings', label: t('nav.myListings') });
  }
  if (auth.isAuthenticated) {
    nav.push(
      { to: '/my-appointments', label: t('nav.myAppointments') },
      { to: '/my-transfers', label: t('nav.myTransfers') },
      { to: '/profile', label: t('nav.profile') },
      { to: '/identity', label: t('nav.identity') },
      { to: '/consents', label: t('nav.consents') },
      { to: '/notary', label: t('notary.nav.portal') },
      { to: '/partners/apply', label: t('nav.partnerApply') },
    );
  }
  if (isPartner) {
    nav.push({ to: '/partner', label: t('nav.partnerPortal') });
  }

  return (
    <AppShell brand={t('app.portalName')} nav={nav} actions={<AuthButtons allowSignUp />}>
      <Routes>
        <Route path="/" element={<SearchPage />} />
        <Route path="/listings/:id" element={<ListingDetailPage />} />
        <Route path="/compare" element={<ComparePage />} />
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
        <Route
          path="/callback"
          element={
            auth.error ? (
              <RequireAuth>
                <Navigate to="/" replace />
              </RequireAuth>
            ) : auth.isAuthenticated ? (
              <Navigate to="/" replace />
            ) : (
              <Loading />
            )
          }
        />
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
    </AppShell>
  );
}
