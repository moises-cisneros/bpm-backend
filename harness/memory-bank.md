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
- **Razón:** Las tareas de un trámite son datos exclusivos de esa instancia. Nunca se consultan de forma aislada entre trámites.
- **Trade-off:** Si un trámite tiene muchos nodos en muchas iteraciones, el documento puede crecer. **Mitigación:** Límite de 500 registros de tareas por instancia; trámites completados se archivan.
- **Estado:** ✅ Activo

### ADR-003: Desnormalización de `departmentName` en `TaskRecord`

- **Decisión:** Al crear una instancia de trámite, se copia el `departmentName` del nodo de la política al `TaskRecord`.
- **Razón:** Permite que el dashboard del funcionario consulte sus tareas sin necesidad de hacer un join con la política. Mejora dramáticamente la performance de la query más frecuente del sistema.
- **Trade-off:** Si se renombra un departamento, los registros históricos muestran el nombre antiguo. Esto es aceptable (auditoría histórica).
- **Estado:** ✅ Activo

### ADR-004: Inmutabilidad de políticas PUBLISHED

- **Decisión:** Una política `PUBLISHED` no puede editarse. Cualquier cambio crea una nueva versión con `status: DRAFT`.
- **Razón:** Los trámites en curso referencian una versión específica de la política. Modificar la política en uso rompería la consistencia del flujo activo.
- **Estado:** ✅ Activo

### ADR-005: MCPs expuestos como endpoints HTTP internos (no como protocolo MCP nativo)

- **Decisión:** Las herramientas (Tools) que el AI Service necesita consumir se exponen como endpoints REST en `/api/mcp/tools/{toolName}` con autenticación por API Key, no usando un servidor MCP nativo (stdio/SSE).
- **Razón:** Spring Boot no tiene soporte nativo para el protocolo MCP. Exponer HTTP es más simple, seguro y mantenible en este stack.
- **Trade-off:** No es compatible con clientes MCP nativos (Claude Desktop). Solo funciona para integración server-to-server.
- **Estado:** ✅ Activo

### ADR-006: `document_audit_logs` es una colección de solo escritura

- **Decisión:** Ningún servicio debe tener permisos de UPDATE o DELETE sobre `document_audit_logs`. El rol MongoDB de la aplicación excluye explícitamente estas operaciones sobre esa colección.
- **Razón:** Requisito de auditoría e inmutabilidad (CU-11). Los registros de auditoría deben ser a prueba de manipulación.
- **Estado:** ✅ Activo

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

---

## 🔗 Integraciones Conocidas

| Servicio Externo | Protocolo | Propósito |
|---|---|---|
| `bpm-ai-service` | HTTP POST `/api/mcp/tools/*` | AI consume datos del backend |
| MongoDB Atlas | Spring Data | Persistencia principal |
| AWS S3 | AWS SDK v2 | Almacenamiento de archivos |
| Harness | SDK Java | Feature Flags |

---

## ⚠️ Deuda Técnica y Notas Pendientes

- [ ] **Rate limiting** en endpoints de upload de documentos (evitar abuso).
- [ ] **Pagination cursor-based** en la consulta de `taskRecords` para trámites con muchas actividades.
- [ ] **Compresión** de documentos grandes antes de subir a S3.
- [ ] **Circuit breaker** (Resilience4j) en llamadas al AI Service por si éste está caído.
- [ ] Evaluar migración a **reactive stack** (Spring WebFlux) si el número de conexiones WebSocket concurrent supera 5,000.
