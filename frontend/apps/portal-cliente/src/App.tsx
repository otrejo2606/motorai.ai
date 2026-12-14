import { Link, Navigate, Route, Routes } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { AppShell, AuthButtons, Loading, RequireAuth, RequireRole, useRoles, type NavItem } from '@motoria/ui';
import { PARTNER_ROLES, SELLER_ROLES, oidcSettings } from './config';
import { SearchPage } from './pages/search/SearchPage';
import { HomePage } from './pages/home/HomePage';
import { PaymentPage } from './pages/payments/PaymentPage';
import { SiteFooter } from './components/SiteFooter';
import { CertificationPage } from './pages/certify/CertificationPage';
import { InspectionReportPage } from './pages/certify/InspectionReportPage';
import { PartnerApplyPage } from './pages/partner/PartnerApplyPage';
import { PartnerAppointmentsPage } from './pages/partner/PartnerAppointmentsPage';
import { PartnerCapturePage } from './pages/partner/PartnerCapturePage';
import { ListingDetailPage } from './pages/ListingDetailPage';
import { MyListingsPage } from './pages/MyListingsPage';
import { PromotePage } from './pages/promote/PromotePage';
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
    { to: '/search', label: t('nav.buy') },
    { to: '/compare', label: t('nav.compare') },
    { to: '/assistant', label: t('nav.assistant') },
  ];
  const account: NavItem[] = [];
  if (isSeller) {
    account.push({ to: '/my-listings', label: t('nav.myListings') });
  }
  if (auth.isAuthenticated) {
    account.push(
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
    account.push({ to: '/partner', label: t('nav.partnerPortal') });
  }
  // «Vender» siempre visible: sin sesion o sin rol, /sell explica como empezar (RequireRole).
  const cta = (
    <Link className="m-btn m-btn--accent m-btn--pill m-nav__cta" to="/sell">
      {t('nav.sellCta')}
    </Link>
  );

  return (
    <AppShell
      brand={t('app.portalName')}
      nav={nav}
      cta={cta}
      accountNav={account}
      footer={<SiteFooter />}
      actions={<AuthButtons allowSignUp />}
    >
      <Routes>
        <Route path="/" element={<HomePage />} />
        <Route path="/search" element={<SearchPage />} />
        <Route path="/listings/:id" element={<ListingDetailPage />} />
        <Route path="/compare" element={<ComparePage />} />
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
