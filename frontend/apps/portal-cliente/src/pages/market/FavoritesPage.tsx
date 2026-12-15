import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useFavorites } from '@motoria/api';
import { EmptyState, ErrorAlert, Loading, PageTitle, Pagination } from '@motoria/ui';
import { ListingCard } from '../../components/ListingCard';
import '../search/search.css';

/** Mis favoritos (add-captacion-mercado, design D3). Si un favorito baja de precio, llega un aviso. */
export function FavoritesPage() {
  const { t } = useTranslation();
  const [page, setPage] = useState(0);
  const favorites = useFavorites(page);
  const items = favorites.data?.items ?? [];
  return (
    <>
      <PageTitle subtitle={t('market.favorites.subtitle')}>{t('market.favorites.title')}</PageTitle>
      {favorites.isLoading ? <Loading /> : null}
      <ErrorAlert error={favorites.error} />
      {favorites.data && items.length === 0 ? (
        <EmptyState>
          {t('market.favorites.empty')} <Link to="/search">{t('market.alerts.goSearch')}</Link>
        </EmptyState>
      ) : null}
      {items.length > 0 ? (
        <div className="m-search-grid">
          {items.map((listing) => (
            <ListingCard key={listing.id} listing={listing} />
          ))}
        </div>
      ) : null}
      {favorites.data && favorites.data.total > favorites.data.size ? (
        <Pagination page={favorites.data.page} size={favorites.data.size} total={favorites.data.total} onChange={setPage} />
      ) : null}
    </>
  );
}
