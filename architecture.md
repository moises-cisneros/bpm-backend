# architecture.md — bpm-backend (Spring Boot)

**Proyecto:** FlowGov — Motor de Políticas de Negocio con IA  
**Repositorio:** `bpm-backend`  
**Stack:** Java 17 · Spring Boot 3.x · Spring Security · Spring WebSocket (STOMP) · MongoDB · AWS S3 · OnlyOffice Document Server (Webhook)  
**Versión:** 2.0 (Ciclo 1 + Ciclo 2)

---

## 1. Responsabilidades del Repositorio

Este repositorio es el **núcleo transaccional del sistema FlowGov**. Es el único servicio con escritura directa a MongoDB y a AWS S3.

| Responsabilidad | Descripción |
|---|---|
| Autenticación y Autorización | Emisión y validación de JWT; control de acceso por rol (ADMINISTRADOR, FUNCIONARIO, CLIENTE) |
| Motor de Workflow | Instanciar trámites, calcular nodo activo, ejecutar transiciones (secuencial, condicional, paralelo, iterativo) |
| Persistencia | Lectura y escritura en MongoDB según el modelo de documentos definido (Soft Delete, Extended Reference, Document Versioning) |
| Gestión Documental S3 | Upload/Download multipart a AWS S3; generación de URLs presignadas; indexación de metadatos en MongoDB |
| OnlyOffice — Token Builder | Generar el payload JWT firmado que OnlyOffice Document Server (puerto 9005 en Docker) necesita para cargar un documento, configurado vía `.env` usando `generate_jwt_secret.py` |
| OnlyOffice — Callback Webhook | Recibir el POST de OnlyOffice al cerrar la sesión mediante patrón Fire-and-Forget (respuesta síncrona `{"error": 0}`) y procesar en hilo asíncrono secundario la descarga y override en S3 |
| WebSocket / STOMP | Broadcasting de eventos en tiempo real: colaboración de diagramas, notificaciones de tareas, presencia de usuarios, reasignación |
| Exposición de MCPs | Exponer herramientas (Tools) consumibles por `bpm-ai-service` vía HTTP con API Key interna, incluyendo operaciones de diseño asistido por voz (`apply_diagram_operation`) |

---

## 2. Estructura de Paquetes (Clean Architecture)

```
bpm-backend/
├── src/main/java/com/software/bpm_backend/
│   ├── BpmBackendApplication.java
│   │
│   ├── config/
│   │   ├── SecurityConfig.java          # Spring Security + JWT Filter chain
│   │   ├── WebSocketConfig.java         # STOMP/SockJS endpoint config
│   │   ├── MongoConfig.java             # MongoDB template + converters
│   │   ├── S3Config.java                # AWS S3 client bean (SDK v2)
│   │   ├── OnlyOfficeConfig.java        # JWT secret para OnlyOffice Document Server
│   │   ├── AsyncConfig.java             # Configuración de hilos asíncronos (@EnableAsync)
│   │   └── McpServerConfig.java         # Configuración MCP Tool registry
│   │
│   ├── domain/                          # Entidades de dominio (POJOs / Records)
│   │   ├── Policy.java
│   │   ├── PolicyNode.java              # Contiene documentPermission (NONE|VIEW_ONLY|VIEW_EDIT|FULL_ACCESS)
│   │   ├── PolicyEdge.java
│   │   ├── ProcessInstance.java
│   │   ├── TaskRecord.java
│   │   ├── Document.java                # Metadatos del doc en MongoDB; binario en S3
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
│   ├── service/
│   │   ├── auth/
│   │   │   ├── AuthService.java         # Login, refresh token
│   │   │   └── JwtService.java          # Generar/validar JWT de usuarios
│   │   ├── workflow/
│   │   │   ├── WorkflowEngine.java      # Motor de transiciones (secuencial, condicional, paralelo, iterativo)
│   │   │   └── TramiteService.java      # Instanciar/gestionar trámites
│   │   ├── document/
│   │   │   ├── DocumentService.java     # Upload S3, URLs presignadas, indexación MongoDB
│   │   │   ├── AuditLogService.java     # Escritura inmutable de logs (append-only)
│   │   │   └── OnlyOfficeService.java   # Token Builder JWT + Callback asíncrono de sincronización a S3
│   │   ├── policy/
│   │   │   └── PolicyService.java       # CRUD y publicación de políticas
│   │   ├── department/
│   │   │   └── DepartmentService.java
│   │   └── mcp/
│   │       └── McpToolService.java      # Herramientas expuestas al AI Service
│   │
│   ├── controller/
│   │   ├── AuthController.java
│   │   ├── PolicyController.java
│   │   ├── ProcessController.java
│   │   ├── TaskController.java
│   │   ├── DocumentController.java
│   │   ├── OnlyOfficeController.java    # /api/onlyoffice/config + /api/documents/callback
│   │   ├── DepartmentController.java
│   │   ├── ReportController.java        # Restringido @PreAuthorize("hasRole('ADMINISTRADOR')")
│   │   └── mcp/
│   │       └── McpController.java       # Endpoints MCP para el AI Service
│   │
│   ├── websocket/
│   │   ├── DiagramEventHandler.java     # Manejo de eventos de diagrama (STOMP)
│   │   ├── NotificationService.java     # Push de notificaciones STOMP a funcionarios
│   │   └── dto/
│   │       ├── DiagramEvent.java
│   │       └── ActivityNotification.java
│   │
│   └── security/
│       ├── JwtAuthFilter.java           # Filtro HTTP para validar JWT de usuarios
│       ├── RoleGuard.java               # Anotación @RequiresRole
│       └── UserPrincipal.java
│
├── src/main/resources/
│   ├── application.properties           # Reemplaza strictamente a .yml. Contiene JWT y settings core.
│   └── application-prod.properties      # Configuración de producción.
│
└── src/test/
    └── java/com/software/bpm_backend/
        ├── workflow/WorkflowEngineTest.java
        ├── document/DocumentServiceTest.java
        └── onlyoffice/OnlyOfficeServiceTest.java
```

---

## 3. Modelo de Datos MongoDB (Optimizado)

### Estrategia: Embeber vs. Referenciar

| Relación | Estrategia | Motivo |
|---|---|---|
| `Policy` → `nodes[]` / `edges[]` | **Embeber** | El grafo se lee y escribe siempre completo. Evita N+1 queries. |
| `ProcessInstance` → `taskRecords[]` | **Embeber** | Atomicidad ACID: completar tarea y avanzar nodo en un único update. |
| `Document` → `ProcessInstance` | **Referenciar** | Los documentos son un agregado independiente (S3 + metadata). |
| `User` → `Department` | **Extended Reference** (`departments: [{departmentId, name}]`) | Optimiza el login armando el JWT sin `$lookup` adicional. |

### 3.1 Colección: `policies`

```json
{
  "_id": "ObjectId",
  "name": "Instalar Medidor",
  "description": "Proceso completo para instalación de nuevo medidor eléctrico.",
  "status": "DRAFT | PUBLISHED | ARCHIVED",
  "version": 1,
  "ai_metadata": {
    "intent_keywords": ["medidor", "instalación", "luz"],
    "complexity_score": 5
  },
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

> **Regla crítica de versionado (Document Versioning Pattern):** Un documento `PUBLISHED` es **inmutable**. Cualquier edición genera un nuevo documento con `version: N+1` y `status: DRAFT`. Los trámites en ejecución referencian una versión fija y no son afectados por versiones nuevas. **Prohibido el uso de campos de caducidad (`valid_until`, `expiration_date`) en políticas.**

### 3.2 Colección: `process_instances`

```json
{
  "_id": "ObjectId",
  "policyId": "ObjectId (ref: policies)",
  "policyVersion": 1,
  "policyName": "Instalar Medidor (Extended Reference)",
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
  "mimeType": "application/pdf | application/vnd.openxmlformats-officedocument.wordprocessingml.document",
  "s3Key": "tramites/{processId}/{uuid}/informe_tecnico.pdf",
  "s3Bucket": "flowgov-documents-prod",
  "uploadedBy": "ObjectId (ref: users)",
  "uploadedAt": "ISODate",
  "current_version": 1,
  "nodeId": "uuid-nodo-origen",
  "isEditableByOnlyOffice": true
}
```

> El campo `isEditableByOnlyOffice` indica si el documento es `.docx` o `.pdf` y puede ser abierto en el visor colaborativo de OnlyOffice. El binario siempre reside en S3; MongoDB solo almacena metadatos.

### 3.4 Colección: `document_audit_logs` (Solo escritura — inmutable)

```json
{
  "_id": "ObjectId",
  "documentId": "ObjectId (ref: documents)",
  "processInstanceId": "ObjectId",
  "action": "VIEW | UPLOAD | MODIFY | DELETE | ONLYOFFICE_SAVE",
  "performed_by": {
    "user_id": "ObjectId (ref: users)",
    "role": "FUNCIONARIO",
    "name": "María Gómez"
  },
  "nodeId": "uuid-nodo",
  "timestamp": "ISODate",
  "ip_origin": "192.168.1.1"
}
```

> **Sin índices TTL. Sin operaciones UPDATE ni DELETE sobre esta colección.** La acción `ONLYOFFICE_SAVE` se registra cuando el Webhook de OnlyOffice dispara la sobreescritura en S3.

### 3.5 Colección: `users`

```json
{
  "_id": "ObjectId",
  "name": "Carlos Rodríguez",
  "email": "carlos@empresa.com",
  "passwordHash": "bcrypt-hash",
  "roles": ["ADMINISTRADOR", "FUNCIONARIO", "CLIENTE"],
  "departments": [
    { "departmentId": "ObjectId(Department)", "name": "Departamento Técnico" }
  ],
  "is_active": true,
  "deactivation_reason": null,
  "deactivated_at": null,
  "audit_info": {
    "created_at": "ISODate",
    "last_login": "ISODate"
  }
}
```

### 3.6 Colección: `departments`

```json
{
  "_id": "ObjectId",
  "name": "Departamento Técnico",
  "code": "TEC-01",
  "is_active": true
}
```

### 3.7 Colección: `active_sessions` (Estado efímero — WebSocket)

```json
{
  "_id": "ObjectId",
  "resource_type": "POLICY_DIAGRAM",
  "resource_id": "ObjectId(Policy)",
  "active_users": [
    {
      "user_id": "ObjectId(User)",
      "name": "María Gómez",
      "color": "#FF6C37",
      "cursor_position": { "x": 120, "y": 450 },
      "last_ping": "ISODate"
    }
  ],
  "expires_at": "ISODate"
}
```

> **Patrón TTL:** Se aplica índice en `expires_at` para limpieza automática. Las transmisiones de cursores de altísima frecuencia van directamente por la capa STOMP en memoria. Esta colección es solo una captura de "quién está en la sala".

### 3.8 Colecciones: `generated_reports` y `ml_predictions`

Ver `database.md` en la raíz del proyecto para los schemas completos. Se emplea patrón Extended Reference para almacenar los resultados asíncronos de TensorFlow procedentes de `bpm-ai-service`.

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

// active_sessions: limpieza automática TTL
db.active_sessions.createIndex({ "expires_at": 1 }, { expireAfterSeconds: 0 });

// ml_predictions: predicciones vigentes por trámite
db.ml_predictions.createIndex({ "process_instance_id": 1, "type": 1, "generated_at": -1 });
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
| `/topic/presence/{resourceId}` | STOMP Subscribe | Indicadores de presencia de usuarios |
| `/app/diagram/{policyId}` | STOMP Send | Enviar evento de cambio de diagrama |

### Flujo de Evento de Diagrama Colaborativo

```
Admin A (Angular / rx-stomp)
    │  SEND /app/diagram/{policyId}
    │  { eventType: "NODE_MOVED", nodeId: "uuid", x: 100, y: 200 }
    ▼
DiagramEventHandler.java (@MessageMapping)
    │  Persiste cambio en MongoDB (PolicyRepository)
    │  Emite evento a todos los suscriptores del topic
    ▼
SimpMessagingTemplate.convertAndSend("/topic/policy/{policyId}", event)
    │
    ▼
Admin B (Angular / rx-stomp) — recibe delta, actualiza GoJS sin reload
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
Funcionario (Angular / rx-stomp) — recibe notificación sin recargar
```

> **Nota sobre IA (Feature 5.1):** Las interacciones con el Asistente IA Unificado (`/api/ai/assistant`) son puramente HTTP y no emplean WebSocket.

---

## 6. Flujo de Integración OnlyOffice Docs (Docker puerto 9005)

### Análisis del Requerimiento y Patrón de Acceso NoSQL

Para la edición colaborativa en OnlyOffice, se requiere inmediatez en el guardado. OnlyOffice llama al webhook repetidas veces. Por ello, delegamos el tráfico pesado de descarga y upload a un hilo secundario asíncrono para liberar el hilo principal del Tomcat en milisegundos, usando `session_key` para control de concurrencia.

### Descripción General

OnlyOffice no almacena documentos permanentemente. El ciclo completo es:

1. Angular carga el script de la API JavaScript de OnlyOffice desde el Document Server local (Docker, puerto `9005`).
2. Angular solicita a Spring Boot la configuración de la sesión de edición.
3. Spring Boot genera un **payload JWT firmado** usando un secreto generado dinámicamente (`generate_jwt_secret.py` inyectado vía `.env` a `application.properties`). Este payload incluye la URL presignada de S3.
4. OnlyOffice Document Server descarga el archivo de S3 usando la URL firmada.
5. Los usuarios editan el documento en tiempo real.
6. Al cerrar la sesión, OnlyOffice dispara un **Webhook (Callback) POST** hacia `/api/documents/callback`.
7. **Patrón Fire-and-Forget**: Spring Boot responde instantáneamente `{ "error": 0 }` al Webhook.
8. En un **hilo secundario asíncrono** (`@Async`), Spring Boot descarga el archivo modificado y ejecuta un **overwrite en S3** (`tramites/{pid}/{uuid}/{filename}`).
9. `AuditLogService` registra la acción `ONLYOFFICE_SAVE`.

### Diagrama de Secuencia

```
Funcionario (Angular)
    │  1. GET /api/onlyoffice/config?documentId={id}
    │     (lleva JWT de usuario válido)
    ▼
OnlyOfficeController.java
    │  2. Verifica permiso documental del nodo activo (VIEW_ONLY | VIEW_EDIT | FULL_ACCESS)
    │  3. Genera URL presignada de S3 (TTL: 30 min)
    │  4. Construye OnlyOffice Config Payload:
    │     {
    │       "document": { "url": "<s3-presigned-url>", "key": "tramites/{pid}/{uuid}", ... },
    │       "editorConfig": { "mode": "edit | view", "user": { "id", "name" } },
    │       "token": "<JWT firmado con ONLYOFFICE_JWT_SECRET del .env>"
    │     }
    ▼
Angular (bpm-web)
    │  5. Inicializa DocsAPI de OnlyOffice (Docker puerto 9005)
    │  6. OnlyOffice Document Server descarga el doc desde S3
    │  7. Usuario edita en tiempo real
    │
    │  (Al cerrar el editor)
    ▼
OnlyOffice Document Server
    │  8. POST /api/documents/callback   (Callback automático)
    │     { "status": 2, "url": "<url-interna-del-doc-modificado>", "key": "...", "users": [...] }
    ▼
OnlyOfficeController.java (Webhook handler)
    │  9. Retorna INMEDIATAMENTE HTTP 200 OK con payload: { "error": 0 }
    │
    │  (Hilo Secundario @Async)
    ├─ 10. Descarga archivo modificado desde la URL interna de OnlyOffice
    ├─ 11. S3Client.putObject(s3Key, fileBytes) → Overwrite en S3
    ├─ 12. Actualiza Document.current_version++ en MongoDB
    └─ 13. AuditLogService.log(userId, documentId, ONLYOFFICE_SAVE, nodeId)
```

---

## 7. Gestión Documental — AWS S3

### Flujo de Upload (documentos nuevos)

```
Funcionario → POST /api/documents/upload (multipart/form-data)
    │
    ├─ DocumentService.uploadToS3(file, processId, nodeId)
    │     s3Key = "tramites/{processId}/{uuid}/{filename}"
    │     S3Client.putObject(s3Key, fileBytes, contentType)
    │
    ├─ MongoDB: Document { s3Key, processInstanceId, uploadedBy, current_version: 1, isEditableByOnlyOffice }
    │
    └─ AuditLogService.log(userId, documentId, UPLOAD, nodeId, ip)
```

### Flujo de Descarga con URL Presignada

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

## 8. Motor de Workflow — Lógica de Transiciones

El motor evalúa el tipo de nodo para determinar la transición:

| Tipo de Nodo | Comportamiento de Transición |
|---|---|
| `ACTION` | Evalúa condición de la arista de salida; avanza al siguiente nodo único |
| `DECISION` | Evalúa condiciones de múltiples aristas; activa solo la rama que cumple |
| `FORK` | Activa **todos** los nodos sucesores simultáneamente (paralelo) |
| `JOIN` | Verifica que **todos** los `prerequisites` estén `COMPLETED`; avanza solo si se cumple |

Al completar cualquier transición: `repository.save(process)` (transacción MongoDB multi-documento) + `notificationService.notifyAssignedUsers()` vía STOMP.

---

## 9. Exposición de MCPs (Model Context Protocol)

`bpm-backend` expone **herramientas (Tools) MCP** sobre HTTP consumidas por `bpm-ai-service`.

### Endpoint Base: `POST /api/mcp/tools/{toolName}`

| Tool Name | Descripción | Retorna |
|---|---|---|
| `get_policies_catalog` | Lista todas las políticas publicadas | `[{ id, name, description, ai_metadata }]` |
| `get_process_instance` | Estado completo de un trámite | `ProcessInstance` serializado |
| `get_active_tasks_for_user` | Tareas activas de un funcionario | `[TaskRecord]` |
| `execute_mongo_query` | Aggregation de solo lectura | `[result rows]` |
| `get_form_schema` | Schema del formulario de un nodo | `[FormField]` |
| `apply_diagram_operation` | Aplica operación de IA al diagrama | `{ success, updatedPolicy }` |

- Los endpoints `/api/mcp/**` requieren header `X-MCP-Api-Key` (solo red interna).
- `execute_mongo_query` permite únicamente: `$match`, `$group`, `$sort`, `$project`, `$lookup`, `$unwind`, `$limit`, `$skip`, `$count`.

---

## 10. Seguridad — JWT y Roles (RBAC Estricto)

### Justificación de Patrones NoSQL y Seguridad

El acceso a reportes y modelos predictivos (TensorFlow/Scikit-Learn) demanda un costo computacional significativo y revela métricas estratégicas. Por ello, el RBAC de Spring Security `@PreAuthorize("hasRole('ADMINISTRADOR')")` blinda herméticamente estos endpoints. Los clientes usan la vía predictiva de lenguaje natural hacia FastAPI, pero no tienen acceso al dashboard analítico.

### Claims del JWT de Usuario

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
| `GET /api/onlyoffice/config` | ✅ | ✅ (si tiene permiso VIEW_ONLY+) | ❌ |
| `POST /api/documents/callback` | ❌ (solo OO Server interno) | ❌ | ❌ |
| `POST /api/ai/assistant` | ✅ | ✅ | ❌ |
| `GET /api/reports/**` | ✅ | ❌ (PROHIBIDO) | ❌ (PROHIBIDO) |
| `GET /api/ml-predictions/**` | ✅ | ❌ (PROHIBIDO) | ❌ (PROHIBIDO) |

> El endpoint `/api/documents/callback` **no requiere JWT de usuario**. Se valida por IP de origen (whitelist del Document Server) y por la firma JWT del payload de OnlyOffice (`ONLYOFFICE_JWT_SECRET`).

---

## 11. Feature Flags (Harness)

| Flag ID | Componente Afectado | Descripción |
|---|---|---|
| `ff_policy_diagram_editor` | PolicyController, WebSocketConfig | Habilita el editor y WS de diagramas |
| `ff_collaborative_diagram_editing` | DiagramEventHandler | Habilita broadcasting colaborativo STOMP |
| `ff_ai_unified_assistant` | McpController, ReportController | Habilita Asistente IA transversal (diagramas, reportes, formularios) |
| `ff_document_repository_s3` | DocumentController | Habilita upload/download S3 |
| `ff_document_permissions_per_node` | OnlyOfficeController, DocumentService | Habilita middleware de permisos documentales por nodo |
| `ff_document_audit_log` | AuditLogService | Habilita escritura de audit logs |
| `ff_collaborative_document_editing` | OnlyOfficeController | Habilita Token Builder y Webhook de OnlyOffice Asíncrono |
| `ff_auth_jwt` | SecurityConfig | Habilita autenticación JWT completa (.properties) |
| `ff_user_lifecycle` | UserController | Habilita soft-delete y mutabilidad de ciclo de vida |
| `ff_task_reassignment` | TaskController | Habilita reasignación masiva de tareas por cese |
| `ff_mobile_client_auth` | AuthController | Habilita endpoint público de registro y login CLIENTE autónomo |
