import { Navigate, useParams } from 'react-router-dom';
import { carrosSearchHref } from '../../seo';

/**
 * /carros, /carros/:marca, /carros/:marca/:modelo y /carros/provincia/:provincia (add-seo-portal): quien llega desde
 * un buscador ve la busqueda con el mismo filtro que la pagina indexada.
 */
export function CarrosRedirect() {
  const params = useParams();
  const rest = params['*'] ?? '';
  return <Navigate replace to={carrosSearchHref(rest.split('/'))} />;
}
