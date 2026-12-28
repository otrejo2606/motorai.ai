import { useEffect } from 'react';

const WRAP = '.m-table-wrap';

/** Marca un contenedor de tabla según si desborda a lo ancho y hacia qué lado queda contenido por ver. */
export function markScrollRegion(wrap: HTMLElement, fallbackLabel: string): void {
  const overflows = wrap.scrollWidth > wrap.clientWidth + 1;
  wrap.classList.toggle('m-table-wrap--overflow', overflows);
  if (!overflows) {
    if (wrap.dataset.mScroll === '1') {
      wrap.removeAttribute('tabindex');
      wrap.removeAttribute('role');
      wrap.removeAttribute('aria-label');
      delete wrap.dataset.mScroll;
    }
    wrap.classList.remove('m-table-wrap--more-left', 'm-table-wrap--more-right');
    return;
  }
  // Región enfocable: con teclado se desplaza con las flechas (WCAG 2.1.1) y el lector la anuncia con su nombre.
  if (!wrap.hasAttribute('tabindex')) {
    wrap.setAttribute('tabindex', '0');
    wrap.dataset.mScroll = '1';
  }
  if (!wrap.hasAttribute('role')) wrap.setAttribute('role', 'region');
  if (!wrap.hasAttribute('aria-label') && !wrap.hasAttribute('aria-labelledby')) {
    const caption = wrap.querySelector('caption')?.textContent?.trim();
    wrap.setAttribute('aria-label', caption ? caption + ' · ' + fallbackLabel : fallbackLabel);
  }
  wrap.classList.toggle('m-table-wrap--more-left', wrap.scrollLeft > 1);
  wrap.classList.toggle('m-table-wrap--more-right', wrap.scrollLeft + wrap.clientWidth < wrap.scrollWidth - 1);
}

/**
 * Hace accesibles todas las tablas anchas (.m-table-wrap) del armazón sin tocar cada pantalla: cuando una desborda
 * se vuelve una región enfocable con nombre y muestra una sombra en el lado donde queda contenido por ver.
 */
export function useScrollableRegions(label: string): void {
  useEffect(() => {
    if (typeof document === 'undefined' || typeof MutationObserver === 'undefined') return undefined;
    let frame = 0;
    const scan = () => {
      frame = 0;
      document.querySelectorAll<HTMLElement>(WRAP).forEach((wrap) => markScrollRegion(wrap, label));
    };
    const schedule = () => {
      if (frame) return;
      frame = window.requestAnimationFrame(scan);
    };
    const onScroll = (event: Event) => {
      const target = event.target;
      if (target instanceof HTMLElement && target.matches(WRAP)) markScrollRegion(target, label);
    };
    const observer = new MutationObserver(schedule);
    observer.observe(document.body, { childList: true, subtree: true });
    window.addEventListener('resize', schedule);
    document.addEventListener('scroll', onScroll, true);
    schedule();
    return () => {
      observer.disconnect();
      window.removeEventListener('resize', schedule);
      document.removeEventListener('scroll', onScroll, true);
      if (frame) window.cancelAnimationFrame(frame);
    };
  }, [label]);
}
