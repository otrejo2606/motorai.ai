/**
 * Páginas legales del portal (/privacidad y /terminos). BORRADORES pendientes de revisión legal: describen lo que el
 * sistema hace hoy; no citan decretos ni afirman certificaciones o cumplimientos que nadie ha verificado.
 */
export const legalEs = {
  draftTitle: 'Borrador pendiente de revisión legal',
  draftBody:
    'Este texto es un borrador de trabajo: describe cómo funciona Motoria hoy y todavía no ha sido revisado por un abogado. Puede cambiar antes de su versión definitiva.',
  updated: 'Versión de trabajo del {{date}}',
  seeAlso: 'Vea también:',
  contactTitle: 'Cómo contactarnos',
  contactEmail: 'Para cualquier consulta o solicitud sobre sus datos, escríbanos a',
  contactGeneric: 'Para cualquier consulta o solicitud sobre sus datos, escríbanos por los canales de atención de Motoria desde el correo de su cuenta.',
  links: {
    privacy: 'Política de privacidad',
    terms: 'Términos y condiciones',
    consents: 'Sus consentimientos',
    deletion: 'Eliminar mis datos',
  },
  privacy: {
    title: 'Política de privacidad',
    intro: 'Qué datos personales trata Motoria, para qué los usa, con quién los comparte y cómo ejercer sus derechos.',
    sections: [
      {
        title: 'Quién trata sus datos',
        body: [
          'Motoria opera este portal para comprar, vender y verificar vehículos en Costa Rica y es responsable del tratamiento de los datos personales que usted entrega aquí.',
        ],
      },
      {
        title: 'Qué datos recopilamos',
        body: [
          'Datos de su cuenta: nombre, apellidos, correo electrónico y contraseña (la contraseña se guarda cifrada en el servicio de inicio de sesión; Motoria no la ve). Si ingresa con Google o Facebook recibimos solo su nombre, apellidos y correo.',
          'Datos de identidad, cuando usted pide verificarla para publicar o para trámites: número y tipo de identificación y los documentos o imágenes que usted suba para esa verificación.',
          'Datos de contacto que usted decida dar: teléfono o número de WhatsApp.',
          'Datos de los vehículos: placa, número de serie (VIN), kilometraje declarado, características, precio, descripción, fotos y, si usted la entrega, la tarjeta de revisión técnica.',
          'Ubicación: el cantón o distrito que usted elija para su anuncio o para ver carros cercanos. Si usa «cerca de mí», el navegador envía un punto aproximado (redondeado a cerca de un kilómetro) que no se guarda como historial de movimientos.',
          'Ubicación dentro de las fotos: solo se usa si usted dio ese consentimiento, para validar la inspección. Nunca se publica.',
          'Actividad en el portal: anuncios guardados, búsquedas guardadas, preguntas y respuestas, citas, solicitudes de crédito, pedidos y pagos (monto, fecha y estado del cobro).',
          'Datos técnicos necesarios para operar y proteger el servicio: fecha y hora de acceso, dirección IP y registros de auditoría de acciones sensibles.',
        ],
      },
      {
        title: 'Consultas a registros y a terceros',
        body: [
          'Con la placa del vehículo Motoria consulta información registral del vehículo (por ejemplo, gravámenes y anotaciones) para mostrar en el anuncio y en el Informe Motoria qué consta en esa fuente y en qué fecha se consultó.',
          'Con el VIN se consultan fuentes públicas del fabricante (decodificación del VIN y campañas de retiro) que no contienen datos personales.',
          'El Informe Motoria muestra lo que consta en cada fuente. Que una fuente no reporte nada no significa que no haya ocurrido.',
        ],
      },
      {
        title: 'Para qué usamos sus datos',
        body: [
          'Para operar su cuenta, publicar sus anuncios, coordinar citas entre comprador y vendedor, procesar pagos y atender sus solicitudes.',
          'Para verificar identidad, titularidad y estado de los vehículos, y para prevenir fraude y anuncios engañosos.',
          'Para analizar las fotos de los vehículos con herramientas de inteligencia artificial (ángulos, daños visibles, lectura del odómetro o de documentos). Un analista de Motoria puede revisar el resultado.',
          'Para enviarle avisos del servicio. Las promociones y los avisos opcionales solo se envían si usted los autoriza.',
        ],
      },
      {
        title: 'Qué se publica y qué no',
        body: [
          'En un anuncio publicado se ven los datos del vehículo, sus fotos, el precio, el cantón y si el vendedor es particular o agencia.',
          'No se publican su correo, su número de identificación, su dirección exacta ni el VIN completo. El contacto entre comprador y vendedor se da por los medios que ofrece el portal.',
        ],
      },
      {
        title: 'Con quién compartimos datos',
        body: [
          'Con entidades financieras, corredurías de seguros, talleres, notarios u otros aliados, únicamente cuando usted solicita ese servicio y otorga el consentimiento correspondiente en «Sus consentimientos».',
          'Con proveedores que nos prestan servicios técnicos (alojamiento, inicio de sesión, procesamiento de pagos, mensajería y análisis de imágenes), que tratan los datos por encargo de Motoria.',
          'Con autoridades, cuando una norma o una orden de autoridad competente lo exija.',
          'Motoria no vende sus datos personales.',
        ],
      },
      {
        title: 'Cuánto tiempo los conservamos',
        body: [
          'Mientras su cuenta esté activa y durante el tiempo necesario para cumplir las finalidades descritas. Los registros que la ley obliga a conservar (por ejemplo, pagos y traspasos) se guardan solo durante el plazo legal.',
        ],
      },
      {
        title: 'Sus derechos (Ley 8968)',
        body: [
          'Según la Ley 8968 de Protección de la Persona frente al Tratamiento de sus Datos Personales, usted puede pedir acceso a sus datos, su rectificación cuando sean inexactos y su supresión, así como revocar en cualquier momento los consentimientos que haya dado.',
          'Puede retirar sus consentimientos en «Sus consentimientos», borrar su ubicación guardada y los carros de Mi Garaje desde su cuenta, y pedir la eliminación de su cuenta en «Eliminar mis datos». Antes de atender una solicitud confirmaremos que es suya.',
        ],
      },
      {
        title: 'Cambios a esta política',
        body: ['Si esta política cambia de forma importante, se lo avisaremos en el portal antes de que el cambio rija.'],
      },
    ],
  },
  terms: {
    title: 'Términos y condiciones',
    intro: 'Las reglas para usar Motoria como comprador, vendedor, agencia o aliado.',
    sections: [
      {
        title: 'Qué es Motoria',
        body: [
          'Motoria es un mercado en línea donde particulares y agencias publican vehículos y donde los compradores pueden revisar la evidencia disponible de cada uno. Motoria no es dueña de los vehículos publicados ni es parte de la compraventa: el contrato se celebra entre comprador y vendedor.',
        ],
      },
      {
        title: 'Su cuenta',
        body: [
          'Para publicar, agendar citas o solicitar servicios necesita una cuenta con datos verdaderos. Usted es responsable de mantener su contraseña en reserva y de lo que se haga desde su cuenta.',
          'Para publicar un anuncio Motoria le pedirá verificar su identidad.',
        ],
      },
      {
        title: 'Reglas para publicar',
        body: [
          'El vendedor declara que tiene derecho a vender el vehículo y que los datos que publica (kilometraje, estado, precio, fotos) son verdaderos y actuales.',
          'Motoria puede pedir fotos adicionales o documentos, devolver un anuncio para corrección, pausarlo o retirarlo cuando la información sea inconsistente o engañosa.',
          'Si el kilometraje declarado no coincide con la tarjeta de revisión técnica o con el historial del vehículo en Motoria, el anuncio no recibe el sello de confianza hasta que la diferencia se aclare.',
        ],
      },
      {
        title: 'Qué significan las verificaciones',
        body: [
          'El bloque «Qué está verificado», el Informe Motoria y el sello de confianza muestran lo que Motoria pudo comprobar en las fuentes consultadas, con la fecha de cada consulta. No son una garantía sobre el estado mecánico del vehículo ni sobre hechos que no constan en esas fuentes.',
          'Motoria no afirma que un vehículo no haya tenido accidentes. Recomendamos siempre revisar el vehículo en persona y con un mecánico de su confianza antes de comprar.',
        ],
      },
      {
        title: 'Precios de referencia',
        body: [
          'El «precio justo», la comparación de precios y la guía de precios son estimaciones de referencia calculadas por Motoria a partir de precios pedidos en anuncios; no son precios de venta ni un avalúo, y no obligan al comprador ni al vendedor.',
        ],
      },
      {
        title: 'Citas y contacto',
        body: [
          'El contacto entre comprador y vendedor se hace por los medios del portal. Recomendamos reunirse en lugares seguros y no entregar dinero antes de revisar el vehículo y sus documentos.',
        ],
      },
      {
        title: 'Servicios de aliados',
        body: [
          'El financiamiento, los seguros, las garantías, los servicios de taller, los trámites notariales y la venta de accesorios los prestan terceros aliados bajo sus propias condiciones. Motoria facilita la solicitud; la aprobación y la prestación dependen de cada aliado.',
        ],
      },
      {
        title: 'Pagos',
        body: [
          'Algunos servicios de Motoria tienen costo. El precio se muestra antes de pagar. Las devoluciones se rigen por las condiciones que se muestran en cada servicio.',
        ],
      },
      {
        title: 'Uso indebido',
        body: [
          'No se permite publicar vehículos que no existen, usar datos de otra persona, manipular el kilometraje o los documentos, ni usar el portal para contactar a otras personas con fines ajenos a la compraventa. Motoria puede suspender las cuentas que incumplan estas reglas.',
        ],
      },
      {
        title: 'Datos personales',
        body: ['El tratamiento de sus datos personales se describe en la Política de privacidad.'],
      },
      {
        title: 'Cambios y ley aplicable',
        body: [
          'Motoria puede actualizar estos términos; la versión vigente es la publicada en esta página. Estos términos se rigen por las leyes de la República de Costa Rica.',
        ],
      },
    ],
  },
};
