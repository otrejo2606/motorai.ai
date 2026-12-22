// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../packages/i18n/src/locales/es';
import { en } from '../../../../packages/i18n/src/locales/en';
import { PrivacyPage, TermsPage } from './LegalPages';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(cleanup);

describe('documentos legales del portal', () => {
  it('la política de privacidad va marcada como borrador y nombra los derechos de la Ley 8968', () => {
    render(
      <MemoryRouter>
        <PrivacyPage privacyEmail="privacidad@motoria.example" />
      </MemoryRouter>,
    );
    expect(screen.getByText('Borrador pendiente de revisión legal')).toBeTruthy();
    const text = document.body.textContent ?? '';
    expect(text).toMatch(/acceso a sus datos, su rectificación.*y su supresión/);
    expect(text).toContain('Ley 8968');
    expect(screen.getByRole('link', { name: 'privacidad@motoria.example' })).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Términos y condiciones' }).getAttribute('href')).toBe('/terminos');
  });

  it('los términos van marcados como borrador y no prometen «sin accidentes»', () => {
    render(
      <MemoryRouter>
        <TermsPage privacyEmail="" />
      </MemoryRouter>,
    );
    expect(screen.getByTestId('legal-draft')).toBeTruthy();
    expect(document.body.textContent ?? '').toContain('Motoria no afirma que un vehículo no haya tenido accidentes');
  });

  it('los textos no tutean, no citan decretos y ES y EN tienen las mismas secciones', () => {
    const all = JSON.stringify(es.legal);
    expect(all).not.toMatch(/\b(tú|tu cuenta|tus datos|puedes|quieres|vos|tenés|podés)\b/i);
    expect(all).not.toMatch(/decreto|reglamento n|PRODHAB|ISO ?27001|GDPR/i);
    expect(en.legal.privacy.sections.length).toBe(es.legal.privacy.sections.length);
    expect(en.legal.terms.sections.length).toBe(es.legal.terms.sections.length);
  });
});
