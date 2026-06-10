# memory-bank.md — bpm-backend

**Repositorio:** `bpm-backend`  
**Última actualización:** Junio 2026

---

## 🧠 Decisiones Arquitectónicas Registradas

### ADR-001: Embeber nodos y aristas dentro del documento `Policy`

- **Decisión:** Los nodos y aristas del grafo de política se almacenan como arrays embebidos en el documento `Policy`, no como colecciones separadas.
- **Razón:** El grafo siempre se lee y escribe completo (editor de diagrama). Separarlo en colecciones causaría N+1 queries y complejidad innecesaria.
- **Trade-off:** Los documentos de política con muchos nodos (>200) podrían superar el límite de 16MB de MongoDB. **Mitigación:** Se establece un límite de 150 nodos por política en la capa de validación.
- **Estado:** ✅ Activo

### ADR-002: Embeber `taskRecords[]` dentro de `ProcessInstance`

- **Decisión:** El historial de tareas de un trámite se almacena embebido en el documento `ProcessInstance`.
- **Razón:** Atomicidad ACID garantizada: completar tarea y avanzar al siguiente nodo se ejecuta en un único `updateOne()`, evitando estados inconsistentes.
- **Trade-off:** Si un trámite tiene muchos nodos en muchas iteraciones, el documento puede crecer. **Mitigación:** Límite de 500 registros de tareas por instancia; trámites completados se archivan.
- **Estado:** ✅ Activo

### ADR-003: Desnormalización de `departmentName` en `TaskRecord`

- **Decisión:** Al crear una instancia de trámite, se copia el `departmentName` del nodo de la política al `TaskRecord`.
- **Razón:** Permite que el dashboard del funcionario consulte sus tareas sin necesidad de un join con la política. Optimiza la query más frecuente del sistema.
- **Trade-off:** Si se renombra un departamento, los registros históricos muestran el nombre antiguo. Esto es aceptable (auditoría histórica inmutable).
- **Estado:** ✅ Activo

### ADR-004: Inmutabilidad de políticas PUBLISHED (Document Versioning Pattern)

- **Decisión:** Una política `PUBLISHED` no puede editarse. Cualquier cambio crea una nueva versión con `status: DRAFT` y `version: N+1`. **Se prohíbe el uso de campos de caducidad como `valid_until` o `expiration_date` en políticas.**
- **Razón:** Los trámites en curso referencian una versión específica de la política. Modificar la política en uso rompería la consistencia del flujo activo.
- **Estado:** ✅ Activo

### ADR-005: MCPs expuestos como endpoints HTTP internos (no protocolo MCP nativo)

- **Decisión:** Las herramientas (Tools) que el AI Service necesita consumir se exponen como endpoints REST en `/api/mcp/tools/{toolName}` con autenticación por API Key, no usando un servidor MCP nativo (stdio/SSE).
- **Razón:** Spring Boot no tiene soporte nativo para el protocolo MCP. Exponer HTTP es más simple, seguro y mantenible en este stack.
- **Trade-off:** No es compatible con clientes MCP nativos (Claude Desktop). Solo funciona para integración server-to-server.
- **Estado:** ✅ Activo

### ADR-006: `document_audit_logs` es una colección de solo escritura

- **Decisión:** Ningún servicio debe tener permisos de UPDATE o DELETE sobre `document_audit_logs`. El rol MongoDB de la aplicación excluye explícitamente estas operaciones sobre esa colección.
- **Razón:** Requisito de auditoría e inmutabilidad (CU-11). Los registros de auditoría deben ser a prueba de manipulación. La acción `ONLYOFFICE_SAVE` también se registra aquí.
- **Estado:** ✅ Activo

### ADR-007: Migración de Etherpad a OnlyOffice Docs — Gestión Documental Colaborativa

- **Contexto:** El proyecto utilizó inicialmente Etherpad (contenedor Docker, API HTTP, iframe) como solución para edición colaborativa de documentos.
- **Decisión:** Se abandona Etherpad y se migra a **OnlyOffice Docs (Community Edition)** para la edición colaborativa de documentos `.docx` y `.pdf` dentro del trámite.
- **Motivo del cambio:**
  1. **Compatibilidad de formatos:** OnlyOffice soporta nativamente `.docx`, `.pdf`, `.xlsx`, `.pptx` — formatos de uso institucional. Etherpad solo maneja texto plano (`.txt`/`.etherpad`).
  2. **Persistencia bajo demanda:** OnlyOffice **no almacena archivos permanentemente**. Al cerrar la sesión, dispara un Webhook (Callback) hacia el backend, que guarda el archivo modificado en S3. Etherpad requería lógica adicional para exportar y persistir.
  3. **Sin autenticación de terceros:** La integración se realiza completamente con JWT interno entre Spring Boot y el Document Server. No se requiere autenticación de Google/Microsoft del usuario final.
  4. **Permisos granulares:** El campo `documentPermission` del nodo (`VIEW_ONLY`, `VIEW_EDIT`, `FULL_ACCESS`) se mapea directamente al modo del editor OnlyOffice (`view` / `edit`), eliminando la lógica de permisos en el iframe.
- **Impacto técnico:**
  - `OnlyOfficeService.java`: Token Builder (genera JWT firmado con la URL de S3 y permisos del nodo).
  - `OnlyOfficeController.java`: Endpoint `GET /api/onlyoffice/config` + Webhook `POST /api/webhooks/onlyoffice`.
  - El Webhook dispara `S3Client.putObject()` (overwrite) + `AuditLogService.log(ONLYOFFICE_SAVE)`.
  - Angular ya no usa `DomSanitizer` para iframes de Etherpad; carga el script `api.js` del Document Server.
- **Estado:** ✅ Activo — Etherpad completamente descartado del stack.

---

## 📚 Aprendizajes y Patrones Validados

### STOMP + SockJS en Spring Boot

- **Patrón validado:** Usar `SimpMessagingTemplate.convertAndSend()` desde un `@Service` (no desde el `@Controller`) permite notificar desde cualquier parte del ciclo de negocio (p.ej., desde `WorkflowEngine` después de completar una transición).
- **Gotcha:** En entornos con múltiples instancias del servidor, se necesita un message broker externo (Redis pub/sub o RabbitMQ STOMP) para que el broadcast llegue a todos los clientes conectados en diferentes nodos.

### JWT con Refresh Token

- **Patrón:** El `accessToken` dura 15 minutos. El `refreshToken` dura 7 días. El refresh token se almacena en MongoDB (colección `refresh_tokens`) para poder invalidarlo en logout.
- **Gotcha:** No almacenar el refresh token en el JWT mismo; debe estar en la BD para soporte de revocación.

### Motor de Workflow — Flujos Paralelos (FORK/JOIN)

- **Patrón:** Al encontrar un nodo `FORK`, se activan **todos** los nodos sucesores simultáneamente, añadiéndolos a `parallelActiveNodeIds`. Un nodo `JOIN` verifica que **todos** los nodos de sus `prerequisites` estén en estado `COMPLETED` antes de avanzar.
- **Gotcha:** Race condition si dos funcionarios completan sus ramas paralelas casi simultáneamente. **Solución:** Usar transacciones MongoDB (multi-document sessions) al actualizar `ProcessInstance`.

### OnlyOffice Webhook — Validación del Callback

- **Patrón:** El Webhook de OnlyOffice (`POST /api/webhooks/onlyoffice`) se valida de dos formas: (1) verificando que el header `Authorization: Bearer <token>` sea un JWT válido firmado con `ONLYOFFICE_JWT_SECRET`, y (2) verificando que el `status` del payload sea `2` (indica que hay una nueva versión del documento disponible para guardar).
- **Gotcha:** OnlyOffice puede enviar el Webhook múltiples veces si no recibe un HTTP 200 de respuesta. **Solución:** Responder inmediatamente con `{"error": 0}` antes de iniciar la descarga y el overwrite en S3 de forma asíncrona.

---

## 🔗 Integraciones Conocidas

| Servicio Externo | Protocolo | Propósito |
|---|---|---|
| `bpm-ai-service` | HTTP POST `/api/mcp/tools/*` | AI consume datos del backend |
| MongoDB Atlas | Spring Data | Persistencia principal |
| AWS S3 | AWS SDK v2 | Almacenamiento de archivos (upload, presigned URLs, overwrite por OO Webhook) |
| OnlyOffice Document Server | JWT Config API + Webhook HTTP POST | Edición colaborativa de documentos |
| Harness | SDK Java | Feature Flags |

---

## ⚠️ Deuda Técnica y Notas Pendientes

- [ ] **Rate limiting** en endpoints de upload de documentos (evitar abuso).
- [ ] **Pagination cursor-based** en la consulta de `taskRecords` para trámites con muchas actividades.
- [ ] **Compresión** de documentos grandes antes de subir a S3.
- [ ] **Circuit breaker** (Resilience4j) en llamadas al AI Service por si éste está caído.
- [ ] **Retry asíncrono** en el Webhook de OnlyOffice: si el overwrite en S3 falla, reintentar con backoff exponencial y alertar por log.
- [ ] Evaluar migración a **reactive stack** (Spring WebFlux) si el número de conexiones WebSocket concurrentes supera 5,000.
- [ ] **Whitelist de IPs** para el endpoint del Webhook de OnlyOffice, restringiendo el acceso solo al Document Server en producción.

## Prácticas de Calidad (Skills)

- **endpoint-audit**: Ejecutar `harness/skills/endpoint-audit/scripts/audit-endpoints.sh` y `check-mcp-security.sh` para verificar anotaciones de Spring y seguridad de MCPs.
