import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  CATALOG_LOGO_ACCEPT,
  logoFileProblem,
  readFileBase64,
  useRemoveMakeLogo,
  useSetMakeLogoEnabled,
  useUploadMakeLogo,
  type CatalogMake,
} from '@motoria/api';
import { Badge, Button, ErrorAlert } from '@motoria/ui';
import './make-logo.css';

/**
 * Logo de una marca en el catalogo del backoffice (add-logos-marcas). Solo ADMIN: subir o reemplazar (SVG, PNG o
 * WEBP de hasta 200 KB; el backend sanea el SVG y rechaza scripts y enlaces), quitar, y mostrar o retirar del portal
 * sin borrar el archivo. La miniatura va sobre blanco y a su color original: el logo no se altera.
 */
export function MakeLogoCell({ make, onNotice }: { make: CatalogMake; onNotice: (notice: string) => void }) {
  const { t } = useTranslation();
  const inputId = useId();
  const upload = useUploadMakeLogo();
  const remove = useRemoveMakeLogo();
  const setEnabled = useSetMakeLogoEnabled();
  const [problem, setProblem] = useState<string | null>(null);
  const hasLogo = Boolean(make.logoUrl);
  const enabled = make.logoEnabled === true;

  const onFile = (file: File | undefined) => {
    setProblem(null);
    if (!file) return;
    const issue = logoFileProblem(file);
    if (issue) {
      setProblem(t('catalog.logo.' + issue));
      return;
    }
    void readFileBase64(file).then((contentBase64) =>
      upload.mutate(
        { code: make.code, fileName: file.name, contentBase64 },
        { onSuccess: () => onNotice(t('catalog.logo.uploaded', { make: make.name })) },
      ),
    );
  };

  return (
    <div className="m-make-logo">
      <div className="m-make-logo__thumb">
        {hasLogo ? (
          <img src={make.logoUrl ?? ''} alt={t('catalog.logo.thumbAlt', { make: make.name })} loading="lazy" />
        ) : (
          <span className="m-make-logo__none">{t('catalog.logo.none')}</span>
        )}
      </div>
      {hasLogo ? (
        <Badge tone={enabled ? 'success' : 'neutral'}>{enabled ? t('catalog.logo.shown') : t('catalog.logo.hidden')}</Badge>
      ) : null}
      <div className="m-make-logo__actions">
        <input
          id={inputId}
          className="m-visually-hidden"
          type="file"
          accept={CATALOG_LOGO_ACCEPT}
          aria-label={t('catalog.logo.fileFor', { make: make.name })}
          disabled={upload.isPending}
          onChange={(event) => {
            onFile(event.target.files?.[0]);
            event.target.value = '';
          }}
        />
        <label className="m-btn m-btn--secondary m-make-logo__file" htmlFor={inputId} aria-busy={upload.isPending}>
          {hasLogo ? t('catalog.logo.replace') : t('catalog.logo.upload')}
        </label>
        {hasLogo ? (
          <>
            <label className="m-make-logo__switch">
              <input
                type="checkbox"
                checked={enabled}
                disabled={setEnabled.isPending}
                onChange={(event) =>
                  setEnabled.mutate(
                    { code: make.code, enabled: event.target.checked },
                    {
                      onSuccess: (_, variables) =>
                        onNotice(
                          t(variables.enabled ? 'catalog.logo.enabled' : 'catalog.logo.disabled', { make: make.name }),
                        ),
                    },
                  )
                }
              />
              {t('catalog.logo.showInPortal')}
            </label>
            <Button
              variant="secondary"
              loading={remove.isPending}
              onClick={() =>
                remove.mutate(make.code, { onSuccess: () => onNotice(t('catalog.logo.removed', { make: make.name })) })
              }
            >
              {t('catalog.logo.remove')}
            </Button>
          </>
        ) : null}
      </div>
      {problem ? (
        <p className="m-field__error" role="alert">
          {problem}
        </p>
      ) : null}
      <ErrorAlert error={upload.error ?? remove.error ?? setEnabled.error} />
    </div>
  );
}
