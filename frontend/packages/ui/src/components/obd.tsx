import { useTranslation } from 'react-i18next';
import { obdCodeTone, type DtcSeverity, type ObdCodeView } from '@motoria/api';
import { Badge } from './feedback';

// Lectura OBD (add-lectura-obd): gravedad con color y texto (rojo critico, ambar alta/media/baja, gris informativa) y
// la tabla de codigos que comparten el informe del portal y la revision del backoffice.

export function obdSeverityTone(severity: DtcSeverity | null | undefined): 'error' | 'warning' | 'neutral' {
  if (severity === 'CRITICAL') return 'error';
  if (severity === 'HIGH' || severity === 'MEDIUM' || severity === 'LOW') return 'warning';
  return 'neutral';
}

export function ObdSeverityBadge({ severity }: { severity: DtcSeverity | null | undefined }) {
  const { t } = useTranslation();
  if (!severity) return <span>-</span>;
  return <Badge tone={obdSeverityTone(severity)}>{t('obd.severity.' + severity)}</Badge>;
}

/** Descripcion del catalogo; si no la hay, la del escaner marcada como tal; si no, «sin descripcion». */
export function useObdDescription() {
  const { t } = useTranslation();
  return (code: ObdCodeView): string => {
    if (code.description) return code.description;
    if (code.scannerDescription) return code.scannerDescription + ' ' + t('obd.table.scannerMark');
    return code.manufacturerSpecific ? t('obd.table.manufacturerNoDescription') : t('obd.table.noDescription');
  };
}

export function ObdCodesTable({ codes, showOrigin = false }: { codes: ObdCodeView[]; showOrigin?: boolean }) {
  const { t } = useTranslation();
  const describe = useObdDescription();
  if (codes.length === 0) return <p>{t('obd.table.empty')}</p>;
  return (
    <>
      <div className="m-table-wrap">
        <table className="m-table">
          <thead>
            <tr>
              <th scope="col">{t('obd.table.code')}</th>
              <th scope="col">{t('obd.table.status')}</th>
              <th scope="col">{t('obd.table.system')}</th>
              <th scope="col">{t('obd.table.description')}</th>
              <th scope="col">{t('obd.table.severity')}</th>
              {showOrigin ? <th scope="col">{t('obd.table.origin')}</th> : null}
            </tr>
          </thead>
          <tbody>
            {codes.map((code) => (
              <tr key={code.code}>
                <td>
                  <strong>{code.code}</strong>
                  {code.faultByte ? '-' + code.faultByte : ''}
                </td>
                <td>{code.status ? t('obd.status.' + code.status) : '-'}</td>
                <td>{code.system ? t('obd.system.' + code.system) : '-'}</td>
                <td>{describe(code)}</td>
                <td>
                  <ObdSeverityBadge severity={code.severity} />{' '}
                  {obdCodeTone(code) === 'critical' ? <Badge tone="error">{t('obd.suspendsSeal')}</Badge> : null}
                </td>
                {showOrigin ? <td>{code.origin ? t('obd.origin.' + code.origin) : '-'}</td> : null}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="m-field__hint">{t('obd.disclaimer')}</p>
    </>
  );
}
