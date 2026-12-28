// @vitest-environment jsdom
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render } from '@testing-library/react';
import { initI18n } from '@motoria/i18n';
import { ErrorBoundary } from './components/errorBoundary';
import {
  configureErrorReporting,
  isChunkLoadError,
  redactPath,
  redactText,
  reportError,
  type ErrorReport,
} from './errorReporting';

const sent: Array<{ url: string; report: ErrorReport }> = [];
const transport = (url: string, body: string) => {
  sent.push({ url, report: JSON.parse(body) as ErrorReport });
};
let uninstall: () => void = () => undefined;

function enable(overrides: Partial<Parameters<typeof configureErrorReporting>[0]> = {}) {
  uninstall = configureErrorReporting({ endpoint: '/api/client-errors', app: 'portal-cliente', release: '1.4.2', transport, ...overrides });
}

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

beforeEach(() => {
  sent.length = 0;
  vi.spyOn(console, 'error').mockImplementation(() => undefined);
});

afterEach(() => {
  uninstall();
  uninstall = () => undefined;
  cleanup();
  vi.restoreAllMocks();
});

function Broken({ message }: { message: string }): never {
  throw new Error(message);
}

describe('reporte de errores del frontend (S03)', () => {
  it('sin endpoint configurado no envía nada (el límite de errores sigue dejando el error en la consola)', () => {
    uninstall = configureErrorReporting({ endpoint: '', app: 'portal-cliente', release: '1.4.2', transport });
    render(
      <ErrorBoundary>
        <Broken message="pantalla rota" />
      </ErrorBoundary>,
    );
    reportError(new Error('otro'), { kind: 'error' });
    expect(sent).toHaveLength(0);
    expect(console.error).toHaveBeenCalled();
  });

  it('un endpoint que no es una ruta propia ni https deja el reporte apagado', () => {
    for (const endpoint of ['off', 'http://colector.example.com/e', '//colector.example.com/e', 'javascript:alert(1)']) {
      uninstall();
      enable({ endpoint });
      reportError(new Error('x'), { kind: 'error' });
    }
    expect(sent).toHaveLength(0);
  });

  it('el límite de errores envía el error con la versión de despliegue y un id de correlación', () => {
    enable();
    render(
      <ErrorBoundary>
        <Broken message="pantalla rota" />
      </ErrorBoundary>,
    );
    // En desarrollo React vuelve a lanzar el error a window («error»), así que aquí puede llegar también ese reporte.
    const fromBoundary = sent.filter((entry) => entry.report.kind === 'render');
    expect(fromBoundary).toHaveLength(1);
    const { url, report } = fromBoundary[0] as (typeof sent)[number];
    expect(url).toBe('/api/client-errors');
    expect(report).toMatchObject({ app: 'portal-cliente', release: '1.4.2', kind: 'render', name: 'Error', message: 'pantalla rota' });
    expect(report.correlationId).toMatch(/^[0-9a-f-]{36}$/);
    expect(report.reportId).toMatch(/^[0-9a-f-]{36}$/);
    expect(report.reportId).not.toBe(report.correlationId);
    expect(report.componentStack).toContain('Broken');
    expect(Number.isNaN(Date.parse(report.occurredAt))).toBe(false);
  });

  it('la versión de despliegue viaja en el formato que acepta el backend', () => {
    enable({ release: ' v1.4.2+build 7\n' });
    reportError(new Error('x'), { kind: 'error' });
    expect(sent[0]?.report.release).toBe('v1.4.2+build7');
  });

  it('todos los reportes de una misma visita comparten el id de correlación', () => {
    enable();
    reportError(new Error('uno'), { kind: 'error' });
    reportError(new Error('dos'), { kind: 'error' });
    expect(sent).toHaveLength(2);
    expect(sent[0]?.report.correlationId).toBe(sent[1]?.report.correlationId);
  });

  it('redacta tokens, correos, documentos y parámetros de URL antes de enviar', () => {
    enable();
    const jwt = 'eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJhYmMifQ.c2lnbmF0dXJl';
    const error = new Error(
      'Falló GET https://motoriacr.com/api/me/profile?email=ana@example.com&code=XyZ123 con Bearer ' + jwt + ' para ana.perez@example.com, cédula 1-0234-0567 y teléfono 8888 7777',
    );
    error.stack = 'Error: x\n    at fetchProfile (https://motoriacr.com/assets/index-abc123.js?v=9f8e7d:12:3456)\n    token=' + jwt;
    reportError(error, { kind: 'error' });
    const report = sent[0]?.report as ErrorReport;
    const text = JSON.stringify(report);
    expect(text).not.toContain(jwt);
    expect(text).not.toContain('eyJ');
    expect(text).not.toContain('ana@example.com');
    expect(text).not.toContain('ana.perez@example.com');
    expect(text).not.toContain('XyZ123');
    expect(text).not.toContain('0234');
    expect(text).not.toContain('8888');
    // Lo útil para el soporte se conserva: qué falló y dónde.
    expect(report.message).toContain('https://motoriacr.com/api/me/profile');
    expect(report.stack).toContain('fetchProfile');
    expect(report.stack).toContain(':12:3456');
  });

  it('la ruta de la página viaja sin parámetros y sin identificadores ni tokens de enlace', () => {
    expect(redactPath('/vehiculos/3f2b8c1e-1111-4222-8333-444455556666/editar')).toBe('/vehiculos/:id/editar');
    expect(redactPath('/listing-availability/eyJhbGciOiJIUzI1NiJ9.abc.def')).toBe('/listing-availability/:token');
    expect(redactPath('/transfers/invite/AbCdEfGhIjKlMnOpQrStUvWx')).toBe('/transfers/invite/:token');
    expect(redactPath('/pedidos/123456')).toBe('/pedidos/:n');
    expect(redactPath('/search')).toBe('/search');
    enable();
    window.history.pushState({}, '', '/callback?code=secreto&state=abc#x=1');
    reportError(new Error('x'), { kind: 'error' });
    expect(sent[0]?.report.path).toBe('/callback');
    expect(JSON.stringify(sent[0]?.report)).not.toContain('secreto');
    window.history.pushState({}, '', '/');
  });

  it('redactText corta los textos largos', () => {
    expect(redactText('a'.repeat(5000), 100)).toHaveLength(100);
  });

  it('reconoce y reporta los fallos de carga de chunks', () => {
    expect(isChunkLoadError(new TypeError('Failed to fetch dynamically imported module: https://motoriacr.com/assets/SellPage-1a2b.js'))).toBe(true);
    expect(isChunkLoadError(new TypeError('error loading dynamically imported module'))).toBe(true);
    expect(isChunkLoadError(new Error('Importing a module script failed.'))).toBe(true);
    expect(isChunkLoadError(new Error('Unable to preload CSS for /assets/x.css'))).toBe(true);
    expect(isChunkLoadError(new Error('pantalla rota'))).toBe(false);
    enable();
    render(
      <ErrorBoundary>
        <Broken message="Failed to fetch dynamically imported module: https://motoriacr.com/assets/SellPage-1a2b.js" />
      </ErrorBoundary>,
    );
    expect(sent.length).toBeGreaterThan(0);
    expect(sent.every((entry) => entry.report.kind === 'chunk')).toBe(true);
  });

  it('con el reporte activo escucha errores globales, promesas rechazadas y vite:preloadError', () => {
    enable();
    window.dispatchEvent(new ErrorEvent('error', { error: new Error('global'), message: 'global' }));
    const rejection = new Event('unhandledrejection') as Event & { reason?: unknown };
    rejection.reason = new Error('promesa');
    window.dispatchEvent(rejection);
    const preload = new Event('vite:preloadError') as Event & { payload?: unknown };
    preload.payload = new Error('Failed to fetch dynamically imported module');
    window.dispatchEvent(preload);
    expect(sent.map((entry) => entry.report.kind)).toEqual(['error', 'unhandledrejection', 'chunk']);
    uninstall();
    // Tras desinstalar no debe escuchar nada. Se usa una promesa rechazada simulada: un ErrorEvent sin oyente lo
    // recoge el propio Vitest como error no controlado.
    const later = new Event('unhandledrejection') as Event & { reason?: unknown };
    later.reason = new Error('después');
    window.dispatchEvent(later);
    expect(sent).toHaveLength(3);
  });

  it('no repite el mismo error ni pasa del máximo por visita', () => {
    enable({ maxReportsPerSession: 3 });
    for (let turn = 0; turn < 5; turn += 1) reportError(new Error('repetido'), { kind: 'error' });
    expect(sent).toHaveLength(1);
    for (let turn = 0; turn < 10; turn += 1) reportError(new Error('distinto ' + String.fromCharCode(97 + turn)), { kind: 'error' });
    expect(sent).toHaveLength(3);
  });

  it('un fallo al enviar nunca rompe la aplicación', () => {
    enable({
      transport: () => {
        throw new Error('sin red');
      },
    });
    expect(() => reportError(new Error('x'), { kind: 'error' })).not.toThrow();
  });
});
