// add-tipo-cambio-bccr: tipo de cambio diario del BCCR (portal y backoffice). Separado de es.ts para no chocar con los
// cambios de otros módulos; es.ts lo incluye como «exchangeRate» y sus códigos de error dentro de «errors».

export const exchangeRateErrorsEs = {
  FX_RATE_INVALID:
    'Revise la tasa: compra y venta entre ₡100 y ₡2000, la compra no mayor que la venta y una fecha entre hace un año y mañana.',
};

export const exchangeRateEs = {
  listing: {
    equivalentCrc: '≈ {{amount}} hoy',
    equivalentUsd: '≈ {{amount}} hoy',
    less30: '{{amount}} menos que hace 30 días por el tipo de cambio',
    more30: '{{amount}} más que hace 30 días por el tipo de cambio',
    same30: 'igual que hace 30 días',
    sourceBccr: 'Tipo de cambio de referencia del BCCR del {{date}}, {{side}}.',
    sourceManual: 'Tipo de cambio de referencia del {{date}}, {{side}} (registrado por Motoria).',
    sourceDemo: 'Tipo de cambio de ejemplo (demo) del {{date}}: no es un dato del BCCR.',
    approximate: 'Monto aproximado: el banco o el vendedor aplican su propio tipo de cambio.',
  },
  side: {
    SELL: 'venta',
    BUY: 'compra',
  },
  source: {
    BCCR: 'BCCR',
    MANUAL: 'Manual',
    DEMO: 'Ejemplo (demo)',
  },
  bo: {
    nav: 'Tipo de cambio',
    navHint: 'Tasa diaria del BCCR, cargas y registro manual',
    title: 'Tipo de cambio',
    subtitle:
      'Tasa de referencia del BCCR (colones por dólar) que usan las conversiones del sitio. Se carga todos los días; si el BCCR falla, puede registrarla a mano.',
    current: 'Tasa vigente',
    none: 'Todavía no hay ninguna tasa cargada: las conversiones usan el valor configurado de respaldo.',
    rateOf: '{{rate}} por dólar ({{side}}) del {{date}}',
    buySell: 'Compra {{buy}} · Venta {{sell}}',
    stale: 'La tasa vigente tiene varios días: revise las cargas.',
    variations: 'Variación',
    variation: '{{days}} d: {{change}} ({{percent}})',
    configured: 'Servicio del BCCR configurado',
    notConfigured:
      'El servicio del BCCR no tiene correo y token (MOTORIA_BCCR_EMAIL y MOTORIA_BCCR_TOKEN): la carga diaria no consulta al BCCR.',
    dailyDisabled: 'Las conversiones del sitio no usan la tasa diaria (MOTORIA_FX_DAILY_RATE_ENABLED=false).',
    lastRun: 'Última carga',
    noRuns: 'Todavía no hay cargas.',
    loadNow: 'Cargar ahora',
    loading: 'Consultando al BCCR…',
    runs: 'Cargas recientes',
    history: 'Historial (últimos 90 días)',
    when: 'Cuándo',
    trigger: 'Origen',
    outcome: 'Resultado',
    range: 'Fechas',
    days: 'Días',
    detail: 'Detalle',
    date: 'Fecha',
    buy: 'Compra',
    sell: 'Venta',
    sourceLabel: 'Fuente',
    note: 'Nota',
    by: 'Por',
    triggers: {
      SCHEDULE: 'Programada',
      CATCH_UP: 'Relleno de huecos',
      MANUAL: 'Cargar ahora',
    },
    outcomes: {
      OK: 'Cargada',
      UP_TO_DATE: 'Al día',
      EMPTY: 'Sin datos',
      SKIPPED: 'Sin configurar',
      FAILED: 'Falló',
    },
    manual: {
      title: 'Registrar una tasa manual',
      help: 'Solo si el BCCR no responde. Copie la tasa de referencia publicada por el BCCR; una carga posterior del BCCR para la misma fecha la reemplaza.',
      date: 'Fecha',
      buy: 'Compra (₡ por dólar)',
      sell: 'Venta (₡ por dólar)',
      note: 'Nota (opcional)',
      submit: 'Registrar tasa',
      saved: 'Tasa registrada.',
    },
  },
};
