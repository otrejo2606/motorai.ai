# Spec · captacion-mercado

### Requirement: El anuncio publicado no vence
#### Scenario: Recordatorio de disponibilidad
- GIVEN un anuncio publicado sin confirmar hace 30 días
- WHEN corre el job de disponibilidad
- THEN el vendedor recibe una notificación con enlaces para confirmar o marcar vendido
#### Scenario: Pausa por silencio
- GIVEN dos recordatorios sin respuesta y otro intervalo vencido
- THEN el anuncio pasa a PAUSED, sale de la búsqueda y el vendedor lo reactiva con un clic, sin costo
#### Scenario: Un GET nunca cambia el anuncio
- WHEN se abre el enlace del correo
- THEN solo se muestra la confirmación; el cambio requiere un POST

### Requirement: Alertas y favoritos
#### Scenario: Anuncio nuevo que calza
- GIVEN una búsqueda guardada activa
- WHEN se publica un anuncio que calza
- THEN el comprador recibe un aviso (bandeja y correo si lo tiene activo)
#### Scenario: Rebaja
- WHEN el vendedor baja el precio de un anuncio que otros guardaron
- THEN ellos reciben aviso y la tarjeta muestra "Bajó de precio" 14 días

### Requirement: Referidos y destacados gratis
#### Scenario: Recompensa
- GIVEN un usuario que se registró con un código
- WHEN publica su primer anuncio
- THEN quien lo invitó recibe un crédito de destacado de 7 días, salvo que ya alcanzó el máximo del mes

### Requirement: Importar sin copiar sitios ajenos
#### Scenario: Texto pegado
- WHEN el vendedor pega el texto de su anuncio
- THEN se sugieren los datos y las URL se ignoran
