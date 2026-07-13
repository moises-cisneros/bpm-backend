# Changelog — Refactorización Legacy (Sesión 1)

## Modificaciones Realizadas

### Archivos Eliminados (Legacy Code)

- Eliminado `src/main/java/com/software/bpm_backend/document/application/EtherpadService.java`
- Eliminado `src/main/java/com/software/bpm_backend/document/infrastructure/web/EtherpadWebhookController.java`

### Archivos Creados

- `src/main/java/com/software/bpm_backend/shared/config/HarnessClient.java`: Creado para evaluación de Feature Flags según la especificación del sistema.
- `src/main/java/com/software/bpm_backend/document/application/OnlyOfficeService.java`: Lógica core para OnlyOffice, Token Builder y Webhook Async con AWS S3 Overwrite.
- `src/main/java/com/software/bpm_backend/document/infrastructure/web/OnlyOfficeController.java`: Endpoint de configuración firmado con JWT para OnlyOffice.
- `src/main/java/com/software/bpm_backend/document/infrastructure/web/OnlyOfficeWebhookController.java`: Controlador del callback de OnlyOffice.

### Archivos Modificados

- `harness/skills/endpoint-audit/scripts/audit-endpoints.sh`: Actualizado para apuntar a la ruta correcta `com/software/bpm_backend` y soportar `next_line` en la evaluación de `@PreAuthorize`.
- `harness/skills/endpoint-audit/scripts/check-mcp-security.sh`: Actualizado con la ruta real `McpController.java`.
- `src/main/java/com/software/bpm_backend/workflow/infrastructure/web/AuthController.java`: Añadido `@PreAuthorize("permitAll()")` a todos los endpoints públicos.
- `harness/tasks.yaml`: Todas las tareas del bloque de la sesión marcadas como `DONE`.

### Scripts Ejecutados y Resultados

1. **audit-endpoints.sh**: Ejecutado exitosamente. Se encontraron advertencias falsas de `@PreAuthorize` inicialmente (corregidas). Resultado final: `✅ No issues found. All endpoints are properly secured.`
2. **check-mcp-security.sh**: Ejecutado exitosamente. Resultado: `✅ MCP security header present`.

---
*Nota: Queda pendiente la ejecución de la skill generate-api-docs para actualizar la documentación.*
