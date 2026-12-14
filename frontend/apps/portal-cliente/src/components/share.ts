// Enlaces para compartir un anuncio (add-promocion-redes, design D1). Instagram y TikTok no tienen enlace web para
// compartir: en el telefono los ofrece el menu nativo (navigator.share).

/** URL publica del anuncio; los robots de vista previa reciben su Open Graph desde nginx. */
export function listingShareUrl(origin: string, listingId: string): string {
  return origin.replace(/[/]+$/, '') + '/listings/' + encodeURIComponent(listingId);
}

export interface ShareLinks {
  url: string;
  text: string;
  whatsapp: string;
  facebook: string;
}

export function buildShareLinks(title: string, url: string): ShareLinks {
  const text = title.trim() ? title.trim() + ' — ' + url : url;
  return {
    url,
    text,
    whatsapp: 'https://wa.me/?text=' + encodeURIComponent(text),
    facebook: 'https://www.facebook.com/sharer/sharer.php?u=' + encodeURIComponent(url),
  };
}
