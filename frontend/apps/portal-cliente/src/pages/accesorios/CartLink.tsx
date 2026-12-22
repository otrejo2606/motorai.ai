import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useCart } from '@motoria/api';

/** Enlace al carrito con la cantidad de productos. */
export function CartLink() {
  const { t } = useTranslation();
  const cart = useCart();
  return (
    <div className="m-parts-cartlink">
      <Link to="/accesorios/pedidos" className="m-btn m-btn--secondary m-btn--pill">
        {t('parts.navOrders')}
      </Link>
      <Link to="/accesorios/carrito" className="m-btn m-btn--primary m-btn--pill">
        {t('parts.navCart')}
        {cart.length > 0 ? <span className="m-parts-cartlink__count">{cart.length}</span> : null}
      </Link>
    </div>
  );
}
