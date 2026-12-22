import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { useFavoriteIds, useToggleFavorite } from '@motoria/api';
import { setPendingAction, takePendingAction, useErrorMessage, useSignIn } from '@motoria/ui';
import '../pages/market/market.css';

function HeartIcon({ filled }: { filled: boolean }) {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill={filled ? 'currentColor' : 'none'} stroke="currentColor" strokeWidth="2" strokeLinejoin="round" aria-hidden="true" focusable="false">
      <path d="M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z" />
    </svg>
  );
}

/** Tiempo que el aviso de error queda visible antes de cerrarse solo. */
export const FAVORITE_ERROR_TIMEOUT_MS = 6000;

const PENDING_FAVORITE = 'favorite';

/**
 * Corazon de favoritos (add-captacion-mercado, design D3). Con sesion, guarda o quita; el estado sale de
 * GET /me/favorites/ids. Sin sesion, el clic lleva a iniciar sesion y vuelve a la misma pagina.
 * Si la peticion falla, el corazon vuelve a su estado (actualizacion optimista revertida) y se muestra un aviso
 * con role="alert" que explica el motivo (errors.CODIGO) y se cierra solo a los pocos segundos.
 */
export function FavoriteButton({ listingId, name, compact = false }: { listingId: string; name: string; compact?: boolean }) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const ids = useFavoriteIds(auth.isAuthenticated);
  const toggle = useToggleFavorite();
  const errorMessage = useErrorMessage();
  const [failure, setFailure] = useState<string | null>(null);
  const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);

  useEffect(() => () => clearTimeout(timer.current), []);

  const dismiss = () => {
    clearTimeout(timer.current);
    setFailure(null);
  };

  const onToggle = () => {
    const favorite = !saved;
    dismiss();
    toggle.mutate(
      { listingId, favorite },
      {
        onError: (error) => {
          const reason = errorMessage(error);
          setFailure(t(favorite ? 'market.favorites.saveFailed' : 'market.favorites.removeFailed', { reason }));
          clearTimeout(timer.current);
          timer.current = setTimeout(() => setFailure(null), FAVORITE_ERROR_TIMEOUT_MS);
        },
      },
    );
  };
  const saved = auth.isAuthenticated && (ids.data ?? []).includes(listingId);

  // Al volver de iniciar sesión se retoma el «Guardar» que la persona pulsó sin sesión (una sola vez).
  const idsReady = auth.isAuthenticated && ids.data !== undefined;
  useEffect(() => {
    if (!idsReady) return;
    if (takePendingAction(PENDING_FAVORITE, listingId) && !saved) onToggle();
    // Solo al quedar lista la sesión y la lista de favoritos.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [idsReady, listingId]);
  const className = 'm-fav' + (saved ? ' m-fav--on' : '') + (compact ? ' m-fav--compact' : '');

  if (!auth.isAuthenticated) {
    return (
      <button type="button" className={className} aria-label={t('market.favorites.signInToSave', { name })}
        onClick={() => {
          setPendingAction(PENDING_FAVORITE, listingId);
          signIn();
        }}
      >
        <HeartIcon filled={false} />
        {compact ? null : <span>{t('market.favorites.save')}</span>}
      </button>
    );
  }

  return (
    <span className="m-fav-wrap">
      <button
        type="button"
        className={className}
        aria-pressed={saved}
        aria-label={(saved ? t('market.favorites.remove') : t('market.favorites.add')) + ': ' + name}
        disabled={ids.isLoading}
        onClick={onToggle}
      >
        <HeartIcon filled={saved} />
        {compact ? null : <span>{saved ? t('market.favorites.saved') : t('market.favorites.save')}</span>}
      </button>
      {failure ? (
        <span className="m-fav__error" role="alert">
          <span>{failure}</span>
          <button type="button" className="m-fav__error-close" aria-label={t('market.favorites.dismissError')} onClick={dismiss}>
            <span aria-hidden="true">×</span>
          </button>
        </span>
      ) : null}
    </span>
  );
}
