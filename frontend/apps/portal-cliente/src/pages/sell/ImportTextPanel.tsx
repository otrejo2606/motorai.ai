import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useParseListingText, type ParsedListing } from '@motoria/api';
import { Alert, Button, ErrorAlert, TextAreaField, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { prefillFromParsed, storeImportPrefill } from './importPrefill';
import '../market/market.css';

const TEXT_MAX = 5000;

/**
 * «¿Ya lo tiene publicado en otro lado? Pegue el texto» (add-captacion-mercado, design D6). Motoria analiza solo el
 * texto: no visita enlaces. Lo detectado pre-llena «Datos del anuncio» al continuar; la marca, el modelo y el año salen
 * siempre del registro por la placa.
 */
export function ImportTextPanel() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const parse = useParseListingText();
  const [text, setText] = useState('');
  const [result, setResult] = useState<ParsedListing | null>(null);

  const detected = result
    ? [
        result.brand || result.model
          ? [t('fields.brand'), [result.brand, result.model].filter(Boolean).join(' ')]
          : null,
        result.year !== null ? [t('market.import.year'), String(result.year)] : null,
        result.price !== null ? [t('sell.data.price'), format.price(result.price, result.currency ?? appConfig.currency)] : null,
        result.mileage !== null ? [t('sell.data.mileage'), t('listing.mileageValue', { value: format.number(result.mileage) })] : null,
        result.transmission ? [t('sell.data.transmission'), t('transmission.' + result.transmission)] : null,
        result.fuel ? [t('fields.fuel'), t('fuel.' + result.fuel)] : null,
        result.province ? [t('sell.data.province'), t('province.' + result.province)] : null,
        result.negotiable !== null ? [t('sell.data.negotiable'), result.negotiable ? t('common.yes') : t('common.no')] : null,
        result.title ? [t('sell.data.listingTitle'), result.title] : null,
      ].filter((item): item is [string, string] => item !== null)
    : [];

  return (
    <details className="m-import-text">
      <summary>{t('market.import.summary')}</summary>
      <form
        className="m-form"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          if (text.trim() === '') return;
          parse.mutate(text, {
            onSuccess: (parsed) => {
              setResult(parsed);
              storeImportPrefill(prefillFromParsed(parsed));
            },
          });
        }}
      >
        <p>{t('market.import.body')}</p>
        <TextAreaField
          label={t('market.import.label')}
          hint={t('market.import.noLinks')}
          rows={6}
          maxLength={TEXT_MAX}
          value={text}
          onChange={(event) => setText(event.target.value)}
        />
        <div className="m-actions">
          <Button type="submit" variant="secondary" disabled={text.trim() === ''} loading={parse.isPending}>
            {t('market.import.analyze')}
          </Button>
        </div>
        <ErrorAlert error={parse.error} />
        {result ? (
          <div aria-live="polite">
            {detected.length > 0 ? (
              <Alert tone="success" title={t('market.import.detectedTitle')}>
                <dl className="m-dl">
                  {detected.map(([label, value]) => (
                    <div key={label}>
                      <dt>{label}</dt>
                      <dd>{value}</dd>
                    </div>
                  ))}
                </dl>
                <p>{t('market.import.prefillNote')}</p>
              </Alert>
            ) : (
              <Alert tone="info" title={t('market.import.nothing')} />
            )}
            {result.warnings.length > 0 ? (
              <Alert tone="warning" title={t('market.import.warningsTitle')}>
                <ul>
                  {result.warnings.map((warning) => (
                    <li key={warning}>{t('parseWarning.' + warning)}</li>
                  ))}
                </ul>
              </Alert>
            ) : null}
          </div>
        ) : null}
      </form>
    </details>
  );
}
