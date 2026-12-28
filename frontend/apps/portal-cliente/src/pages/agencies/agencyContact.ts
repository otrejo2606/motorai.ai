// CTA de la pagina «Agencias» (add-plan-maestro-comercial D5): correo configurado, si no el WhatsApp de Motoria, si no
// la publicacion como agencia.

export type AgencyContact = { kind: 'email' | 'whatsapp' | 'sell'; href: string };

export function agencyContact(email: string | null | undefined, whatsappNumber: string, message: string): AgencyContact {
  const mail = (email ?? '').trim();
  if (/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(mail)) {
    return { kind: 'email', href: 'mailto:' + mail + '?subject=' + encodeURIComponent(message) };
  }
  const digits = whatsappNumber.replace(/\D/g, '');
  if (digits.length >= 8) {
    return { kind: 'whatsapp', href: 'https://wa.me/' + digits + '?text=' + encodeURIComponent(message) };
  }
  return { kind: 'sell', href: '/sell' };
}
