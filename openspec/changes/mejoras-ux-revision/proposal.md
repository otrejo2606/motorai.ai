# Mejoras de UX tras la revisión de fricciones

## Why

Omar pidió (2026-12) quitar los puntos de fricción del backoffice y del portal. Cuatro rondas de revisión encontraron casos donde se perdían datos, acciones que no usaban exactamente los valores visibles, una revisión de anuncios incompleta y una navegación móvil poco accesible.

## What Changes

- Backoffice, anuncios: la bandeja ya no publica en línea. «Revisar» abre la ficha completa (fotos con ángulo y repeticiones, vehículo, precio con rango recomendado, estado de la publicación, descripción, mantenimiento, equipamiento) con dos decisiones: **Publicar** o **Devolver al vendedor** con un motivo obligatorio (máx. 400). Devolver deja el anuncio en borrador, avisa al vendedor (notificación `LISTING_RETURNED`, enlace al asistente) y no cobra de nuevo la publicación. Nadie puede revisar su propio anuncio. Migración V69.
- Backoffice, inicio: franja «Para atender» con el conteo de cada bandeja y la espera del más antiguo; tres días o más se resaltan. El resumen de anuncio expone `updatedAt` (la bandeja ordena por él).
- Backoffice, menú móvil: cerrado no es alcanzable con el teclado; abierto atrapa el foco, Escape lo cierra y devuelve el foco al botón; `aria-expanded` correcto en móvil y escritorio.
- Montos (precios de referencia, costos de uso, catálogo): lectura estricta. Se rechazan signos, letras y separadores mezclados, y se muestra el monto exacto que se guardará, con céntimos.
- Catálogo: el texto pendiente se reinicia al cambiar de marca o modelo; se validan años, cilindrada y puertas.
- Redes sociales: no se aprueba, publica ni renderiza con un texto sin guardar.
- Auditoría de precios: un id inválido muestra el error y oculta el resultado anterior.
- Portal: protección de salida en «Datos del anuncio», volver a la búsqueda con filtros y posición, visor de fotos, comparador, simulador de crédito sin resultados viejos, validación de ofertas de banco, identidad vencida, regreso del pago, cámara guiada accesible, errores por paso en la inscripción de notarios, citas y captura de aliados, selector de aliados, enlaces de campaña, geolocalización, favoritos con aviso de error, historial de búsqueda, menú de cuenta agrupado y contraste del contador en modo oscuro.
