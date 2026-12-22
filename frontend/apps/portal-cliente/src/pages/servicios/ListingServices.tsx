import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useListingServices } from '@motoria/api';
import { useServicesFormat } from './servicesUi';
import './servicios.css';

// «Póngale su toque» (add-servicios-carro): en la ficha de un anuncio publicado, hasta tres servicios (polarizado,
// PPF, detailing) con el precio para el tamaño de ese carro. Sin servicios publicados no se muestra nada.

export function ListingServices({ listingId }: { listingId: string }) {
  const { t } = useTranslation();
  const format = useServicesFormat();
  const suggestions = useListingServices(listingId);
  const data = suggestions.data;
  if (!data || data.services.length === 0) return null;
  const size = data.vehicle.size;
  const base = '?anuncio=' + encodeURIComponent(listingId);
  return (
    <section className="m-svc-teaser" aria-labelledby="svc-teaser">
      <header className="m-svc-teaser__head">
        <h2 id="svc-teaser">{t('carServices.listing.title')}</h2>
        <Link to={'/servicios' + base}>{t('carServices.listing.see')}</Link>
      </header>
      {size ? <p className="m-field__hint">{t('carServices.listing.subtitle', { size: t('carServices.size.' + size) })}</p> : null}
      <ul className="m-svc-teaser__list">
        {data.services.map((service) => (
          <li key={service.id}>
            <Link className="m-svc-teaser__item" to={'/servicios/servicio/' + encodeURIComponent(service.id) + base}>
              <small>{t('carServices.category.' + service.category)}</small>
              <b>{service.title}</b>
              <small>{service.partner?.name}</small>
              <b>{format.price(service.priceForSize ?? service.fromPrice)}</b>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}
