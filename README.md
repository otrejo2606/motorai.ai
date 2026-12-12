# Motoria

Marketplace de vehículos con datos del registro oficial, certificación e inspección.

## Probarlo en 1 comando

```bash
cd deploy/demo
docker compose up --build
```

Después abre http://localhost:5173. Los usuarios y el recorrido sugerido están en
[deploy/demo/README.md](deploy/demo/README.md).

## Estructura

| Carpeta | Contenido |
| --- | --- |
| `backend/` | API Quarkus (Java 17): PostgreSQL, Redis, RabbitMQ, Keycloak, S3 |
| `frontend/` | Monorepo React/Vite: `portal-cliente`, `backoffice` y paquetes compartidos (`api`, `ui`, `i18n`) |
| `ai-system/` | Agentes, prompts y skills para desarrollar con IA |
| `ml/photo-classifier/` | Clasificador del ángulo de las fotos (YOLO) y la canalización de datos de Open Images |
| `deploy/demo/` | Demo local con Docker Compose |
| `openspec/` | Especificaciones y tareas por cambio |
