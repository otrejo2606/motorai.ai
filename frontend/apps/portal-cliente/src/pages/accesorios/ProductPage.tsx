import { Fragment, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { addToCart, deliveryOptionsOf, partsHref, useCart, usePartsCategories, usePartsProduct } from '@motoria/api';
import { ErrorAlert, Loading, useBreadcrumbs } from '@motoria/ui';
import { usePageMeta, metaDescription } from '../../seo';
import { CartLink } from './CartLink';
import {
  BrandMark,
  CategoryIcon,
  ConditionBadge,
  LegalNote,
  fitText,
  useCategoryName,
  usePartsFormat,
  warrantyText,
} from './partsUi';
import { InstallOffer } from '../servicios/InstallOffer';
import './accesorios.css';

/** Ficha de un producto: fotos, características, compatibilidad, entrega, condición y política de devolución. */
export function ProductPage() {
  const { t, i18n } = useTranslation();
  const { id } = useParams();
  const [searchParams] = useSearchParams();
  const carId = searchParams.get('carro');
  const product = usePartsProduct(id ?? null, carId);
  const categories = usePartsCategories();
  const categoryName = useCategoryName();
  const format = usePartsFormat();
  const cart = useCart();
  const offer = product.data;
  const isTire = Boolean(offer?.tireSize);
  const [quantity, setQuantity] = useState<number | null>(null);
  const [install, setInstall] = useState<boolean | null>(null);
  const [alignment, setAlignment] = useState<boolean | null>(null);
  const [photo, setPhoto] = useState(0);
  usePageMeta(offer ? { title: offer.title + ' · Motoria', description: metaDescription(offer.description ?? offer.title) } : null);
  // Migas: Inicio › Accesorios y repuestos › [categoría madre] › categoría (con la medida y el carro) › producto.
  const crumbCategory = offer ? categories.data?.find((item) => item.code === offer.category) : undefined;
  const crumbParent = crumbCategory?.parentCode
    ? categories.data?.find((item) => item.code === crumbCategory.parentCode)
    : undefined;
  useBreadcrumbs(
    offer
      ? {
          items: [
            { label: t('crumbs.parts'), to: '/accesorios' },
            ...(crumbParent ? [{ label: categoryName(crumbParent), to: '/accesorios/' + crumbParent.code }] : []),
            {
              label: categoryName(crumbCategory, offer.categoryName),
              to: partsHref(offer.category, { size: offer.tireSize, car: carId }),
            },
            { label: offer.title },
          ],
        }
      : null,
  );

  if (product.isLoading) return <Loading />;
  if (product.error || !offer) return <ErrorAlert error={product.error} />;

  const category = categories.data?.find((item) => item.code === offer.category);
  const schema = category?.attributes.length
    ? category.attributes
    : categories.data?.find((item) => item.code === category?.parentCode)?.attributes ?? [];
  const qty = quantity ?? (isTire ? 4 : 1);
  const doInstall = install ?? (offer.installAtStore && isTire);
  const doAlign = alignment ?? (offer.installAtStore && isTire);
  const inCart = cart.some((entry) => entry.offerId === offer.id);
  const warranty = warrantyText(t, offer.warrantyMonths);
  const deliveries = deliveryOptionsOf(offer);

  return (
    <div className="m-parts">
      <div className="m-parts__head">
        <span />
        <CartLink />
      </div>
      <div className="m-parts-product">
        <div className="m-parts-product__gallery">
          <div className="m-parts-product__photo">
            {offer.photos[photo] ? (
              <img src={offer.photos[photo]} alt={offer.title} />
            ) : (
              <CategoryIcon icon={category?.icon ?? 'box'} size={140} />
            )}
          </div>
          {offer.photos.length > 1 ? (
            <div className="m-parts-product__thumbs">
              {offer.photos.map((url, index) => (
                <button key={url} type="button" aria-pressed={index === photo} onClick={() => setPhoto(index)}>
                  <img src={url} alt="" />
                </button>
              ))}
            </div>
          ) : null}
        </div>

        <div className="m-parts-product__info">
          <div className="m-parts-card__brand">
            <BrandMark name={offer.brandName} logoUrl={offer.brandLogoUrl} />
            <ConditionBadge condition={offer.condition} />
            {offer.sponsored ? <span className="m-parts-tag m-parts-tag--inline m-parts-tag--sponsored">{t('parts.card.sponsored')}</span> : null}
          </div>
          <h1 className="m-parts-product__title">{offer.title}</h1>
          {offer.compatible === true && !offer.universal ? <p className="m-parts-chip m-parts-chip--fit">✓ {t('parts.card.compatible')}</p> : null}
          {offer.compatible === false ? <p className="m-parts-card__nofit">{t('parts.card.notCompatible')}</p> : null}
          <p className="m-parts-product__price">
            {format.price(offer.price, offer.currency)} <small>{isTire ? t('parts.card.perTire') : t('parts.card.perUnit')}</small>
          </p>
          {offer.setPrice !== null ? (
            <p className="m-parts-card__set">
              {offer.setPriceMode === 'STORE' ? t('parts.card.setStore') : t('parts.card.setPartner')} <b>{format.price(offer.setPrice)}</b>
            </p>
          ) : null}
          <p className="m-parts__sub">
            {t('parts.product.store')} <b>{offer.storeName}</b> · {offer.canton}, {t('province.' + offer.province, offer.province)}
          </p>
          <p className="m-parts__sub">{t('parts.product.stock', { count: offer.stock })}</p>

          {offer.stock > 0 ? (
            <div className="m-parts-box m-parts-buy">
              <label className="m-parts-buy__qty">
                {t('parts.product.quantity')}
                <input
                  type="number"
                  min={1}
                  max={Math.min(20, offer.stock)}
                  value={qty}
                  onChange={(event) => setQuantity(Math.max(1, Math.min(20, offer.stock, Number(event.target.value) || 1)))}
                />
              </label>
              {offer.installAtStore ? (
                <label className="m-parts-filter__check">
                  <input type="checkbox" checked={doInstall} onChange={() => setInstall(!doInstall)} />
                  <span>{t('parts.product.install', { price: format.price(offer.installPrice) })}</span>
                </label>
              ) : null}
              {offer.installAtStore && isTire && doInstall ? (
                <label className="m-parts-filter__check">
                  <input type="checkbox" checked={doAlign} onChange={() => setAlignment(!doAlign)} />
                  <span>{t('parts.product.alignment', { price: format.price(offer.alignmentPrice) })}</span>
                </label>
              ) : null}
              <div className="m-parts-card__actions">
                <button
                  type="button"
                  className="m-btn m-btn--primary m-btn--pill"
                  onClick={() =>
                    addToCart({
                      offerId: offer.id,
                      storeId: offer.storeId,
                      storeName: offer.storeName,
                      title: offer.title,
                      price: offer.price,
                      quantity: qty,
                      install: doInstall,
                      alignment: doInstall && doAlign,
                    })
                  }
                >
                  {inCart ? t('parts.card.added') + ' ✓' : t('parts.product.addToCart')}
                </button>
                {inCart ? (
                  <Link className="m-btn m-btn--secondary m-btn--pill" to="/accesorios/carrito">
                    {t('parts.product.goToCart')}
                  </Link>
                ) : null}
              </div>
            </div>
          ) : (
            <p className="m-parts-card__out">{t('parts.card.outOfStock')}</p>
          )}
          {offer.stock > 0 ? <InstallOffer offerId={offer.id} quantity={qty} /> : null}

          <section className="m-parts-product__section">
            <h2>{t('parts.product.delivery')}</h2>
            <ul>
              {deliveries.map((option) => (
                <li key={option}>
                  {t('parts.deliveryOption.' + option)}
                  {option === 'STORE_INSTALL' && offer.installPrice > 0 ? ' · ' + format.price(offer.installPrice) : ''}
                  {option === 'SHIPPING' && offer.shippingPrice ? ' · ' + format.price(offer.shippingPrice) : ''}
                </li>
              ))}
            </ul>
            {deliveries.includes('PARTNER_WORKSHOP') ? <p className="m-parts__sub">{t('parts.product.partnerInstall')}</p> : null}
          </section>
        </div>
      </div>

      <div className="m-parts-product__details">
        <section className="m-parts-box">
          <h2>{t('parts.product.specs')}</h2>
          <dl className="m-parts-specs">
            {offer.tireSizeLabel ? (
              <>
                <dt>{t('parts.product.size')}</dt>
                <dd>{offer.tireSizeLabel}</dd>
              </>
            ) : null}
            {offer.loadIndex ? (
              <>
                <dt>{t('parts.product.loadIndex')}</dt>
                <dd>{offer.loadIndex}</dd>
              </>
            ) : null}
            {offer.speedIndex ? (
              <>
                <dt>{t('parts.product.speedIndex')}</dt>
                <dd>{offer.speedIndex}</dd>
              </>
            ) : null}
            {offer.usage ? (
              <>
                <dt>{t('parts.filters.usage')}</dt>
                <dd>{t('parts.usage.' + offer.usage)}</dd>
              </>
            ) : null}
            {offer.dotYear ? (
              <>
                <dt>{t('parts.product.dotYear')}</dt>
                <dd>{offer.dotYear}</dd>
              </>
            ) : null}
            {schema
              .filter((def) => offer.attributes[def.key] !== undefined)
              .map((def) => (
                <Fragment key={def.key}>
                  <dt>{i18n.language === 'en' ? def.labelEn : def.labelEs}</dt>
                  <dd>
                    {def.type === 'BOOLEAN'
                      ? t(offer.attributes[def.key] === 'true' ? 'parts.filters.yes' : 'parts.filters.no')
                      : offer.attributes[def.key] + (def.unit ? ' ' + def.unit : '')}
                  </dd>
                </Fragment>
              ))}
            {offer.sku ? (
              <>
                <dt>{t('parts.product.sku')}</dt>
                <dd>{offer.sku}</dd>
              </>
            ) : null}
            <dt>{t('parts.product.warranty')}</dt>
            <dd>{warranty ?? t('parts.product.warrantyNone')}</dd>
          </dl>
        </section>
        {!isTire ? (
          <section className="m-parts-box">
            <h2>{t('parts.product.compat')}</h2>
            {offer.universal ? (
              <p>{t('parts.product.compatUniversal')}</p>
            ) : (
              <ul>
                {offer.compat.map((fit) => (
                  <li key={fit.make + (fit.model ?? '') + (fit.from ?? '')}>{fitText(t, fit)}</li>
                ))}
              </ul>
            )}
          </section>
        ) : null}
        <section className="m-parts-box">
          <h2>{t('parts.product.conditionPolicy')}</h2>
          <p>
            <ConditionBadge condition={offer.condition} /> {t('parts.conditionHint.' + offer.condition)}
          </p>
          <h2>{t('parts.product.returns')}</h2>
          <p>{t('parts.product.returnPolicy')}</p>
        </section>
        {offer.description ? (
          <section className="m-parts-box">
            <h2>{t('parts.product.description')}</h2>
            <p className="m-parts-product__desc">{offer.description}</p>
          </section>
        ) : null}
      </div>
      <LegalNote />
    </div>
  );
}
