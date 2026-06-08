# architecture.md — bpm-backend (Spring Boot)

**Proyecto:** FlowGov — Motor de Políticas de Negocio con IA  
**Repositorio:** `bpm-backend`  
**Stack:** Java 17 · Spring Boot 3.x · Spring Security · Spring WebSocket · MongoDB · AWS S3  
**Versión:** 2.0 (Ciclo 1 + Ciclo 2)

---

## 1. Responsabilidades del Repositorio

Este repositorio es el **núcleo transaccional del sistema FlowGov**. Es responsable de:

| Responsabilidad | Descripción |
|---|---|
| Autenticación y Autorización | Emisión y validación de JWT; control de acceso por rol (ADMINISTRADOR, FUNCIONARIO, CLIENTE) |
| Motor de Workflow | Instanciar trámites, calcular nodo activo, ejecutar transiciones (secuencial, condicional, paralelo, iterativo) |
| Persistencia | Lectura y escritura en MongoDB según el modelo de documentos definido (Soft Delete, Extended Reference) |
| Gestión Documental | Upload/Download a AWS S3, Integración API Etherpad y sincronización por Webhook, indexación en MongoDB |
| WebSocket/STOMP | Broadcasting de eventos en tiempo real: cambios de diagrama, notificaciones de tareas, delegación |
| Exposición de MCPs | Exponer herramientas (Tools) consumibles por `bpm-ai-service` vía HTTP (MCP over HTTP) |

---

## 2. Estructura de Paquetes (Clean Architecture)

```
bpm-backend/
├── src/main/java/com/flowgov/
│   ├── BpmBackendApplication.java
│   │
│   ├── config/
│   │   ├── SecurityConfig.java          # Spring Security + JWT Filter
│   │   ├── WebSocketConfig.java         # STOMP/SockJS endpoint config
│   │   ├── MongoConfig.java             # MongoDB template + converters
│   │   ├── S3Config.java                # AWS S3 client bean
│   │   └── McpServerConfig.java         # Configuración MCP Tool registry
│   │
│   ├── domain/                          # Entidades de dominio (POJOs)
│   │   ├── Policy.java
│   │   ├── PolicyNode.java
│   │   ├── PolicyEdge.java
│   │   ├── ProcessInstance.java
│   │   ├── TaskRecord.java
│   │   ├── Document.java
│   │   ├── DocumentAuditLog.java
│   │   ├── User.java
│   │   ├── Department.java
│   │   ├── GeneratedReport.java
│   │   └── MlPrediction.java
│   │
│   ├── repository/                      # Spring Data MongoDB Repositories
│   │   ├── PolicyRepository.java
│   │   ├── ProcessInstanceRepository.java
│   │   ├── DocumentRepository.java
│   │   ├── DocumentAuditLogRepository.java
│   │   ├── UserRepository.java
│   │   └── DepartmentRepository.java
│   │
│   ├── service/                         # Lógica de negocio
│   │   ├── auth/
│   │   │   ├── AuthService.java         # Login, refresh token
│   │   │   └── JwtService.java          # Generar/validar JWT
│   │   ├── workflow/
│   │   │   ├── WorkflowEngine.java      # Motor de transiciones
│   │   │   └── TramiteService.java      # Instanciar/gestionar trámites
│   │   ├── document/
│   │   │   ├── DocumentService.java     # Upload S3, URLs firmadas
│   │   │   └── AuditLogService.java     # Escritura inmutable de logs
│   │   ├── policy/
│   │   │   └── PolicyService.java       # CRUD políticas
│   │   ├── department/
│   │   │   └── DepartmentService.java
│   │   └── mcp/
│   │       └── McpToolService.java      # Herramientas expuestas a la IA
│   │
│   ├── controller/                      # REST Controllers
│   │   ├── AuthController.java
│   │   ├── PolicyController.java
│   │   ├── ProcessController.java
│   │   ├── TaskController.java
│   │   ├── DocumentController.java
│   │   ├── DepartmentController.java
│   │   ├── ReportController.java
│   │   └── mcp/
│   │       └── McpController.java       # Endpoints MCP para el AI service
│   │
│   ├── websocket/
│   │   ├── DiagramEventHandler.java     # Manejo de eventos de diagrama
│   │   ├── NotificationService.java     # Push de notificaciones a funcionarios
│   │   └── dto/
│   │       ├── DiagramEvent.java
│   │       └── ActivityNotification.java
│   │
│   └── security/
│       ├── JwtAuthFilter.java           # Filtro HTTP para validar JWT
│       ├── RoleGuard.java               # Anotación @RequiresRole
│       └── UserPrincipal.java
│
├── src/main/resources/
│   ├── application.yml
│   └── application-prod.yml
│
└── src/test/
    └── java/com/flowgov/
        ├── workflow/WorkflowEngineTest.java
        └── document/DocumentServiceTest.java
```

---

## 3. Modelo de Datos MongoDB (Optimizado)

### Estrategia: Embeber vs. Referenciar

| Relación | Estrategia | Motivo |
|---|---|---|
| `Policy` → `nodes[]` / `edges[]` | **Embeber** | El grafo se lee y escribe siempre completo. Evita N+1 queries. |
| `ProcessInstance` → `taskRecords[]` | **Embeber** | El historial de tareas es exclusivo de esa instancia. |
| `TaskRecord` → `Policy` | **Referenciar** (`policyId`) | La política puede versionar; la instancia guarda solo el ID. |
| `Document` → `ProcessInstance` | **Referenciar** (`tramiteId`) | Los documentos son un agregado independiente (S3 + metadata). |
| `User` → `Department` | **Extended Reference** (`departments: [{dept_id, name}]`) | Para optimizar el login armando el JWT sin `$lookup` extra. |

### 3.1 Colección: `policies`

```json
{
  "_id": "ObjectId",
  "name": "Instalar Medidor",
  "description": "Proceso completo para instalación de nuevo medidor eléctrico.",
  "status": "DRAFT | PUBLISHED | ARCHIVED",
  "hostAdminId": "ObjectId (ref: users)",
  "version": 1,
  "createdAt": "ISODate",
  "updatedAt": "ISODate",
  "nodes": [
    {
      "id": "uuid-local",
      "type": "START | END | ACTION | DECISION | FORK | JOIN | SWIMLANE",
      "label": "Inspección en campo",
      "departmentId": "ObjectId (ref: departments)",
      "departmentName": "Medición (copia desnormalizada)",
      "parentId": "uuid-swimlane | null",
      "formSchema": [
        {
          "fieldId": "uuid",
          "label": "Observaciones",
          "type": "TEXT | NUMBER | DATE | BOOLEAN | SELECT | IMAGE | SIGNATURE",
          "required": true,
          "options": []
        }
      ],
      "documentPermission": "NONE | VIEW_ONLY | VIEW_EDIT | FULL_ACCESS",
      "prerequisites": {
        "mode": "ALL | ANY",
        "nodeIds": ["uuid-A", "uuid-B"]
      }
    }
  ],
  "edges": [
    {
      "id": "uuid",
      "sourceNodeId": "uuid",
      "targetNodeId": "uuid",
      "condition": "campo:operador:valor | null",
      "label": "Aprobado"
    }
  ]
}
```

> **Regla crítica de versionado:** Un documento `PUBLISHED` es **inmutable**. Cualquier edición genera un nuevo documento con `version: N+1` y `status: DRAFT`. Solo el `hostAdminId` puede promover `DRAFT → PUBLISHED`.

### 3.2 Colección: `process_instances`

```json
{
  "_id": "ObjectId",
  "policyId": "ObjectId (ref: policies)",
  "policyVersion": 1,
  "customer": {
    "user_id": "ObjectId(User)",
    "name": "Juan Pérez"
  },
  "status": "ACTIVE | COMPLETED | CANCELLED | BLOCKED",
  "activeNodeIds": ["uuid-actual"],
  "parallelActiveNodeIds": ["uuid-fork-a", "uuid-fork-b"],
  "startedBy": "ObjectId (ref: users)",
  "createdAt": "ISODate",
  "expected_end_date": "ISODate",
  "completedAt": "ISODate | null",
  "taskRecords": [
    {
      "id": "uuid",
      "nodeId": "uuid",
      "departmentName": "Medición",
      "status": "PENDING | AVAILABLE | IN_PROGRESS | COMPLETED | SKIPPED",
      "assigneeId": "ObjectId (ref: users) | null",
      "formData": {},
      "audioOriginalUrl": "s3://bucket/key | null",
      "notes": "Texto libre",
      "startedAt": "ISODate | null",
      "due_date": "ISODate",
      "completedAt": "ISODate | null"
    }
  ]
}
```

> `departmentName` se copia al crear la instancia (desnormalización deliberada). Permite queries directas de actividades por funcionario sin joins al grafo de política.

### 3.3 Colección: `documents`

```json
{
  "_id": "ObjectId",
  "processInstanceId": "ObjectId (ref: process_instances)",
  "name": "informe_tecnico.pdf",
  "mimeType": "application/pdf",
  "s3Key": "tramites/{processId}/{uuid}/informe_tecnico.pdf",
  "s3Bucket": "flowgov-documents-prod",
  "uploadedBy": "ObjectId (ref: users)",
  "uploadedAt": "ISODate",
  "version": 1,
  "nodeId": "uuid-nodo-origen"
}
```

### 3.4 Colección: `document_audit_logs` (Solo escritura — inmutable)

```json
{
  "_id": "ObjectId",
  "documentId": "ObjectId (ref: documents)",
  "processInstanceId": "ObjectId",
  "userId": "ObjectId (ref: users)",
  "action": "VIEW | UPLOAD | MODIFY | DELETE",
  "nodeId": "uuid-nodo",
  "timestamp": "ISODate",
  "ipOrigin": "192.168.1.1"
}
```

> **Sin índices TTL. Sin operaciones UPDATE ni DELETE sobre esta colección.** Se garantiza inmutabilidad con roles MongoDB (readWrite solo sobre la colección pero sin acceso a `deleteOne/updateOne`).

### 3.5 Colección: `users`

```json
{
  "_id": "ObjectId",
  "name": "Carlos Rodríguez",
  "email": "carlos@empresa.com",
  "passwordHash": "bcrypt-hash",
  "roles": ["ADMINISTRADOR", "FUNCIONARIO"],
  "departments": [
    {
      "dept_id": "ObjectId(Department)",
      "name": "Departamento Técnico"
    }
  ],
  "is_active": false,
  "deactivation_reason": "Transferencia a otra sucursal",
  "deactivated_at": "ISODate",
  "audit_metadata": {
    "created_at": "ISODate",
    "last_login_at": "ISODate"
  }
}
```

### 3.6 Colección: `departments`

```json
{
  "_id": "ObjectId",
  "name": "Departamento Técnico",
  "description": "Equipo de ingenieros de campo",
  "active": true
}
```

### 3.7 Colección: `generated_reports`

```json
{
  "_id": "ObjectId",
  "userId": "ObjectId (ref: users)",
  "queryNatural": "Trámites del Dep. Técnico en mayo",
  "queryGenerated": { "pipeline": [] },
  "createdAt": "ISODate",
  "resultSummary": { "totalRows": 42, "executionTimeMs": 120 }
}
```

### 3.8 Colección: `ml_predictions`

```json
{
  "_id": "ObjectId",
  "processInstanceId": "ObjectId (ref: process_instances)",
  "type": "DELAY_RISK | PRIORITY_RECOMMENDATION | ANOMALY",
  "value": { "score": 0.87, "level": "HIGH", "description": "Nodo bloqueado +48h" },
  "generatedAt": "ISODate",
  "validUntil": "ISODate"
}
```

---

## 4. Índices MongoDB Recomendados

```javascript
// process_instances: búsqueda de tareas por funcionario
db.process_instances.createIndex({ "taskRecords.assigneeId": 1, "taskRecords.status": 1 });

// process_instances: consultas por estado general
db.process_instances.createIndex({ "status": 1, "policyId": 1 });

// documents: documentos por trámite
db.documents.createIndex({ "processInstanceId": 1 });

// document_audit_logs: auditoría por documento
db.document_audit_logs.createIndex({ "documentId": 1, "timestamp": -1 });

// users: login por email
db.users.createIndex({ "email": 1 }, { unique: true });

// ml_predictions: predicciones vigentes por trámite
db.ml_predictions.createIndex({ "processInstanceId": 1, "type": 1, "validUntil": 1 });
```

---

## 5. Arquitectura WebSocket / STOMP

### Configuración de Endpoints

| Endpoint WebSocket | Protocolo | Propósito |
|---|---|---|
| `/ws` | STOMP over SockJS | Punto de conexión principal |
| `/topic/policy/{policyId}` | STOMP Subscribe | Eventos de diagrama colaborativo |
| `/topic/tasks/{userId}` | STOMP Subscribe | Notificaciones de nuevas actividades |
| `/topic/process/{processId}` | STOMP Subscribe | Actualizaciones de estado de trámite |
| `/app/diagram/{policyId}` | STOMP Send | Enviar evento de cambio de diagrama |

### Flujo de Evento de Diagrama Colaborativo

```
Admin A (Angular)
    │  SEND /app/diagram/{policyId}
    │  { eventType: "NODE_MOVED", nodeId: "uuid", x: 100, y: 200 }
    ▼
DiagramEventHandler.java
    │  Persiste cambio en MongoDB (PolicyRepository)
    │  Emite evento a todos los suscriptores del topic
    ▼
SimpMessagingTemplate.convertAndSend("/topic/policy/{policyId}", event)
    │
    ▼
Admin B (Angular) — recibe delta, actualiza GoJS sin reload
```

### Flujo de Notificación de Actividad

```
WorkflowEngine.java (completa transición de nodo)
    │  Calcula siguiente(s) nodo(s) activos
    │  Identifica funcionario(s) asignados al departamento
    ▼
NotificationService.java
    │  SimpMessagingTemplate.convertAndSend("/topic/tasks/{userId}", notification)
    ▼
Funcionario (Angular / Flutter) — recibe notificación sin recargar
```

---

## 6. Motor de Workflow — Lógica de Transiciones

```java
// WorkflowEngine.java — pseudo-código de transición
public void completeTaskAndAdvance(String processId, String taskRecordId, Map<String, Object> formData) {
    ProcessInstance process = repository.findById(processId);
    TaskRecord task = process.findTaskRecord(taskRecordId);
    
    task.setFormData(formData);
    task.setStatus(TaskStatus.COMPLETED);
    task.setCompletedAt(Instant.now());
    
    Policy policy = policyRepository.findById(process.getPolicyId());
    PolicyNode currentNode = policy.findNode(task.getNodeId());
    
    List<PolicyEdge> outEdges = policy.getEdgesFrom(currentNode.getId());
    
    switch (currentNode.getType()) {
        case ACTION:
            // Evalúa condición de arista (si tiene) y avanza al siguiente nodo
            PolicyEdge nextEdge = evaluateConditions(outEdges, formData);
            activateNode(process, nextEdge.getTargetNodeId(), policy);
            break;
        
        case DECISION:
            // Evalúa condición de decisión; solo una rama se activa
            PolicyEdge decidedEdge = outEdges.stream()
                .filter(e -> evaluateCondition(e.getCondition(), formData))
                .findFirst().orElseThrow();
            activateNode(process, decidedEdge.getTargetNodeId(), policy);
            break;
        
        case FORK:
            // Activa TODAS las ramas paralelas simultáneamente
            outEdges.forEach(e -> activateNode(process, e.getTargetNodeId(), policy));
            break;
        
        case JOIN:
            // Verifica si todos los nodos upstream del JOIN están COMPLETED
            boolean allComplete = policy.getJoinPrerequisites(currentNode)
                .stream().allMatch(nodeId -> process.isNodeCompleted(nodeId));
            if (allComplete) activateNode(process, outEdges.get(0).getTargetNodeId(), policy);
            break;
    }
    
    repository.save(process);
    notificationService.notifyAssignedUsers(process);
}
```

---

## 7. Exposición de MCPs (Model Context Protocol)

`bpm-backend` expone un conjunto de **herramientas (Tools) MCP** sobre HTTP que son consumidas por `bpm-ai-service`. Esta es la interfaz de integración IA ↔ Backend.

### Endpoint Base: `POST /api/mcp/tools/{toolName}`

Cada herramienta acepta un JSON body con parámetros y retorna un resultado estructurado.

| Tool Name | Descripción | Parámetros | Retorna |
|---|---|---|---|
| `get_policies_catalog` | Lista todas las políticas publicadas con su descripción | `{ page, size }` | `[{ id, name, description, status }]` |
| `get_process_instance` | Retorna el estado completo de un trámite | `{ processId }` | `ProcessInstance` serializado |
| `get_active_tasks_for_user` | Lista tareas activas de un funcionario | `{ userId }` | `[TaskRecord]` |
| `execute_mongo_query` | Ejecuta una aggregation de solo lectura | `{ pipeline: [] }` | `[result rows]` |
| `get_form_schema` | Retorna el schema del formulario de un nodo | `{ policyId, nodeId }` | `[FormField]` |
| `apply_diagram_operation` | Aplica operación de IA al diagrama (add_node, connect, etc.) | `{ policyId, operation: {} }` | `{ success, updatedPolicy }` |

### Seguridad de MCPs

- Los endpoints `/api/mcp/**` requieren un **API Key interna** (header `X-MCP-Api-Key`) compartida solo entre servicios.
- No son accesibles públicamente; solo desde la red interna del backend.
- La herramienta `execute_mongo_query` está restringida a operaciones de **solo lectura** (`$match`, `$group`, `$sort`, `$project`, `$lookup`). Cualquier intento de escritura (`$merge`, `$out`) es rechazado con HTTP 403.

---

## 8. Seguridad — JWT y Roles

### Flujo de Autenticación

```
POST /api/auth/login  { email, password }
  │
  ├─ AuthService verifica credenciales y bcrypt hash
  │
  ├─ JwtService.generateAccessToken(user)  → JWT (15 min TTL)
  ├─ JwtService.generateRefreshToken(user) → JWT (7 días TTL)
  │
  └─ Response: { accessToken, refreshToken, user: { id, name, roles } }
```

### Claims del JWT

```json
{
  "sub": "ObjectId-usuario",
  "roles": ["ADMINISTRADOR"],
  "departmentIds": ["ObjectId"],
  "iat": 1234567890,
  "exp": 1234568790
}
```

### Mapeo de Roles a Permisos

| Endpoint | ADMINISTRADOR | FUNCIONARIO | CLIENTE |
|---|---|---|---|
| `POST /api/policies` | ✅ | ❌ | ❌ |
| `GET /api/processes/{id}` | ✅ | ✅ (solo los suyos) | ✅ (solo el suyo) |
| `POST /api/documents/upload` | ✅ | ✅ (si tiene permiso del nodo) | ❌ |
| `GET /api/reports` | ✅ | ❌ | ❌ |
| `GET /api/mcp/**` | ❌ (solo interno) | ❌ | ❌ |

---

## 9. Gestión Documental — AWS S3

### Flujo de Upload

```
Funcionario → POST /api/documents/upload (multipart/form-data)
  │
  ├─ DocumentService.uploadToS3(file, processId, nodeId)
  │     s3Key = "tramites/{processId}/{uuid}/{filename}"
  │     S3Client.putObject(s3Key, fileBytes, contentType)
  │
  ├─ MongoDB: Document { s3Key, processInstanceId, uploadedBy, ... }
  │
  └─ AuditLogService.log(userId, documentId, UPLOAD, nodeId, ip)
```

### Flujo de Descarga con URL Firmada

```
GET /api/documents/{documentId}/download
  │
  ├─ Verificar permiso documental del nodo activo del usuario
  │
  ├─ S3Client.generatePresignedUrl(s3Key, TTL: 15min)
  │
  └─ Response: { signedUrl: "https://s3.amazonaws.com/..." }
```

---

## 10. Feature Flags (Harness)

| Flag ID | Componente Afectado | Descripción |
|---|---|---|
| `ff_policy_diagram_editor` | PolicyController, WebSocketConfig | Habilita el editor y WS de diagramas |
| `ff_collaborative_diagram_editing` | DiagramEventHandler | Habilita broadcasting colaborativo |
| `ff_ai_voice_diagram_builder` | McpController | Habilita tools MCP para operaciones de diagrama IA |
| `ff_document_repository_s3` | DocumentController | Habilita upload/download S3 |
| `ff_document_permissions_per_node` | AuditLogService, DocumentService | Habilita middleware de permisos documentales |
| `ff_document_audit_log` | AuditLogService | Habilita escritura de audit logs |
| `ff_collaborative_document_editing` | DocumentController | Habilita webhook y API cliente de Etherpad |
| `ff_ai_natural_language_reports` | McpController (execute_mongo_query) | Habilita ejecución de queries generadas por IA |
| `ff_auth_jwt` | SecurityConfig | Habilita autenticación JWT completa |
| `ff_user_lifecycle` | UserController | Habilita soft-delete y mutabilidad de ciclo de vida |
| `ff_task_reassignment` | TaskController | Habilita reasignación masiva de tareas por cese |
| `ff_client_auto_registration` | AuthController | Habilita endpoint público de registro CLIENTE |
