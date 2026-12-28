import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { SAFETY_TIPS } from '../components/SafetyTips';
import { usePageMeta } from '../seo';
import './safety-page.css';

type Tip = (typeof SAFETY_TIPS)[number];
type Tone = 'jade' | 'amber' | 'ink';

function Svg({ children }: { children: ReactNode }) {
  return (
    <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
      {children}
    </svg>
  );
}

/** Un dibujo y un tono por consejo. Los dibujos son decorativos: el texto dice lo mismo. */
const ART: Record<Tip, { tone: Tone; icon: ReactNode }> = {
  payAfter: { tone: 'amber', icon: <Svg><rect x="2.5" y="6" width="19" height="12" rx="2" /><circle cx="12" cy="12" r="2.5" /><path d="M4 4l16 16" /></Svg> },
  verify: { tone: 'jade', icon: <Svg><path d="M12 3l7 3v6c0 4.5-3 7.7-7 9-4-1.3-7-4.5-7-9V6l7-3z" /><path d="M9 12l2 2 4-4" /></Svg> },
  codes: { tone: 'amber', icon: <Svg><rect x="7" y="2.5" width="10" height="19" rx="2" /><path d="M10 9h4M10 12h4" /><path d="M11 18h2" /></Svg> },
  owner: { tone: 'ink', icon: <Svg><rect x="3" y="5" width="18" height="14" rx="2" /><circle cx="9" cy="11" r="2" /><path d="M6 16c.6-1.6 1.7-2.4 3-2.4s2.4 .8 3 2.4M15 10h3M15 13h3" /></Svg> },
  meet: { tone: 'jade', icon: <Svg><path d="M12 21s-6.5-5.6-6.5-10.5a6.5 6.5 0 0113 0C18.5 15.4 12 21 12 21z" /><circle cx="12" cy="10.5" r="2.3" /></Svg> },
  price: { tone: 'amber', icon: <Svg><circle cx="12" cy="13" r="8" /><path d="M12 9v4l2.5 2.5M9.5 2.5h5" /></Svg> },
  channel: { tone: 'jade', icon: <Svg><path d="M4 5.5h16v10.5H10l-4.5 3.5V16H4z" /><path d="M8 9.5h8M8 12.5h5" /></Svg> },
  report: { tone: 'ink', icon: <Svg><path d="M5 21V4M5 4.5h11l-1.8 3.5L16 11.5H5" /></Svg> },
};

/** Las tres reglas que se destacan arriba (las mismas del aviso corto de la ficha). */
const GOLDEN: Tip[] = ['payAfter', 'verify', 'codes'];

/** Consejos de seguridad para comprar y vender un carro usado (enlazada desde «Contactar al vendedor»). */
export function SafetyTipsPage() {
  const { t } = useTranslation();
  usePageMeta({ title: t('safety.pageTitle'), description: t('safety.pageSubtitle') });
  return (
    <article className="m-safety">
      <header className="m-safety__hero">
        <div className="m-safety__hero-text">
          <p className="m-safety__eyebrow">{t('safety.eyebrow')}</p>
          <h1>{t('safety.pageTitle')}</h1>
          <p className="m-safety__lead">{t('safety.pageSubtitle')}</p>
        </div>
        <svg className="m-safety__hero-art" viewBox="0 0 120 120" fill="none" aria-hidden="true" focusable="false">
          <path d="M60 10l38 15v30c0 26-16 44-38 53-22-9-38-27-38-53V25l38-15z" className="m-safety__shield" />
          <path d="M42 60l13 13 24-26" className="m-safety__check" />
        </svg>
      </header>

      <section aria-labelledby="safety-golden">
        <h2 id="safety-golden" className="m-safety__heading">{t('safety.goldenTitle')}</h2>
        <ol className="m-safety__golden">
          {GOLDEN.map((tip, index) => (
            <li key={tip} className="m-safety__gold">
              <span className="m-safety__number" aria-hidden="true">{index + 1}</span>
              <strong>{t('safety.tips.' + tip + '.title')}</strong>
            </li>
          ))}
        </ol>
      </section>

      <section aria-labelledby="safety-all">
        <h2 id="safety-all" className="m-safety__heading">{t('safety.allTitle')}</h2>
        <ul className="m-safety__grid">
          {SAFETY_TIPS.map((tip) => (
            <li key={tip} className={'m-safety__tip m-safety__tip--' + ART[tip].tone}>
              <span className="m-safety__icon">{ART[tip].icon}</span>
              <div>
                <h3>{t('safety.tips.' + tip + '.title')}</h3>
                <p>{t('safety.tips.' + tip + '.body')}</p>
              </div>
            </li>
          ))}
        </ul>
      </section>

      <aside className="m-safety__cta">
        <div>
          <strong>{t('safety.ctaTitle')}</strong>
          <p>{t('safety.ctaBody')}</p>
        </div>
        <div className="m-safety__cta-actions">
          <Link className="m-btn m-btn--accent" to="/verificar">{t('safety.ctaVerify')}</Link>
          <Link className="m-safety__back" to="/search">{t('safety.back')}</Link>
        </div>
      </aside>
    </article>
  );
}
