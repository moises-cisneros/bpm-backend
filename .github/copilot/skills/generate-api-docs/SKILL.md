# SKILL.md — generate-api-docs

## ¿Qué hace esta Skill?

Genera la documentación OpenAPI (Markdown) de los endpoints REST de `bpm-backend` para los consumidores: frontend web, mobile y AI service.
Esto es vital porque FlowGov utiliza una base de datos **MongoDB** con diseño *Schema-on-read*. El contrato API (REST) es la **única barrera de validación** para garantizar la integridad de los datos antes de la persistencia.

## Cuándo iterar

- Se agrega un nuevo endpoint.
- Se modifica un DTO de request/response.
- Se cambia la seguridad (roles) de un endpoint.

## Checklist de generación

- [ ] Extraer todos los controllers de `bpm-backend/src/main/java/com/software/bpm_backend/controller/` y entidades en `domain`.
- [ ] Para cada endpoint, documentar: método HTTP, path, roles permitidos (`@RequiresRole`), request body (DTO), response exitoso y errores (400, 401, 403).
- [ ] Generar `api-web.md` (endpoints para Angular: políticas, dashboard, procesos, tareas, etc.) en `bpm-web/docs/api/` o raíz.
- [ ] Generar `api-mobile.md` (endpoints para Flutter: trámites, tareas priorizadas, subir documentos) en `bpm_mobile_flutter/docs/api/` o raíz.
- [ ] Generar `api-ai.md` (MCP tools, webhooks) en `bpm-ai-service/docs/api/` o raíz.
- [ ] Documentar también eventos de **WebSockets (STOMP)** en `api-async.md`.

## Cómo usar la Skill con Copilot

```
@generate-api-docs Genera la documentación API actualizada para todos los consumidores. 
Basarse en el código actual de bpm-backend y en database.md.
```

## Reglas Críticas

- **No inventes rutas.** Si ya existen en Spring Boot, documéntalas. Si no existen, diseña la ruta siguiendo estándares RESTful.
- **Consistencia con MongoDB:** Los DTOs documentados deben cuadrar 100% con los documentos de `database.md`.

## Scripts

- (Opcional) `scripts/check-api-docs.sh`: verifica que los archivos generados no estén vacíos.
