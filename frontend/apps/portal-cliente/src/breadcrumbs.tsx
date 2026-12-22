import { matchPath, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import type { TFunction } from 'i18next';
import { Breadcrumbs, applyBreadcrumbOverride, useBreadcrumbOverride, type Crumb } from '@motoria/ui';
import { serviceTabFromSlug } from '@motoria/api';
import { isPrivatePath, useJsonLd } from './seo';
import { RESTORE_SCROLL_STATE, searchBackHref } from './pages/search/searchReturn';
import { LANDING_SLUGS } from './pages/categorias/categoryLandings';

/**
 * Migas de pan del portal: cada ruta tiene su camino por defecto (después de «Inicio»; el último paso es la página
 * actual). Las páginas de detalle ponen el título real con useBreadcrumbs({ current }) cuando ya cargó, o el camino
 * completo con useBreadcrumbs({ items }) (búsqueda por marca, categoría de accesorios, ficha de colección). El inicio,
 * /callback y las rutas desconocidas no llevan migas.
 */
interface RouteCrumbs {
  path: string;
  crumbs: (t: TFunction, params: Record<string, string | undefined>) => Crumb[];
  /** Página pública indexable: lleva JSON-LD BreadcrumbList (si además no es un área privada). */
  seo?: boolean;
}

const enc = (value: string | undefined) => encodeURIComponent(value ?? '');

const buy = (t: TFunction): Crumb => ({ label: t('crumbs.buy') });
const account = (t: TFunction): Crumb => ({ label: t('crumbs.account') });
const parts = (t: TFunction): Crumb => ({ label: t('crumbs.parts'), to: '/accesorios' });
const services = (t: TFunction): Crumb => ({ label: t('carServices.crumbs.services'), to: '/servicios' });
const myListings = (t: TFunction): Crumb => ({ label: t('nav.myListings'), to: '/my-listings' });
const notaryCases = (t: TFunction): Crumb => ({ label: t('crumbs.notaryCases'), to: '/notary/cases' });

/**
 * «Buscar» desde una ficha: el mismo destino que «Volver a la búsqueda» (searchReturn): la última búsqueda de esta
 * pestaña con sus filtros y página, y la búsqueda recupera la posición en la lista.
 */
export const searchCrumb = (t: TFunction): Crumb => ({
  label: t('crumbs.search'),
  to: searchBackHref(),
  state: { ...RESTORE_SCROLL_STATE },
});

export const ROUTE_CRUMBS: RouteCrumbs[] = [
  { path: '/search', seo: true, crumbs: (t) => [buy(t), { label: t('crumbs.search') }] },
  { path: '/gama-alta', seo: true, crumbs: (t) => [buy(t), { label: t('crumbs.highEnd') }] },
  // add-portadas-categorias: Inicio › Comprar › Motos (y las demás portadas).
  ...LANDING_SLUGS.map(
    (slug): RouteCrumbs => ({ path: '/' + slug, seo: true, crumbs: (t) => [buy(t), { label: t('landing.' + slug + '.name') }] }),
  ),
  { path: '/compare', crumbs: (t) => [buy(t), { label: t('crumbs.compare') }] },
  // add-bluebook: la página pone el camino completo (marca, modelo y año) cuando hay selección.
  { path: '/guia-de-precios', seo: true, crumbs: (t) => [{ label: t('bluebook.crumb') }] },
  { path: '/guia-de-precios/:marca/:modelo', seo: true, crumbs: (t) => [{ label: t('bluebook.crumb'), to: '/guia-de-precios' }] },
  { path: '/guia-de-precios/:marca/:modelo/:anio', seo: true, crumbs: (t) => [{ label: t('bluebook.crumb'), to: '/guia-de-precios' }] },
  { path: '/assistant', crumbs: (t) => [buy(t), { label: t('crumbs.assistant') }] },
  { path: '/agencias', seo: true, crumbs: (t) => [buy(t), { label: t('crumbs.agencies') }] },
  {
    path: '/listings/:id',
    seo: true,
    crumbs: (t) => [buy(t), searchCrumb(t), { label: t('crumbs.listing') }],
  },
  {
    path: '/listings/:id/financing',
    crumbs: (t, { id }) => [
      buy(t),
      searchCrumb(t),
      { label: t('crumbs.listing'), to: '/listings/' + enc(id) },
      { label: t('crumbs.financing') },
    ],
  },
  { path: '/listings/:id/certification', crumbs: (t) => [account(t), myListings(t), { label: t('crumbs.certification') }] },
  { path: '/financiamiento', seo: true, crumbs: (t) => [{ label: t('crumbs.financing') }] },
  { path: '/sell', crumbs: (t) => [{ label: t('crumbs.sell') }] },
  { path: '/verificar', seo: true, crumbs: (t) => [{ label: t('crumbs.verify') }] },
  { path: '/informe/:token', crumbs: (t) => [{ label: t('crumbs.verify'), to: '/verificar' }, { label: t('crumbs.sharedReport') }] },
  { path: '/consejos-seguridad', seo: true, crumbs: (t) => [{ label: t('crumbs.safetyTips') }] },
  { path: '/ubicacion', crumbs: (t) => [{ label: t('crumbs.locationPrivacy') }] },
  { path: '/eliminar-mis-datos', crumbs: (t) => [{ label: t('crumbs.dataDeletion') }] },
  { path: '/privacidad', crumbs: (t) => [{ label: t('legal.links.privacy') }] },
  { path: '/terminos', crumbs: (t) => [{ label: t('legal.links.terms') }] },
  { path: '/availability/:token', crumbs: (t) => [{ label: t('crumbs.availability') }] },
  { path: '/inspections/:id/report', crumbs: (t) => [{ label: t('crumbs.inspectionReport') }] },
  // Accesorios y repuestos (add-marketplace-accesorios).
  { path: '/accesorios', seo: true, crumbs: (t) => [{ label: t('crumbs.parts') }] },
  { path: '/accesorios/buscar', seo: true, crumbs: (t) => [parts(t), { label: t('crumbs.partsSearch') }] },
  { path: '/accesorios/para-su-carro', seo: true, crumbs: (t) => [parts(t), { label: t('crumbs.partsForVehicle') }] },
  { path: '/accesorios/producto/:id', seo: true, crumbs: (t) => [parts(t), { label: t('crumbs.partsProduct') }] },
  { path: '/accesorios/carrito', crumbs: (t) => [parts(t), { label: t('crumbs.partsCart') }] },
  { path: '/accesorios/pedidos', crumbs: (t) => [account(t), { label: t('crumbs.partsOrders') }] },
  { path: '/accesorios/:category', seo: true, crumbs: (t) => [parts(t), { label: t('crumbs.partsCategory') }] },
  // Servicios para su carro (add-servicios-carro).
  { path: '/servicios', seo: true, crumbs: (t) => [{ label: t('carServices.crumbs.services') }] },
  { path: '/servicios/cotizar', crumbs: (t) => [services(t), { label: t('carServices.crumbs.quote') }] },
  { path: '/servicios/servicio/:id', seo: true, crumbs: (t) => [services(t), { label: t('carServices.crumbs.detail') }] },
  { path: '/servicios/pack/:id', seo: true, crumbs: (t) => [services(t), { label: t('carServices.crumbs.pack') }] },
  {
    path: '/servicios/:category',
    seo: true,
    crumbs: (t, params) => {
      const tab = serviceTabFromSlug(params.category ?? '');
      return [services(t), { label: tab ? t('carServices.category.' + tab) : t('carServices.crumbs.services') }];
    },
  },
  { path: '/mis-servicios', crumbs: (t) => [account(t), { label: t('carServices.crumbs.mine') }] },
  {
    path: '/mis-servicios/cotizaciones/:id',
    crumbs: (t) => [account(t), { label: t('carServices.crumbs.mine'), to: '/mis-servicios' }, { label: t('carServices.crumbs.compare') }],
  },
  { path: '/tienda', crumbs: (t) => [{ label: t('crumbs.store') }] },
  { path: '/tienda/solicitud', crumbs: (t) => [parts(t), { label: t('crumbs.storeApply') }] },
  // Mi cuenta: «Mi cuenta» es un rótulo (no hay página propia; los enlaces viven en el menú de la cuenta).
  { path: '/mi-garaje', crumbs: (t) => [account(t), { label: t('nav.myGarage') }] },
  { path: '/favorites', crumbs: (t) => [account(t), { label: t('nav.favorites') }] },
  { path: '/alerts', crumbs: (t) => [account(t), { label: t('nav.alerts') }] },
  { path: '/mis-verificaciones', crumbs: (t) => [account(t), { label: t('nav.myVerifications') }] },
  {
    path: '/mis-verificaciones/:orderId/informe',
    crumbs: (t) => [account(t), { label: t('nav.myVerifications'), to: '/mis-verificaciones' }, { label: t('crumbs.report') }],
  },
  { path: '/mis-respaldos', crumbs: (t) => [account(t), { label: t('nav.myCoverage') }] },
  { path: '/my-listings', crumbs: (t) => [account(t), { label: t('nav.myListings') }] },
  { path: '/my-listings/:listingId/promote', crumbs: (t) => [account(t), myListings(t), { label: t('crumbs.promote') }] },
  { path: '/my-listings/:listingId/stats', crumbs: (t) => [account(t), myListings(t), { label: t('crumbs.stats') }] },
  {
    path: '/my-listings/:listingId/venta-asistida',
    crumbs: (t) => [account(t), myListings(t), { label: t('crumbs.assistedSale') }],
  },
  { path: '/my-listings/:id/gama-alta', crumbs: (t) => [account(t), myListings(t), { label: t('crumbs.highEndSeller') }] },
  { path: '/dealer/import', crumbs: (t) => [account(t), myListings(t), { label: t('crumbs.dealerImport') }] },
  { path: '/my-appointments', crumbs: (t) => [account(t), { label: t('nav.myAppointments') }] },
  { path: '/my-transfers', crumbs: (t) => [account(t), { label: t('nav.myTransfers') }] },
  {
    path: '/transfers/:transferId/review',
    crumbs: (t) => [account(t), { label: t('nav.myTransfers'), to: '/my-transfers' }, { label: t('crumbs.transferReview') }],
  },
  { path: '/credit/profile', crumbs: (t) => [account(t), { label: t('nav.creditProfile') }] },
  { path: '/credit/applications', crumbs: (t) => [account(t), { label: t('nav.creditApplications') }] },
  { path: '/mis-pagos', crumbs: (t) => [account(t), { label: t('nav.myPayments') }] },
  {
    path: '/payments/:chargeId',
    crumbs: (t) => [account(t), { label: t('nav.myPayments'), to: '/mis-pagos' }, { label: t('crumbs.payment') }],
  },
  { path: '/notifications', crumbs: (t) => [account(t), { label: t('nav.notifications') }] },
  { path: '/profile', crumbs: (t) => [account(t), { label: t('nav.profile') }] },
  { path: '/identity', crumbs: (t) => [account(t), { label: t('nav.identity') }] },
  { path: '/consents', crumbs: (t) => [account(t), { label: t('nav.consents') }] },
  { path: '/referrals', crumbs: (t) => [account(t), { label: t('nav.referrals') }] },
  // Profesionales: banco, aliado, notario y tienda.
  { path: '/bank', crumbs: (t) => [{ label: t('crumbs.bank') }] },
  {
    path: '/bank/applications/:id',
    crumbs: (t) => [{ label: t('crumbs.bank'), to: '/bank' }, { label: t('crumbs.bankApplication') }],
  },
  { path: '/partners/apply', crumbs: (t) => [{ label: t('crumbs.partnerApply') }] },
  { path: '/partner', crumbs: (t) => [{ label: t('crumbs.partner') }] },
  { path: '/partner/servicios', crumbs: (t) => [{ label: t('crumbs.partner'), to: '/partner' }, { label: t('carServices.crumbs.partner') }] },
  {
    path: '/partner/inspections/:inspectionId',
    crumbs: (t) => [{ label: t('crumbs.partner'), to: '/partner' }, { label: t('crumbs.partnerInspection') }],
  },
  { path: '/notary', crumbs: (t) => [{ label: t('crumbs.notary') }] },
  {
    path: '/notary/transfers',
    crumbs: (t) => [{ label: t('crumbs.notary'), to: '/notary' }, { label: t('crumbs.notaryTransfers') }],
  },
  { path: '/notary/cases', crumbs: (t) => [{ label: t('crumbs.notary') }, { label: t('crumbs.notaryCases') }] },
  {
    path: '/notary/cases/:caseId',
    crumbs: (t) => [{ label: t('crumbs.notary') }, notaryCases(t), { label: t('crumbs.notaryCase') }],
  },
  { path: '/notary/templates', crumbs: (t) => [{ label: t('crumbs.notary') }, { label: t('crumbs.notaryTemplates') }] },
];

/** Camino por defecto de una ruta (sin «Inicio») y si es indexable; null sin migas. */
export function routeCrumbs(pathname: string, t: TFunction): { items: Crumb[]; seo: boolean } | null {
  for (const route of ROUTE_CRUMBS) {
    const match = matchPath({ path: route.path, end: true }, pathname);
    if (match) return { items: route.crumbs(t, match.params), seo: route.seo === true };
  }
  return null;
}

/** Datos estructurados BreadcrumbList: solo los pasos con enlace y la página actual, con URL absolutas. */
export function breadcrumbJsonLd(items: Crumb[], origin: string, currentPath: string) {
  const steps = items
    .map((item, index) => ({ item, last: index === items.length - 1 }))
    .filter(({ item, last }) => last || item.to);
  return {
    '@context': 'https://schema.org',
    '@type': 'BreadcrumbList',
    itemListElement: steps.map(({ item, last }, index) => ({
      '@type': 'ListItem',
      position: index + 1,
      name: item.label,
      item: origin + (last ? currentPath : (item.to ?? '').split('#')[0]),
    })),
  };
}

/**
 * Migas visibles arriba del contenido de cada página interna y, en las públicas indexables, su BreadcrumbList.
 * El JSON-LD es un bloque de datos (type="application/ld+json"): el navegador no lo ejecuta, así que no choca con la
 * CSP (script-src 'self'), igual que el de index.html.
 */
export function PortalBreadcrumbs() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const override = useBreadcrumbOverride();
  const route = routeCrumbs(pathname, t);
  const items = route ? [{ label: t('crumbs.home'), to: '/' }, ...applyBreadcrumbOverride(route.items, override)] : [];
  const indexable = route !== null && route.seo && !isPrivatePath(pathname);
  useJsonLd(
    'breadcrumbs',
    indexable && typeof window !== 'undefined' ? breadcrumbJsonLd(items, window.location.origin, pathname) : null,
  );
  if (!route) return null;
  return <Breadcrumbs items={items} />;
}
