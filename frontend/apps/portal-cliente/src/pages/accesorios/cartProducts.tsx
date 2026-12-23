import { useTranslation } from 'react-i18next';
import { ApiError, type PartsOffer } from '@motoria/api';
import { Alert, Button } from '@motoria/ui';

// Estado de cada producto del carrito al consultarlo de nuevo (F15). Un fallo temporal (503, red, tiempo de espera)
// no es lo mismo que un producto retirado: el primero se reintenta y solo bloquea el pago; el segundo se quita.

export type CartProductState = 'loading' | 'failed' | 'gone' | 'ok';

interface ProductQuery {
  data?: PartsOffer;
  error: unknown;
  isLoading: boolean;
  isFetching: boolean;
  refetch: () => unknown;
}

/** El servidor dice que el producto ya no existe (404/410): no tiene sentido reintentar. */
function isGone(error: unknown): boolean {
  return error instanceof ApiError && (error.status === 404 || error.status === 410);
}

export function cartProductState(query: Pick<ProductQuery, 'data' | 'error' | 'isLoading'>): CartProductState {
  if (query.data) return query.data.status === 'ACTIVE' ? 'ok' : 'gone';
  if (query.isLoading) return 'loading';
  if (query.error) return isGone(query.error) ? 'gone' : 'failed';
  return 'loading';
}

/** Aviso con «Reintentar» para las consultas que fallaron; nada si no falló ninguna. */
export function CartProductsRetry({ products }: { products: ProductQuery[] }) {
  const { t } = useTranslation();
  const failed = products.filter((query) => cartProductState(query) === 'failed');
  if (failed.length === 0) return null;
  return (
    <Alert tone="error" title={t('parts.cart.loadFailed', { count: failed.length })}>
      <p>{t('parts.cart.loadFailedHint')}</p>
      <Button variant="secondary" loading={failed.some((query) => query.isFetching)} onClick={() => failed.forEach((query) => void query.refetch())}>
        {t('parts.cart.retry')}
      </Button>
    </Alert>
  );
}
