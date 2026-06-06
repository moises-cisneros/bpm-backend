# changelog.md — bpm-backend

**Repositorio:** `bpm-backend`

---

## [2.0.0] — Junio 2026 — Ciclo 2

### Agregado

- Motor de Workflow con soporte de flujos FORK/JOIN paralelos.
- Exposición de MCPs (Tools HTTP) para integración con `bpm-ai-service`.
- Gestión documental con AWS S3 (reemplaza GridFS).
- Colección `document_audit_logs` con inmutabilidad garantizada.
- Endpoint `execute_mongo_query` (Tool MCP de solo lectura) para reportes generados por IA.
- Predicciones ML almacenadas en colección `ml_predictions` (caché de resultados del microservicio TensorFlow).
- WebSocket STOMP para notificaciones de actividades a funcionarios.
- Arquitectura de Feature Flags con Harness SDK.

### Modificado

- Modelo de documento `Policy`: añadido campo `documentPermission` por nodo, `prerequisites` para JOIN, versionado inmutable.
- Modelo de documento `ProcessInstance`: añadido `parallelActiveNodeIds` para soporte de flujos paralelos, `client` como objeto embebido.
- `TaskRecord`: añadido `audioOriginalUrl` para integración con IA de voz.

### Implementado en Sesión Actual (BE-01 a BE-48)

- **Épica 1**: Implementado CRUD y versionado inmutable de Políticas. STOMP WebSocket endpoints y servicio para edición colaborativa en tiempo real (DiagramPersistenceCoordinator). Implementados endpoints MCP (apply_diagram_operation, get_form_schema) asegurados por X-MCP-Api-Key.
- **Épica 2**: Implementado CRUD completo de Departamentos con prevención de borrado. Agregado formSchema con validación estricta de tipos.
- **Épica 3**: Implementado flujo de workflow (TramiteService), claimTaskUseCase y state machine. Endpoint para estado de cliente. Notificaciones a funcionarios por WebSocket.
- **Épica 4**: Implementado DocumentService integrado con S3 (Presigned URLs). Añadido permisos a Node y servicio estricto inmutable DocumentAuditLog.
- **Épica 7**: Implementado controlador de Reportes (ReportController) para ejecutar MongoDB aggregation pipelines readonly creados por IA.
- **Épica 8**: Implementado caché y background job de KPIs. Endpoints de persistencia y consumo de ML Predictions.
- **Épica 9**: Actualizado sistema Auth con Refresh Tokens, y agregada la anotación @RequiresRole junto con su Aspecto. Agregado ROLE_CLIENTE y seeded en DatabaseSeeder para pruebas de Seguimiento de Trámite.

---

## [1.0.0] — Ciclo 1 (Primer Parcial)

### Agregado

- CRUD básico de Políticas de Negocio.
- CRUD de Departamentos y Usuarios.
- Autenticación JWT con roles básicos.
- Motor de Workflow básico (solo flujo secuencial).
- API REST de Trámites e inicio de proceso.
- WebSocket básico para diagrama colaborativo.
