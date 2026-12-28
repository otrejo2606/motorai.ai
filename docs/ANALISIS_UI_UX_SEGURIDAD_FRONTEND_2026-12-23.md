# Análisis de UI/UX y seguridad del frontend

Fecha: 23 de diciembre de 2026.

## Dictamen y alcance

El frontend tiene una base razonable de componentes accesibles y defensas de seguridad, pero presenta problemas de conservación de datos, espera y recuperación de errores que conviene resolver antes de considerarlo listo para clientes. Esta revisión **no permite declarar cumplimiento de OWASP**.

Se revisaron el portal del cliente, componentes y cliente API compartidos, arranque del backoffice, autenticación, configuración de nginx/Caddy y CI. Se consultaron selectivamente servicios y mapeadores del backend para entender la frontera público/privado. No es una auditoría completa del backend ni una prueba de penetración.

La referencia es `frontend/`, `deploy/` y `backend/` de la raíz del workspace. Existe otra copia en `motorai-catalogo/`: al comparar 571 archivos TS/TSX/CSS/JSON del frontend raíz, 65 tienen contenido distinto en la copia anidada. Todos los archivos comparados existen en ambas. Los hallazgos siguientes corresponden a la raíz; no deben asumirse idénticos en la copia ni en producción.

La primera pasada fue estática. La ampliación se ejecutó sobre la demo local activa, con Chrome headless y Chrome DevTools Protocol: 14 rutas públicas a 1280 y 390 px, seis pantallas a 360/768/1280 px y cinco rutas del backoffice a 1280/390 px, además de pruebas de interacción, sesiones de cuentas ficticias y fallos de red simulados. Se inspeccionaron capturas, árboles de accesibilidad y cabeceras HTTP reales. Son 56 combinaciones de ruta/ancho entre esas tres series, con solapamiento deliberado entre idiomas y estados; no son 56 rutas distintas. Las rutas públicas iniciales se observaron en inglés y las comprobaciones adicionales en español.

`npm ci --ignore-scripts --no-audit --no-fund` falló con EACCES al descargar desde registry.npmjs.org y no se completó la instalación. No se ejecutaron build, typecheck, Vitest, Playwright, Lighthouse ni axe. El navegador sí permitió probar el build que ya servía la demo, sin instalar paquetes. No se midieron Core Web Vitals de usuarios reales ni se certificó accesibilidad integral. El código raíz y el build activo pueden corresponder a revisiones diferentes: se indican separadamente los hallazgos observados en ejecución y los del código. Las cabeceras de producción/Caddy siguen pendientes de verificación en un despliegue de producción.

Las respuestas simuladas se interceptaron en el navegador: los errores 503 y la confirmación ficticia de un pedido no se enviaron como escrituras al backend. No se aprobaron anuncios, reembolsaron cobros ni reservaron servicios reales. Las ediciones de perfil se dejaron sin guardar. Evidencias y scripts de diagnóstico: `.local/ui-audit/`.

Prioridades: **P1** corregir antes de abrir estos flujos a clientes; **P2** siguiente iteración; **P3** endurecimiento y experiencia. La prioridad combina daño al cliente y riesgo, no es una puntuación CVSS.

## Resumen de evidencia

| ID | Problema | Evidencia alcanzada |
| --- | --- | --- |
| F01 | Caché privada al descartar sesión | Código; reproducción integral pendiente. |
| F02 | Pérdida de una segunda franja horaria | Transformación real ejecutada; sin escritura al backend. |
| F03 | Guardar disponibilidad desconocida como vacía | Código; consecuencia persistente no ensayada. |
| F04 | Salidas del asistente que omiten su guarda | Código; pérdida de edición reproducida en perfil, F12. |
| F05 | Límites incompletos de espera | Código y ApiClient real ejecutado contra servidor efímero. |
| F06 | Página vacía sin paginación | Reproducido en la demo. |
| F07 | Conteo de filtros anterior al vigente | Código; carrera exacta no medida. |
| F08 | Ficha bloqueada por consulta complementaria | Código; espera concreta no medida. |
| F09 | Fotos descartadas retenidas hasta desmontar | Código; consumo de memoria no perfilado. |
| F10 | Flechas de resultados actúan en cabecera | Reproducido con panel abierto; acotado tras prueba. |
| F11 | Referencia de montaje de cola con StrictMode | Código; afecta la repetición de efectos en desarrollo. |
| F12 | Perfil pierde la edición al salir | Reproducido sin guardar al servidor. |
| F13 | Borrado de ubicación anuncia éxito ante 503 | Reproducido con respuesta interceptada. |
| F14 | Pedido en tienda pierde confirmación | Reproducido con éxito simulado; ningún pedido real creado. |
| F15 | Error temporal de producto se presenta como baja | Reproducido con respuesta 503 interceptada. |
| F16 | Agenda fallida queda vacía sin explicación | Reproducido con respuesta 503 interceptada. |
| F17 | Contraste insuficiente de etiquetas | Estilos calculados y contraste de colores sólidos. |
| F18 | Botón de ubicación recortado en móvil | Geometría y captura a 360 px. |
| F19 | Idioma del portal distinto del login | Observado en la demo y contrastado con configuración OIDC. |
| F20 | Solicitud de borrado sin canal accionable | Observado en la configuración de demo; condicionado en producción. |
| F21 | Simulación marcada completada sin precio | Observado y confirmado en el código. |

Los 21 hallazgos incluyen problemas de experiencia y fiabilidad: **no son 21 vulnerabilidades de seguridad**. S01–S03 son observaciones adicionales de endurecimiento y operación. No se confirmó una XSS, un acceso remoto entre cuentas ni una evasión de roles en estas pruebas.

## Hallazgos prioritarios

### F01 — P1 — La caché no se invalida al descartar la sesión

**Evidencia:** `frontend/apps/portal-cliente/src/main.tsx:17` crea un QueryClient global; en `:34` se llama a `auth.removeUser()` al recibir un 401, sin cancelar ni limpiar consultas. El backoffice usa el mismo patrón. `frontend/packages/api/src/hooks.ts:96` usa `['listing', id]`, sin identidad ni contexto de autorización. Perfil y consentimientos también tienen claves sin usuario.

**Consecuencia:** datos recuperados con permisos anteriores permanecen en memoria al perder la sesión. Una ficha pública puede conservar la respuesta que recibió su propietario. Esto importa porque `backend/src/main/java/ai/motoria/listing/mapper/ListingMapper.java:66` distingue respuestas privilegiadas: identificadores internos, recomendaciones, datos privados y detalles de publicación. No se ha demostrado acceso a cuentas remotas ni una evasión de autorización del servidor.

**Corrección:** cancelar las consultas en curso y destruir o limpiar la caché dependiente de la identidad al cambiar `sub` o pasar a anónimo. Separar las claves de contenido público y privilegiado. Evitar que una respuesta pendiente de la sesión anterior vuelva a poblar la caché.

**Validación pendiente:** cargar una ficha propia, provocar un 401 en otra petición sin recargar y verificar que desaparezcan los datos privilegiados inmediatamente. El cierre normal con redirección completa puede destruir la memoria; el caso relevante es `removeUser()` dentro de la SPA.

**Relación OWASP:** A01:2025 y A07:2025.

### F02 — P1 — Guardar horarios elimina franjas existentes

**Evidencia:** `frontend/apps/portal-cliente/src/pages/sell/SaleStep.tsx:50` conserva solo la primera ventana de cada día. `windowsFrom()` en `:61` reconstruye una sola ventana y `persist()` en `:123` la envía al servidor.

**Comprobado ejecutando las funciones reales:** lunes 09:00–12:00 y 14:00–17:00 se convierten en lunes 09:00–12:00. La segunda ventana se pierde en la transformación del frontend. La consecuencia persistente depende de que existan horarios múltiples y de la semántica de reemplazo del endpoint.

**Impacto:** el vendedor puede reducir su disponibilidad al guardar otra condición, sin advertencia de que está quitando horarios.

**Corrección:** permitir varias ventanas o conservar las que la pantalla no permite editar. Como alternativa transitoria, impedir guardar una representación incompleta y dirigir al editor de disponibilidad.

### F03 — P1 — Un error al cargar disponibilidad permite guardar valores vacíos

**Evidencia:** `SaleStep.tsx:79` pasa el error de disponibilidad al formulario, pero `:106` inicializa horarios con `undefined` como una semana vacía. `:158` deshabilita por estado del anuncio o mutación, no por el error de carga. `:123` permite enviar esos horarios y fechas vacías. El error solo se muestra en `:176`.

**Escenario:** falla GET de disponibilidad; el vendedor ve un aviso, cambia quién paga el traspaso y continúa. Se puede enviar una disponibilidad vacía si el servicio vuelve a responder a la escritura. La pérdida persistida no se probó contra un backend.

**Corrección:** bloquear la escritura de disponibilidad hasta cargarla correctamente; ofrecer reintento. No interpretar datos desconocidos como ausencia de datos.

**Relación OWASP:** A10:2025; también afecta integridad del flujo de negocio.

### F04 — P1 — Salir del asistente por el menú o Atrás puede perder cambios

**Evidencia:** `frontend/apps/portal-cliente/src/pages/sell/SellPage.tsx:113` ejecuta la guarda mediante `selectStep()`, usada por el indicador de etapas. No hay bloqueo de navegación general del router. `DeclaredDataStep.tsx:207` solo registra `beforeunload`, que no cubre los cambios internos de una SPA. Equipamiento y condiciones de venta también tienen estado local y guardas específicas del asistente.

**Escenario:** modificar un formulario y pulsar Comprar en la cabecera o Atrás del navegador. Esa navegación puede desmontar el formulario sin ejecutar su guarda. La indicación de `frontend/packages/i18n/src/locales/es.ts:2334`, que comunica que se puede salir y continuar después, genera una expectativa mayor que la protección implementada.

**Corrección:** centralizar la protección de navegación para enlaces internos, historial y cierre/recarga. Mostrar estados inequívocos: cambios pendientes, guardando y guardado. Mantener la guarda existente del indicador.

### F05 — P1 — Subidas y lecturas de respuesta pueden quedar esperando sin límite útil

**Evidencia:** `frontend/packages/api/src/upload.ts:130` hace el PUT directo con fetch, sin AbortController, timeout, progreso ni cancelación. `PhotosStep.tsx:176` encadena las fotos de manera secuencial, por lo que una subida que no termina detiene las siguientes.

Además, `frontend/packages/api/src/client.ts:134` cancela el temporizador cuando fetch entrega la respuesta. Fetch puede resolver al recibir las cabeceras; `response.text()` y `response.blob()` se consumen después, fuera de ese límite. El timeout actual no cubre necesariamente la descarga completa del cuerpo.

**Comprobación adicional:** se ejecutó el ApiClient real contra un servidor HTTP efímero que entregó las cabeceras inmediatamente y retrasó el cuerpo 350 ms. Con timeout de 50 ms, la operación terminó correctamente aproximadamente a los 397 ms, sin TIMEOUT. Evidencia: `.local/ui-audit/timeout-probe.json`. Confirma que el límite no cubre el consumo completo de la respuesta; no es una medición de latencia de la aplicación.

**Impacto:** spinner prolongado, cola detenida y cliente sin saber si debe esperar, volver a subir o abandonar.

**Corrección:** aplicar límites hasta terminar la transferencia, permitir cancelar y reintentar cada archivo y mostrar progreso. Valorar concurrencia limitada de dos o tres fotos después de medir consumo y capacidad del servicio; no disparar todas sin límite.

**Relación OWASP:** A10:2025 para recuperación ante condiciones excepcionales.

### F06 — P2 — Una página de resultados vacía puede dejar sin paginación

**Evidencia:** `frontend/apps/portal-cliente/src/pages/search/SearchPage.tsx:562` solo pinta paginación cuando la página recibida tiene elementos.

**Escenario:** abrir una URL con una página superior al total o estar en la última página cuando se retiran anuncios. Si el backend devuelve una página vacía, desaparecen también los controles para volver. Depende de cómo normalice la página el servidor.

**Confirmado en la demo:** `/search?page=999` muestra 69 vehículos, un mensaje de que ningún vehículo coincide y no muestra Anterior/Siguiente. Se observó en escritorio y móvil. Evidencia: `.local/ui-audit/public-routes.json`.

**Corrección:** conservar Anterior o un enlace a la primera página, y normalizar páginas fuera de rango usando el total. No dejar que una página vacía elimine el mecanismo de recuperación.

### F07 — P2 — «Ver N vehículos» puede mostrar el total de los filtros anteriores

**Evidencia:** `SearchPage.tsx:72` aplica un debounce de 300 ms; `:397` obtiene el total de facetas, que conservan datos anteriores con `placeholderData` en `frontend/packages/api/src/hooks.ts:87`. El botón en `SearchPage.tsx:812` solo cierra el panel y no distingue datos anteriores, espera o fallo de facetas.

**Impacto:** al seleccionar un filtro y pulsar rápidamente, el botón puede prometer un número que todavía no corresponde a esa selección. Si fallan las facetas, no hay un tratamiento explícito de ese error en la página.

**Corrección:** mostrar «Actualizando resultados» durante debounce/consulta y un estado recuperable si fallan facetas. Aplicar inmediatamente los filtros pendientes al confirmar. No presentar el conteo anterior como definitivo.

### F08 — P2 — La ficha completa espera a una consulta complementaria

**Evidencia:** `frontend/apps/portal-cliente/src/pages/ListingDetailPage.tsx:117` muestra un esqueleto si está cargando la ficha o la consulta de gama alta.

**Impacto:** aunque ya se conozcan datos básicos, una consulta adicional lenta impide mostrar toda la página. El cliente ve una espera sin acceso al contenido principal. El cliente API permite 60 segundos por intento; `useHighEndListing()` configura `retry: false`, de modo que no se debe atribuir a esa consulta la política general de reintentos. No se midió la espera de este fallo concreto.

**Corrección:** diferenciar cuanto antes el tipo de ficha con datos esenciales o cargar progresivamente la información complementaria. Medir con la consulta de gama alta lenta y fallida, sin asumir que toda pantalla puede renderizarse correctamente antes de conocer si es una ficha de colección.

### F09 — P2 — Retención innecesaria de fotos en memoria

**Evidencia:** `PhotosStep.tsx:223` y `:283` agregan URLs de objetos a `created.current`. `:235` las libera al desmontar la pantalla. Reemplazar una foto o descartar un elemento del lote no revoca de inmediato su URL anterior.

**Impacto:** durante una sesión larga, el navegador puede mantener archivos que ya no están visibles. En teléfonos, acumular fotos grandes puede empeorar fluidez y memoria. No se midió un cierre de pestaña ni el consumo exacto.

**Corrección:** revocar la URL al reemplazar o retirar su elemento, cuando ya no la necesite ninguna vista, y conservar la limpieza final al desmontar. Limitar el tamaño total del lote.

### F10 — P2 — Los atajos de flechas se aplican a toda la página de búsqueda

**Evidencia:** `frontend/apps/portal-cliente/src/pages/search/openListing.ts:100` instala un listener en document y ejecuta preventDefault para Arriba/Abajo cuando la vista dividida está habilitada. Excluye campos y modales, pero no restringe el atajo a la lista/panel.

**Impacto y comprobación:** con un panel abierto y el foco en la marca de la cabecera, ArrowDown cambia el vehículo seleccionado en la URL. Se reprodujo en navegador. Sin panel abierto, el atajo no actúa: `split = isWide && openId !== null`. Se corrige así la descripción preliminar, que extendía incorrectamente el problema al estado sin panel. Evidencia: `split-header-arrow-comparison` en `.local/ui-audit/failures.json`.

**Corrección:** activar los atajos solo cuando el foco o el contexto activo pertenezcan a los resultados. Mantener el desplazamiento nativo en cabecera, pie y navegación.

### F11 — P2 en desarrollo — La cola de fotos no restaura su estado de montaje con StrictMode

**Evidencia:** `PhotosStep.tsx:161` pone `alive.current = false` al limpiar el efecto y nunca lo restaura en su configuración. Ambas apps usan StrictMode en main.tsx. React 18 repite configuración/limpieza de efectos en desarrollo.

**Consecuencia prevista:** después de esa limpieza de comprobación, las subidas pueden terminar pero no ejecutar las actualizaciones protegidas por `alive.current`, dejando conteos o errores sin actualizar. No se verificó en navegador. Esta repetición de efectos no ocurre igual en el build de producción.

**Corrección:** restaurar `alive.current = true` al configurar el efecto o sustituir el patrón por un ciclo de vida/cancelación que soporte remontaje.

### F12 — P2 — El perfil pierde ediciones al navegar sin advertencia

**Confirmado en ejecución:** en `/profile`, se cambió localmente el nombre de la cuenta ficticia, se abrió Servicios desde la cabecera y se volvió con Atrás. El formulario recuperó el valor guardado y descartó la edición sin aviso. No se envió ninguna actualización al servidor.

**Evidencia:** `frontend/apps/portal-cliente/src/pages/ProfilePage.tsx:88` usa un formulario que se reinicia con los datos del perfil y no protege su navegación. Secuencia y valores antes/después: `.local/ui-audit/authenticated.json`.

**Corrección:** aplicar la misma protección de cambios pendientes a perfil y demás formularios de cuenta; informar del guardado real, permitir guardar o descartar al salir y conservar el borrador cuando falle la red. Es la extensión confirmada del problema de navegación descrito en F04.

### F13 — P1 — Se confirma el borrado de ubicación aunque falle el servidor

**Confirmado con fallo simulado:** en una sesión autenticada, DELETE `/api/me/location` respondió 503. La pantalla mostró igualmente: «Borramos su ubicación de este navegador y de su cuenta». En la prueba, un GET posterior seguía devolviendo la ubicación simulada. El navegador ya había borrado su copia local, pero no tenía confirmación de borrado en la cuenta.

**Evidencia:** `frontend/packages/ui/src/location/buyerLocation.tsx:175` actualiza el estado local y silencia el error de deleteMyLocation. `frontend/apps/portal-cliente/src/pages/LocationPrivacyPage.tsx:44` marca el borrado como completado inmediatamente. Captura: `.local/ui-audit/location-delete-error.png`; petición interceptada y resultado: `.local/ui-audit/transaction-states.json`.

**Impacto:** una acción de privacidad ofrece una garantía que no se cumplió y no permite corregir el fallo. También se silencian errores de guardado de ubicación, por lo que la preferencia puede reaparecer o diferir entre dispositivos.

**Corrección:** devolver una promesa desde las acciones de ubicación, esperar confirmación del servidor y distinguir «borrado del navegador» de «borrado de la cuenta». Mostrar error y reintento si falla la segunda operación. No emitir el mensaje de éxito completo antes de recibir la respuesta.

**Relación OWASP:** A10:2025 y diseño de un flujo sensible a privacidad, A06:2025.

### F14 — P1 — Reservar con pago en tienda pierde la confirmación

**Confirmado con respuesta simulada:** al seleccionar Pagar en la tienda y reservar, una respuesta de pedido aceptado dejó la pantalla en «Su carrito está vacío», sin código de pedido ni confirmación. El POST fue interceptado y respondido en el navegador: no se creó ningún pedido real.

**Causa:** `frontend/apps/portal-cliente/src/pages/accesorios/CartPage.tsx:98` elimina primero los artículos del carrito compartido. Eso elimina el grupo y desmonta StoreCheckout. Su `setPlacedCode(order.code)` y su mensaje de éxito pertenecen al componente que acaba de desaparecer.

**Impacto:** el cliente no sabe si la reserva existe, puede repetirla o llamar a soporte. No se debe confundir este defecto con un fallo en el cobro: el caso verificado fue IN_STORE.

**Corrección:** navegar a una confirmación estable del pedido o elevar el resultado al componente padre antes de quitar las líneas. Conservar código, siguiente paso y enlace a Mis pedidos. Evidencias: `.local/ui-audit/transaction-states.json` e `in-store-confirmation.png`.

### F15 — P2 — El carrito convierte un fallo de red en producto retirado

**Confirmado con respuesta 503 simulada:** una consulta de producto fallida hace que el carrito diga «Este producto ya no está disponible; quítelo del carrito» y «Los productos de esta tienda no tienen una forma de entrega en común; haga pedidos separados».

**Causa:** `CartPage.tsx:55` transforma query.data inexistente en null sin distinguir query.error; la lista de ofertas activas y sus entregas se calcula con esa ausencia. El mensaje es incorrecto para un error temporal de infraestructura.

**Impacto:** invita al comprador a eliminar un artículo todavía disponible y a desarmar su compra. No hay reintento específico de la consulta fallida.

**Corrección:** diferenciar cargando, error recuperable, 404/inactivo y producto disponible. Mantener las líneas, bloquear solo el pago y ofrecer Reintentar. Evidencia: `cart-product-503` en `.local/ui-audit/failures.json`. Relación: A10:2025.

### F16 — P2 — La agenda de servicios queda vacía ante un error

**Confirmado con respuesta 503 simulada:** la ficha de Detailing antes de las fotos mostró «Horas disponibles» sin horas, sin aviso de error y sin botón de reintento al fallar la consulta de disponibilidad.

**Evidencia:** `frontend/apps/portal-cliente/src/pages/servicios/servicesUi.tsx:334` consulta la disponibilidad; el componente SlotPicker representa carga y cero resultados, pero no availability.error. Captura: `.local/ui-audit/service-availability-error.png`; secuencia: `.local/ui-audit/failures.json`.

**Corrección:** mostrar un estado de fallo distinto de «sin horas disponibles», permitir reintentar y anunciar el estado a tecnologías de asistencia. Evitar que el cliente interprete un servicio averiado como una agenda sin cupo. Relación: A10:2025.

### F17 — P2 — Algunas etiquetas de servicios no alcanzan el contraste mínimo

**Medido sobre estilos calculados:** texto rgb(0,127,117) sobre rgb(227,242,239) produce aproximadamente 4,24:1. Se observó en «Sugerido para usted», «Aliado verificado» y texto de la llamada al informe. Las etiquetas m-svc-flag usan 11,2 px, por lo que no califican como texto grande.

**Evidencia:** `frontend/apps/portal-cliente/src/pages/servicios/servicios.css:186`, variables --svc-jade y --svc-jade-l. Resultados en `.local/ui-audit/layout.json`, a 360, 768 y 1280 px. Se excluyeron del cálculo automático fondos con imágenes/transparencias y candidatos cuyo color moderno no estaba soportado por el analizador; no se considera esta comprobación una auditoría completa de contraste.

**Corrección:** ajustar el color de texto/fondo hasta al menos 4,5:1 para texto normal y volver a comprobar estados y temas. Referencia: [WCAG 2.2, criterio 1.4.3](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum).

### F18 — P2 — El control de ubicación se recorta en móvil

**Confirmado a 360 px, en español:** el botón «Indique su ubicación para ver los más cercanos» empieza en x=16 y termina aproximadamente en x=390,6. Su extremo derecho queda fuera de la pantalla, aunque document.scrollWidth siga siendo 360 por el recorte del contenedor.

**Evidencia:** `frontend/apps/portal-cliente/src/components/location/location.css:89` impone white-space: nowrap a m-nearby-controls__set. Captura: `.local/ui-audit/360-search.png`; geometría: `.local/ui-audit/mobile-and-dialog.json`.

**Corrección:** permitir salto de línea o usar un texto corto como «Ver los más cercanos», limitar max-width y comprobar el ancho mínimo. Las filas de chips con scroll horizontal intencionado son otro comportamiento y no se contabilizan como este defecto.

### F19 — P3 — El idioma seleccionado se pierde al entrar al login

**Observado:** con el portal configurado en español mediante su preferencia de idioma, el formulario de Keycloak apareció en inglés en un navegador cuyo idioma era inglés. La pantalla previa estaba en español.

**Evidencia:** `login-form-observed` en `.local/ui-audit/interactions.json`; los helpers de `frontend/packages/ui/src/auth.tsx` no envían ui_locales a partir del idioma activo de i18n. El proveedor puede decidir el idioma usando sus propias preferencias, distintas de las del portal.

**Corrección:** propagar el idioma activo a autorización y registro con el parámetro OIDC correspondiente, y comprobar recuperación de contraseña/errores del proveedor. No basta con traducir la SPA.

### F20 — P2, condicionado a configuración — La eliminación de cuenta no ofrece un contacto accionable

**Observado en esta demo:** `/eliminar-mis-datos` indica contactar al soporte desde el correo de la cuenta, pero no proporciona correo, enlace de soporte ni WhatsApp en el bloque de solicitud. Se muestra el texto genérico porque no están configuradas las opciones de contacto.

**Evidencia:** `frontend/apps/portal-cliente/src/pages/DataDeletionPage.tsx` elige correo, WhatsApp o texto genérico. La configuración permite que ambos destinos estén vacíos. Texto observado: `.local/ui-audit/public-routes.json`.

**Impacto:** el cliente conoce la instrucción pero no puede ejecutar el siguiente paso desde esa página. No se afirma que producción tenga la misma configuración ni se emite una conclusión jurídica.

**Corrección:** exigir al menos un canal válido para ese flujo antes de desplegar y mostrar un enlace directo. Puede mantenerse el proceso manual si ofrece un punto de contacto claro y seguimiento.

### F21 — P3 — Financiamiento marca una simulación como terminada antes de introducir el precio

**Confirmado:** al abrir `/financiamiento` sin precio, el indicador anuncia «Simulación (completado)» y «Comparar bancos (paso actual)», mientras el cuerpo pide introducir el precio para comparar.

**Evidencia:** `frontend/apps/portal-cliente/src/pages/credit/CreditSimulatorPage.tsx:53` define simulation como done y compare como current de forma fija. Texto observado en `.local/ui-audit/public-routes.json`.

**Corrección:** derivar el progreso de la información disponible: simulación actual hasta tener entradas válidas y comparación actual cuando exista un resultado. Evitar que una persona que entra directamente crea que omitió un paso.

## Fricción visual y arquitectura de información

La identidad visual es consistente: tipografía, botones, tarjetas, color de marca y jerarquía general se conservan entre módulos. Las rutas inspeccionadas no presentaron una pantalla rota de forma general. La mayor fricción observada está en la cantidad de elementos antes de los resultados y en los estados de recuperación.

En la búsqueda a 360×900, en español y sin ubicación guardada, la primera tarjeta empieza aproximadamente a y=783 y su título a y=1068. El primer pantallazo enseña principalmente cabecera, migas, pestañas, título, buscador, familias, filtros, atajos, conteo, ubicación y orden. Es una oportunidad de mejorar el acceso al inventario: compactar encabezado y agrupar controles secundarios, manteniendo visibles búsqueda, filtros y cantidad. No se atribuye una tasa de abandono sin mediciones de usuarios. Evidencia: `mobile-search-360-es` y captura `360-search.png`.

Los chips horizontales funcionan como un carrusel de opciones, pero esconden categorías fuera del primer ancho y no muestran barra de desplazamiento. Conviene añadir una pista visual del desplazamiento y comprobar su descubrimiento con usuarios. No se considera que todo elemento fuera del ancho de pantalla sea un error si pertenece a ese carrusel desplazable.

Para vender, el indicador agrupa pasos en cuatro etapas, lo cual facilita la lectura, pero el mensaje de guardado debe corresponder exactamente a lo persistido y proteger también salidas ajenas al indicador. Para comprar y reservar, la confirmación del resultado y una salida recuperable tras fallos tienen mayor prioridad que cambios estéticos.

## Seguridad: brechas de endurecimiento y límites

### S01 — P2 — Validación de destinos de pago demasiado amplia

`frontend/packages/api/src/hostedCheckout.ts:38` acepta cualquier URL HTTPS como acción de formulario. La comprobación ejecutada sobre la función real acepta un dominio HTTPS ajeno al procesador y rechaza javascript:. `frontend/packages/api/src/payments.ts:22` aplica una regla igualmente amplia a checkout y documentos. `PartyReviewPage.tsx:317` navega directamente a checkoutUrl sin ese helper.

La CSP del portal restringe form-action a los procesadores configurados, lo que mitiga el formulario si la cabecera está activa. Esa directiva no constituye una lista de destinos para toda navegación mediante location.assign. Una respuesta de API controlada o una configuración incorrecta sería una precondición; **no se demostró una redirección controlable por un visitante**.

Recomendación: listas explícitas por finalidad y entorno, rutas internas normalizadas para pagos locales y validación coherente en todos los puntos de salida. La lista debe admitir únicamente los proveedores que realmente se utilicen. Relación: A06:2025/A08:2025, como defensa adicional.

### S02 — P2 — CI sin análisis explícito de dependencias ni E2E del frontend raíz

`.github/workflows/ci.yml` define typecheck, pruebas y build; además ejecuta Semgrep y gitleaks. No contiene un paso explícito de auditoría de dependencias/SCA ni un trabajo E2E. No se ejecutó npm audit y **no se atribuye ninguna CVE a los paquetes instalados**.

La copia anidada sí contiene `motorai-catalogo/frontend/e2e/README.md`, pero eso no demuestra ejecución en el CI de la raíz. Las acciones usan etiquetas y la descarga del binario gitleaks en CI no verifica un checksum en el script mostrado.

Recomendación: SCA con política de revisión por impacto y exposición; revisión de actualizaciones; fijar acciones por commit y verificar descargas de herramientas. Incorporar recorridos E2E y accesibilidad al proyecto que realmente se despliega. Relación: A03:2025.

### S03 — P3 — Errores del frontend sin telemetría central configurada

`frontend/packages/ui/src/components/errorBoundary.tsx:54` solo registra errores en console.error; el propio comentario indica ausencia de servicio de reporte. Esto no permite detectar sistemáticamente pantallas rotas, fallos de carga de chunks ni abandono asociado a errores de interfaz. El backend podría tener mecanismos adicionales fuera de este alcance.

Recomendación: reporte de errores con versión de despliegue e identificador de correlación, redactando tokens, documentos y datos personales. Combinarlo con métricas de fallos de carga, subida y navegación. Relación parcial: A09:2025.

### Decisión arquitectónica que conviene documentar

`frontend/packages/ui/src/auth.tsx:13` guarda la sesión OIDC en sessionStorage. Sobrevive a recargas y queda accesible al JavaScript del origen; una XSS podría acceder a ella. **Esto no demuestra una XSS ni convierte por sí solo al proyecto en vulnerable.** La CSP y evitar HTML ejecutable son defensas relevantes. Para áreas de mayor sensibilidad se puede evaluar un BFF con cookies HttpOnly, junto con su diseño de CSRF y sesiones; no basta con cambiar el almacenamiento de forma aislada.

## Controles positivos observados

- Autenticación OIDC con flujo de código, PKCE por defecto de la librería, renovación y revocación al cerrar sesión.
- `safeReturnTo()` rechaza destinos externos, barras invertidas y caracteres de control; se comprobó el rechazo de una URL que comienza con doble barra.
- Cliente API con Bearer en cabecera, credentials omit y no-store; los tokens no se agregan a la URL.
- Backend con comprobaciones de rol y distinción entre respuesta pública y privilegiada en los recursos inspeccionados; no se considera la ocultación de botones una autorización.
- CSP configurada con script-src self, object-src none, frame-ancestors none y lista de destinos de formulario. El portal permite wasm-unsafe-eval para MediaPipe, sin habilitar eval de JavaScript por esa expresión.
- Cabeceras de seguridad incluidas por location en el nginx que usa el Dockerfile, y HSTS en Caddy. El archivo antiguo `frontend/nginx.conf` es diferente; no debe confundirse con `frontend/nginx/default.conf`, que copia la imagen actual.
- MediaPipe servido desde el propio origen y comprobación de integridad del modelo durante build.
- Restricciones por IP para administración configuradas en el borde; pendiente comprobar las efectivas en el despliegue.
- Límites y validaciones de archivo en el frontend, subida prefirmada y confirmación posterior en el servidor. La validación del navegador complementa a la del backend.
- Componentes de formulario con etiquetas y mensajes asociados; modales con manejo de foco; menús con Escape; migas y memoria de búsqueda/scroll; carga diferida por ruta y pantalla de recuperación de errores.
- No se encontraron usos de dangerouslySetInnerHTML o innerHTML en las fuentes revisadas de apps y paquetes. Esto es una observación acotada, no una garantía de ausencia de XSS.

### Controles comprobados sobre la demo

- El portal y el backoffice entregaron CSP, X-Frame-Options DENY, nosniff, Referrer-Policy, Permissions-Policy y Cross-Origin-Opener-Policy en sus documentos HTML. La CSP del backoffice no incluye wasm-unsafe-eval; la del portal sí, para su uso de WebAssembly. Las políticas de cámara/micrófono difieren según la aplicación, como prevé la configuración.
- GET anónimo, sin cabecera Origin externa, a `/api/me/profile`, `/api/me/parts/orders` y `/api/backoffice/listings` respondió 401. Es una muestra de endpoints, no prueba de autorización de todos los recursos.
- Esas consultas con Origin `https://untrusted.example` respondieron 403 y no entregaron Access-Control-Allow-Origin. No se observó CORS permisivo para ese origen concreto.
- `/api/q/openapi` respondió 404. No se exploró el espacio completo de endpoints internos.
- El backoffice anónimo mostró la barrera de autenticación. La cuenta ficticia de operador accedió a Anuncios, Verificación de identidad, Citas y Cobros; `/audit-log` mostró «Acceso no permitido», tanto a 1280 como a 390 px. La prueba no intentó aprobar, rechazar, cobrar ni reembolsar.
- No se registraron excepciones JavaScript en las series públicas iniciales ni en las pantallas de backoffice inspeccionadas. No aparecieron controles interactivos sin nombre en los árboles de accesibilidad de esas series. Los estados y controles creados después de otras interacciones no quedan cubiertos automáticamente por ese resultado.
- El panel de filtros móvil abrió con foco dentro del diálogo. Con una pulsación real de Escape mediante el protocolo de entrada, se cerró y devolvió el foco a «Filtros (0)». Evidencia: `.local/ui-audit/dialog-keyboard.json`.
- El hook de última verificación de identidad trata 404 como ausencia normal y devuelve null, sin convertirla en un error de pantalla. Se contrastó el código con una respuesta interceptada; no se cuenta como hallazgo negativo.

## Lectura frente a OWASP

Se usa [OWASP Top 10:2025](https://top10.owasp.org/2025/) para clasificar riesgos y [ASVS 5.0.0](https://asvs.owasp.org/) como marco de verificación. El Top 10 es un documento de concienciación; para una evaluación verificable hacen falta requisitos y evidencias de prueba, como los de ASVS.

| Categoría 2025 | Evaluación en este alcance |
| --- | --- |
| A01 Control de acceso | Controles de servidor observados; pendiente corregir aislamiento/invalidez de caché F01 y probar autorización por recurso. |
| A02 Configuración | Cabeceras y rechazo de un origen externo comprobados en la demo; falta verificar producción y cobertura completa de rutas. |
| A03 Cadena de suministro | Lockfile y CI presentes; falta evidencia de SCA y endurecimiento S02. |
| A04 Protección criptográfica | HTTPS/HSTS configurados; no se verificó transporte ni almacenamiento del despliegue. No se emite un dictamen integral. |
| A05 Inyección | Renderizado React y CSP son favorables; no se confirmó XSS. Falta verificación dinámica y cobertura de todas las fuentes y destinos. |
| A06 Diseño inseguro | Brechas de recuperación, conservación y confirmación de acciones; privacidad F13 y destinos de pago amplios S01. |
| A07 Autenticación | OIDC y renovación presentes; revisar F01 y comportamiento de sesión expirada. |
| A08 Integridad de software/datos | Control del modelo y pagos confirmados por servidor en los flujos observados; endurecer destinos S01. Sin verificación integral. |
| A09 Registro y alertas | Consola del frontend sin reporte central S03; monitoreo del backend fuera del análisis completo. |
| A10 Condiciones excepcionales | Brechas en carga/guardado y límites de espera F03/F05; errores simulados reproducidos en privacidad, carrito y agenda, F13/F15/F16. |

**Resultado:** controles parciales favorables con brechas pendientes. No corresponde asignar un porcentaje ni afirmar «cumple OWASP» a partir de esta revisión.

## Secuencia recomendada y criterios de aceptación

1. **Evitar pérdida y retención indebida de datos:** F01–F04, F12 y F13. Cambiar de contexto de sesión elimina datos privados; guardar no elimina ventanas existentes; una carga fallida nunca se interpreta como configuración vacía; salir conserva o pide resolver los cambios; borrar datos solo se confirma tras completarse.
2. **Conservar la compra y explicar su resultado:** F14–F16. Toda reserva aceptada termina en una confirmación estable; un 503 permite reintentar sin pedir que se elimine el producto; una agenda averiada explica el error.
3. **Evitar bloqueos de espera:** F05 y F08. Una transferencia estancada termina con una acción recuperable; el resto de la cola no queda indefinidamente bloqueado; la información principal no depende innecesariamente de un módulo lento.
4. **Hacer predecible y accesible la búsqueda:** F06, F07, F10, F17 y F18. Páginas fuera de rango tienen salida; el total corresponde al filtro vigente; las flechas no interfieren fuera de resultados; los textos alcanzan el contraste mínimo y los controles caben a 360 px.
5. **Cerrar brechas operativas y de continuidad:** F09, F11, F19–F21 y S01–S03. Liberación de fotos descartadas; cola correcta con StrictMode; idioma coherente; canal de privacidad utilizable; progreso real del financiamiento; destinos externos permitidos por finalidad; SCA y recorridos automáticos ejecutados por CI; errores visibles para soporte sin PII.

Se completó la revisión estática y la ampliación dinámica documentada en este informe. Quedan fuera de lo acreditado: compilación del código raíz, pruebas unitarias del repositorio, cobertura completa de endpoints/roles, ciclo de pago real, verificación de todas las mutaciones, lector de pantalla, zoom de navegador al 200 %, auditoría WCAG completa, perfilado de memoria y métricas LCP/INP/CLS representativas de clientes. Tampoco se evaluó producción. Son límites del dictamen; no deben presentarse como comprobaciones aprobadas.

Para validar las correcciones se recomienda convertir primero los casos reproducidos en pruebas de regresión del proyecto que se despliega y ejecutar la verificación de seguridad de producción con su proxy, dominio y proveedor de identidad reales.
