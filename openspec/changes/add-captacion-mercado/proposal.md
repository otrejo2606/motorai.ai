# add-captacion-mercado

## Por qué

Para ganar el mercado de usados en Costa Rica, Motoria necesita más inventario, compradores que vuelvan solos y
vendedores que vean resultados. Hoy el anuncio no vence (bien), pero no hay forma de saber si el carro sigue a la
venta; el comprador no puede guardar búsquedas ni favoritos; el vendedor no ve cuántos miran su anuncio; las agencias
cargan carro por carro; y no hay incentivos para traer vendedores.

## Qué cambia

1. **Vigencia hasta la venta**: el anuncio publicado no vence ni se cobra por mantenerlo. Cada 30 días Motoria pregunta
   "¿sigue disponible?" (bandeja y correo con enlace de un clic). Dos recordatorios sin respuesta → el anuncio se
   **pausa** (oculto, no borrado) y vuelve con un clic. Al marcarlo vendido se pregunta si fue por Motoria.
2. **Notificaciones**: bandeja dentro de la app y correo (SMTP configurable; sin SMTP queda solo la bandeja).
3. **Alertas de búsqueda**: el comprador guarda una búsqueda y recibe aviso de los anuncios nuevos que calzan.
4. **Favoritos y "Bajó de precio"**: el vendedor puede bajar el precio de un anuncio publicado; los que lo guardaron
   reciben aviso y la tarjeta muestra el rótulo durante 14 días.
5. **Estadísticas del vendedor**: vistas (30 días), favoritos, comparación con carros similares y posición del precio
   frente al rango recomendado, con la sugerencia de rebaja.
6. **Traer inventario**: (a) el vendedor pega el texto de su anuncio de otro sitio y Motoria arma el borrador
   (sin descargar páginas de terceros); (b) agencias: carga masiva por CSV que crea borradores.
7. **Referidos**: cada usuario tiene un código; cuando un referido publica su primer anuncio, quien lo invitó gana un
   destacado de 7 días (máximo configurable por mes).
8. **Destacados gratis**: de bienvenida (primer anuncio publicado, mientras dure la campaña) e incluido con la
   certificación en taller aliado.
9. **Contenido orgánico**: piezas semanales "resumen" (certificados de la semana, carros bajo un presupuesto, nuevos de
   la semana) con los anuncios reales, que el equipo aprueba como cualquier pieza.

## Impacto

- Migración **V62**. Nuevo estado de anuncio `PAUSED`. Dependencia `quarkus-mailer`.
- Módulos: `listing`, `notification`, `promotion`, `user`, `vehicle` (puerto para registrar placas en la carga masiva).
- Portal: Mis anuncios, estadísticas, favoritos, alertas, notificaciones, referidos, importar, carga CSV.
- Backoffice: crear resúmenes semanales; filtro de anuncios pausados.
