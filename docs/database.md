# database.md — Arquitectura de Base de Datos MongoDB (Ciclo 2)

Este documento centraliza el diseño NoSQL oficial del proyecto FlowGov, combinando las bases transaccionales con los nuevos requerimientos de Inteligencia Artificial (NLP, ML), Gestión Documental en AWS S3 y Edición Colaborativa con **OnlyOffice Docs (Community Edition)**.

> **Regla de Oro NoSQL:** Priorizar el rendimiento de lectura y la atomicidad del documento por sobre la normalización estricta (SQL).
>
> **Ley de Migración:** Etherpad y GridFS están eliminados del stack. Ningún esquema, índice ni campo hace referencia a ellos. La fuente de verdad documental es AWS S3. La sesión de edición colaborativa es gestionada en memoria por OnlyOffice Document Server (puerto 9005).

---

## 1. Colección: `policies` (Plantillas de Políticas de Negocio)

**Propósito:** Almacena el grafo inmutable de la política de negocio, con metadatos para clasificación por Inteligencia Artificial.

```json
{
  "_id": "ObjectId",
  "policy_group_id": "UUID-1234-5678",
  "name": "Instalación de Medidor",
  "description": "Flujo para la solicitud e instalación de medidores nuevos",
  "status": "DRAFT | PUBLISHED | ARCHIVED",
  "version": 2,
  "created_by": "ObjectId(User)",
  "created_at": "ISODate",
  "collaboration_metadata": {
    "allowed_editors": ["ObjectId(User_Admin1)"],
    "original_author": { "user_id": "ObjectId(User)", "name": "Carlos Mendoza" },
    "collaborators": [ { "user_id": "ObjectId(User)", "name": "Ana Torres", "last_edited_at": "ISODate" } ],
    "published_by": "ObjectId(User) | null",
    "published_at": "ISODate | null"
  },
  "ai_metadata": {
    "intent_keywords": ["medidor", "luz", "instalación nueva", "energía"],
    "complexity_score": 5
  },
  "nodes": [
    {
      "id": "uuid",
      "type": "START | END | ACTION | DECISION | FORK | JOIN | SWIMLANE",
      "label": "Inspección en campo",
      "department_id": "ObjectId(Department)",
      "department_name": "Medición",
      "parent_id": "uuid-swimlane | null",
      "form_schema": [
        {
          "field_id": "uuid",
          "label": "Resultado de Inspección",
          "type": "TEXT | NUMBER | DATE | BOOLEAN | SELECT | IMAGE | SIGNATURE",
          "is_required": true,
          "options": []
        }
      ],
      "document_permission": "NONE | VIEW_ONLY | VIEW_EDIT | FULL_ACCESS",
      "template_reference": {
        "file_name": "Contrato_Base.docx",
        "s3_url": "s3://flowgov-bucket/templates/Pol_V2/Contrato_Base.docx"
      },
      "prerequisites": { "mode": "ALL | ANY", "node_ids": ["uuid-A"] }
    }
  ],
  "edges": [
    {
      "id": "uuid",
      "source_node_id": "uuid",
      "target_node_id": "uuid",
      "condition": "approved:eq:true | null"
    }
  ]
}
```

**Justificación NoSQL:**

- **Patrón Access (Lectura vs Escritura):** Alta frecuencia de lecturas por los microservicios (AI Service usa `ai_metadata` para clasificar políticas sin leer el grafo completo); muy baja frecuencia de escritura (solo al editar en DRAFT).
- **Patrón Embedding (Embebido — 1:N Fuerte):** Se embeben `nodes`, `edges` y `form_schema` porque el diagrama completo *siempre* se lee y escribe como una sola unidad atómica. Referenciarlos exigiría N+1 consultas al cargar el editor GoJS.
- **Patrón Document Versioning:** Las políticas `PUBLISHED` son **inmutables**. Para modificar una política publicada, se crea un nuevo documento con `version: N+1`, copiando el `policy_group_id`, y se archiva la anterior (`status: ARCHIVED`). Se prohíbe estrictamente el uso de campos de caducidad.
- **Control de Colaboradores (`collaboration_metadata`):** Arreglo estricto de accesos (`allowed_editors`). Se valida en el WebSocket para permitir solo a administradores invitados la co-edición en `DRAFT`.
- **Microservicio IA:** El campo `ai_metadata.intent_keywords` evita que el `bpm-ai-service` escanee el grafo completo al clasificar la política correcta desde el audio de un cliente.
- **Índices recomendados:**
  - `{ status: 1 }` — para filtrar políticas `PUBLISHED` al iniciar trámites.
  - `{ "ai_metadata.intent_keywords": "text" }` — índice de texto completo para clasificación por NLP.

---

## 2. Colección: `process_instances` (Trámites en Ejecución)

**Propósito:** Motor transaccional. Representa el estado actual e histórico de un trámite en curso.

```json
{
  "_id": "ObjectId",
  "policy_reference": {
    "policy_id": "ObjectId",
    "policy_group_id": "UUID-1234-5678",
    "name": "Instalación de Medidor",
    "version": 2
  },
  "customer": {
    "user_id": "ObjectId(User)",
    "name": "Juan Pérez",
    "email": "juan@example.com"
  },
  "status": "ACTIVE | COMPLETED | CANCELLED | BLOCKED",
  "channel": "MOBILE | WEB",
  "start_date": "ISODate",
  "expected_end_date": "ISODate('2026-06-15T00:00:00Z')",
  "completed_at": "ISODate | null",
  "currentLocation": {
    "currentNodeId": "uuid-nodo",
    "assignedDepartmentId": "ObjectId(Department)",
    "assignedDepartmentName": "Área Legal"
  },
  "task_records": [
    {
      "task_id": "UUID",
      "node_id": "uuid-nodo",
      "department_id": "ObjectId(Department)",
      "department_name": "Área Legal",
      "assignee_id": "ObjectId(User)",
      "assignee_name": "María Gómez",
      "status": "PENDING | AVAILABLE | IN_PROGRESS | COMPLETED | SKIPPED",
      "form_data": {},
      "started_at": "ISODate | null",
      "due_date": "ISODate('2026-06-09T00:00:00Z')",
      "completed_at": "ISODate | null"
    }
  ],
  "history": [
    {
      "nodeId": "uuid-nodo",
      "completedBy": "ObjectId(User)",
      "completedAt": "ISODate",
      "data": {}
    }
  ]
}
```

**Justificación NoSQL:**

- **Patrón Access:** Muy alta frecuencia de lectura y escritura. Es el documento más accedido del sistema: el panel del funcionario, el seguimiento del cliente y el motor de workflow lo consultan y modifican constantemente.
- **Patrón Extended Reference y Computed Pattern:** Se guardan `policy_reference.name`, `policy_reference.version`, `policy_reference.policy_group_id`, `customer.name`, `customer.email`, `department_name` y `assignee_name` directamente en el documento. Esto permite búsquedas ultra-rápidas, como agrupar por `policy_group_id` para KPIs históricos sin `$lookup`.
- **Patrón Embedding (1:N Acotado):** Las `task_records` se embeben en la instancia. El número máximo de pasos por trámite es finito (decenas, no miles), garantizando que el documento no supere los 16MB. Además, esto asegura **Atomicidad ACID**: completar una tarea y mover el nodo activo del workflow ocurre en un único `updateOne` sin necesidad de transacciones multi-documento. Y la asignación exclusiva de tareas (claim/unclaim) se logra atómicamente con `$set` (evitando condiciones de carrera y Lost Update).
- **Visión 360:** El campo `customer.user_id` permite una consulta ultra-rápida `find({ "customer.user_id": ObjectId("...") })` para la vista de todos los trámites de un cliente sin JOINs.
- **Índices recomendados:**
  - `{ "task_records.assignee_id": 1, "task_records.status": 1 }` — para el panel del funcionario: `GET /api/tasks?userId=...`.
  - `{ "customer.user_id": 1, "status": 1 }` — para seguimiento del cliente y Visión 360.
  - `{ status: 1, expected_end_date: 1 }` — para análisis de SLA y detección de demoras por el motor ML.

---

## 3. Colección: `documents` (Repositorio S3 + Metadatos OnlyOffice)

**Propósito:** Indexación de documentos asociados al trámite cuyos binarios residen en AWS S3. Incluye metadatos para determinar si el documento puede ser editado colaborativamente con OnlyOffice.

```json
{
  "_id": "ObjectId",
  "process_instance_id": "ObjectId(ProcessInstance)",
  "node_uploaded_at": "uuid-nodo",
  "filename": "informe_tecnico.docx",
  "s3_key": "tramites/{process_id}/{uuid}/{filename}",
  "s3_bucket": "flowgov-docs",
  "mime_type": "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
  "size_bytes": 204800,
  "uploaded_by": "ObjectId(User)",
  "uploaded_at": "ISODate",
  "current_version": 3,
  "is_editable_by_onlyoffice": true,
  "last_modified_at": "ISODate",
  "last_modified_by": "ObjectId(User) | null"
}
```

**Campo crítico — `is_editable_by_onlyoffice`:**

| `mime_type` | `is_editable_by_onlyoffice` |
|---|---|
| `application/vnd.openxmlformats-officedocument.wordprocessingml.document` (`.docx`) | `true` |
| `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` (`.xlsx`) | `true` |
| `application/vnd.openxmlformats-officedocument.presentationml.presentation` (`.pptx`) | `true` |
| `application/pdf` | `true` (solo lectura en OnlyOffice) |
| `image/png`, `image/jpeg` | `false` (se visualizan con URL presignada directamente) |

**Justificación NoSQL:**

- **Patrón Referencing (Referencia 1:N Inversa):** Los metadatos de documentos **no** se embeben en `process_instances`. Si un trámite acumula muchos adjuntos con metadata pesada, inflaría la lectura del motor de workflow innecesariamente. La asociación se hace con `process_instance_id`.
- **`current_version` como Computed Field:** Cada vez que el Webhook de OnlyOffice dispara el endpoint `POST /api/webhooks/onlyoffice`, Spring Boot hace overwrite en S3 e incrementa `current_version` en el documento MongoDB. Esto permite rastrear cuántas versiones se han guardado sin crear una colección de versiones adicional.
- **`is_editable_by_onlyoffice`:** Calculado por Spring Boot al momento del upload basado en el `mime_type`. Angular y Flutter consultan este campo para mostrar u ocultar el botón "Editar en OnlyOffice", evitando lógica de clasificación en el frontend.
- **Índices recomendados:**
  - `{ process_instance_id: 1, uploaded_at: -1 }` — para listar documentos de un trámite ordenados por fecha.
  - `{ "uploaded_by": 1 }` — para auditorías por usuario.

---

## 4. Colección: `document_audit_logs` (Trazabilidad Inmutable)

**Propósito:** Historial estricto de accesos y modificaciones a la gestión documental. Opera bajo principio *Append-Only*; ningún rol puede actualizar ni eliminar registros.

```json
{
  "_id": "ObjectId",
  "document_id": "ObjectId(Document)",
  "process_instance_id": "ObjectId(ProcessInstance)",
  "action": "VIEW | UPLOAD | MODIFY | DELETE | ONLYOFFICE_SAVE",
  "performed_by": {
    "user_id": "ObjectId(User)",
    "role": "FUNCIONARIO | ADMINISTRADOR | SISTEMA",
    "name": "María Gómez"
  },
  "node_id": "uuid-nodo",
  "timestamp": "ISODate",
  "ip_origin": "192.168.1.1",
  "metadata": {
    "previous_version": 2,
    "new_version": 3,
    "onlyoffice_status_code": 2
  }
}
```

**Acción `ONLYOFFICE_SAVE` — Flujo:**

1. OnlyOffice cierra la sesión de edición → dispara `POST /api/webhooks/onlyoffice` con `status: 2`.
2. Spring Boot (`OnlyOfficeWebhookController`) valida el JWT del payload con `ONLYOFFICE_JWT_SECRET`.
3. Descarga el archivo modificado desde `payload.url` y ejecuta `S3Client.putObject()` (overwrite).
4. Incrementa `documents.current_version`.
5. Registra `ONLYOFFICE_SAVE` en esta colección con `metadata.previous_version` y `metadata.new_version`.
6. Responde `{ "error": 0 }` a OnlyOffice para confirmar recepción.
7. Emite evento STOMP a `/topic/process/{processId}` via `NotificationService`.

**Justificación NoSQL:**

- **Log Pattern / Outlier Pattern:** Completamente aislada. Opera *Append-Only* (sin Updates ni Deletes). El volumen crece indefinidamente — está diseñada para ello.
- **Extended Reference en `performed_by`:** Al guardar `name` y `role` en el momento del log, la auditoría preserva su valor histórico aunque la cuenta del usuario sea posteriormente desactivada (`is_active: false`) o el nombre sea modificado.
- **Campo `metadata`:** Almacena contexto variable según el tipo de acción. Para `ONLYOFFICE_SAVE`, guarda el `onlyoffice_status_code` (2 = guardado exitoso) para correlacionar con los logs del Document Server.
- **Índices recomendados:**
  - `{ document_id: 1, timestamp: -1 }` — para historial de auditoría de un documento específico.
  - `{ process_instance_id: 1, timestamp: -1 }` — para auditoría completa de un trámite.
  - `{ "performed_by.user_id": 1, timestamp: -1 }` — para auditoría por usuario.
  - `{ action: 1, timestamp: -1 }` — para filtros por tipo de acción (panel de administrador).

---

## 5. Colección: `users` y `departments`

**Propósito:** Autenticación (JWT), RBAC y organización estructural de funcionarios.

```json
// departments
{
  "_id": "ObjectId",
  "name": "Área Legal",
  "description": "Sección legal",
  "code": "LEG-01",
  "is_active": true,
  "created_at": "ISODate"
}

// users
{
  "_id": "ObjectId",
  "first_name": "María",
  "last_name": "Gómez",
  "email": "maria@flowgov.com",
  "phone": "+59171234567",
  "password_hash": "$2b$12$...",
  "role": "ADMINISTRADOR",
  "department": { 
    "id": "ObjectId(Department)", 
    "name": "Departamento Técnico" 
  },
  "is_active": true,
  "deactivation_reason": "Reestructuración (Motivo obligatorio al inactivar)",
  "deactivated_at": "ISODate",
  "audit_info": {
    "last_login": "ISODate",
    "created_at": "ISODate",
    "updated_at": "ISODate"
  }
}
```

**Justificación NoSQL:**

1. **Patrón Soft Delete (`is_active`):** Si María Gómez aprueba un trámite hoy y es desactivada mañana (con una razón obligatoria), su `ObjectId` y nombre siguen siendo válidos en los historiales de `process_instances` y en los logs de `document_audit_logs`.
2. **Patrón Extended Reference en `department`:** En lugar de una colección intermedia relacional, se guarda un objeto embebido con `id` y `name`. Al guardar el `name`, las respuestas de lectura y el JWT se arman en el momento del login sin un `$lookup` adicional contra `departments`.
3. **Inmutabilidad Histórica:** Si un funcionario es transferido de área, se actualiza su `department`. Los `task_records` cerrados en el pasado **no** se alteran; ya llevan el `department_name` embebido en el momento en que fueron completados.
4. **Índices recomendados:**
   - `{ email: 1 }` — único, para login y validación de duplicados en registro.
   - `{ is_active: 1, "department.id": 1 }` — para listar funcionarios activos de un departamento (asignación de tareas).
   - `{ role: 1, is_active: 1 }` — para filtrar por rol en endpoints de gestión organizacional.

---

## 6. Colección: `generated_reports` (Analítica IA Dinámica)

**Propósito:** Almacenar el historial de prompts de NLP convertidos a MongoDB Aggregation Pipelines por el `bpm-ai-service`.

```json
{
  "_id": "ObjectId",
  "user_id": "ObjectId(User)",
  "query_natural": "Trámites demorados del Dep. Legal este mes",
  "query_generated": {
    "pipeline": [{ "$match": { "status": "ACTIVE", "expected_end_date": { "$lt": "$$NOW" } } }]
  },
  "created_at": "ISODate",
  "result_summary": {
    "total_rows": 42,
    "execution_time_ms": 120
  }
}
```

**Justificación NoSQL:**

- **Log Pattern / Caché de Consultas:** Permite que el motor IA re-use pipelines ya generados si el prompt es similar (fine-tuning asíncrono). El Administrador tampoco recompila la misma consulta si la repite en el mismo día.
- **Restricción de Seguridad:** El MCP Tool `execute_mongo_query` en Spring Boot valida que el pipeline generado solo contenga stages de lectura (`$match`, `$group`, `$sort`, `$project`, `$limit`). Nunca se ejecutan operaciones de escritura desde este flujo.

---

## 6.5 Colección: `ai_assistant_logs`

**Propósito:** Almacenar las interacciones del asistente IA unificado (diagram builder, form fill, policy assignment) para trazabilidad, depuración y mejora del LLM.

```json
{
  "_id": "ObjectId",
  "session_id": "uuid",
  "feature_context": "DIAGRAM | FORM | POLICY | REPORT",
  "input_text": "string",
  "audio_url": "s3://path/to/audio.mp3 | null",
  "output_operations": [
    {
      "action": "add_node",
      "params": {}
    }
  ],
  "confidence": 0.95,
  "user_id": "ObjectId(User)",
  "timestamp": "ISODate"
}
```

**Justificación NoSQL:**

- **Log Pattern:** Completamente aislada para registrar entradas y salidas de IA. Útil para reentrenamiento de modelos y auditoría.

---

## 7. Colección: `ml_predictions` (Motor TensorFlow)

**Propósito:** Caché asíncrona de las predicciones arrojadas por el microservicio `ml-service` (Python/TensorFlow).

```json
{
  "_id": "ObjectId",
  "process_instance_id": "ObjectId(ProcessInstance)",
  "type": "DELAY_RISK | PRIORITY_RECOMMENDATION | ANOMALY",
  "value": {
    "score": 0.87,
    "level": "HIGH | MEDIUM | LOW",
    "description": "Nodo estancado 48h más de la media histórica"
  },
  "generated_at": "ISODate",
  "valid_until": "ISODate"
}
```

**Justificación NoSQL:**

- **Patrón de Computación Precalculada (Materialized View):** Los análisis de Deep Learning toman tiempo (inferencia). Este documento almacena el resultado final ya calculado. El dashboard de Angular consume esta colección en lecturas de 1ms, desacoplando el tiempo de inferencia del tiempo de respuesta de la API REST principal.
- **`valid_until` como TTL señalización:** A diferencia de `active_sessions`, el `ml-service` gestiona la expiración de predicciones a nivel de lógica de negocio (no TTL index), ya que el dashboard debe mostrar la última predicción válida aunque haya expirado brevemente hasta que llegue la nueva.
- **Índices recomendados:**
  - `{ process_instance_id: 1, type: 1, generated_at: -1 }` — para obtener la predicción más reciente por trámite y tipo.

---

## 8. Colección: `active_sessions` (Estado Efímero — WebSocket STOMP)

**Propósito:** Almacenar el estado en tiempo real de los usuarios conectados a recursos colaborativos (diagramas GoJS) para emitir eventos de presencia vía WebSocket STOMP.

> **Alcance delimitado:** Esta colección es exclusiva para presencia en el **editor de diagramas GoJS**. La sesión de edición colaborativa de documentos OnlyOffice **no** se registra aquí; OnlyOffice gestiona su propia sesión internamente en memoria. Al finalizar, solo dispara el Webhook al backend.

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

**Justificación NoSQL:**

- **Prohibición de Embeber en `policies`:** Modificar coordenadas o estado de presencia en la colección principal bloquearía documentos con alta concurrencia, degradaría las lecturas del motor de workflow y destruiría el rendimiento de escritura. Todo estado de alta frecuencia de actualización va en esta colección aislada.
- **Patrón TTL Index:** MongoDB limpia automáticamente los documentos cuando `expires_at` supera el tiempo actual. Spring Boot renueva el `expires_at` de cada usuario con cada `last_ping` via STOMP. Si el cliente se desconecta abruptamente, el documento desaparece sin intervención manual.
- **Transmisiones de Cursores:** Las actualizaciones de coordenadas de cursores en altísima frecuencia (mousemove) se transmiten directamente vía STOMP Broker en memoria (pub/sub) **sin** escribir en MongoDB. Solo `last_ping` se persiste periódicamente (ej. cada 5s) para reflejar presencia.
- **Índices recomendados:**
  - `{ expires_at: 1 }` — **TTL Index** (`expireAfterSeconds: 0`). Obligatorio para auto-limpieza.
  - `{ resource_type: 1, resource_id: 1 }` — para buscar qué usuarios están en un recurso específico.

---

## 9. Colección: `onlyoffice_sessions` (Auditoría de Sesiones OnlyOffice)

**Propósito:** Registro de las sesiones de edición OnlyOffice iniciadas desde `bpm-web`, correlacionando el documento S3, el usuario editor y el estado del Webhook de callback.

```json
{
  "_id": "ObjectId",
  "document_id": "ObjectId(Document)",
  "process_instance_id": "ObjectId(ProcessInstance)",
  "session_key": "string",
  "initiated_by": {
    "user_id": "ObjectId(User)",
    "name": "Carlos Rivera"
  },
  "node_id": "uuid-nodo",
  "document_permission": "VIEW_ONLY | VIEW_EDIT | FULL_ACCESS",
  "editor_mode": "view | edit",
  "config_issued_at": "ISODate",
  "webhook_received_at": "ISODate | null",
  "webhook_status": "PENDING | SAVED | ERROR | FORCE_CLOSED",
  "s3_overwrite_confirmed": false,
  "expires_at": "ISODate"
}
```

**Justificación NoSQL:**

- **Cardinalidad 1:N (Documento → Sesiones):** Un mismo documento puede tener múltiples sesiones abiertas simultáneamente por distintos usuarios (colaboración). Cada sesión tiene su propio ciclo de vida independiente.
- **`webhook_status` como máquina de estados:** Spring Boot actualiza este campo desde `PENDING` → `SAVED` (Webhook recibido y S3 overwrite confirmado) o `ERROR` (fallo en el Webhook). El campo `FORCE_CLOSED` aplica si el backend detecta que el editor fue cerrado sin que llegara el Webhook (mitigación de la deuda técnica ADR-WEB deuda técnica final).
- **TTL Index en `expires_at`:** Las sesiones `PENDING` que no reciben Webhook en un tiempo configurable (ej. 2 horas) son candidatas a limpieza y se marcan como `FORCE_CLOSED` por un scheduled job en Spring Boot antes de que el TTL las elimine.
- **Patrón Extended Reference:** `initiated_by.name` se guarda para que el log sea legible sin `$lookup` aunque el usuario sea desactivado posteriormente.
- **Índices recomendados:**
  - `{ expires_at: 1 }` — **TTL Index** (`expireAfterSeconds: 0`).
  - `{ document_id: 1, webhook_status: 1 }` — para detectar sesiones `PENDING` por documento.
  - `{ process_instance_id: 1, config_issued_at: -1 }` — para auditoría de sesiones por trámite.

---

## 10. Colección: `mobile_clients`

**Propósito:** Transacciones de identidad del solicitante externo. El CI es el `_id` natural.

```json
{
  "_id": "1234567LP", // Mapeo directo del CI del Cliente (String para soportar extensiones de ciudades)
  "first_name": "Juan",
  "last_name": "Pérez Gómez",
  "phone": "+59171234567",
  "email": "juan.perez@email.com",
  "password": "$2a$10$R9habXvEx... [Hash Bcrypt]", 
  "created_at": "2026-06-10T14:30:00Z",
  "last_login": "ISODate",
  "is_active": true
}
```

**Justificación NoSQL:**

- **_id natural:** Se utiliza el CI directamente como `_id` para evitar duplicidades y garantizar búsquedas a O(1).
- **Control de estado:** `is_active` permite desactivar clientes si fuera necesario en el futuro sin borrar su historial de trámites.

---

## Resumen de Índices Críticos por Colección

| Colección | Índice | Tipo | Propósito |
|---|---|---|---|
| `policies` | `{ status: 1 }` | Regular | Filtrar PUBLISHED al iniciar trámites |
| `policies` | `{ "ai_metadata.intent_keywords": "text" }` | Text | Clasificación NLP de política desde voz |
| `process_instances` | `{ "task_records.assignee_id": 1, "task_records.status": 1 }` | Regular | Panel del funcionario |
| `process_instances` | `{ "customer.user_id": 1, status: 1 }` | Regular | Visión 360 + seguimiento del cliente |
| `process_instances` | `{ status: 1, expected_end_date: 1 }` | Regular | Análisis SLA y motor ML |
| `documents` | `{ process_instance_id: 1, uploaded_at: -1 }` | Regular | Drawer de documentos |
| `document_audit_logs` | `{ document_id: 1, timestamp: -1 }` | Regular | Historial de auditoría |
| `document_audit_logs` | `{ process_instance_id: 1, timestamp: -1 }` | Regular | Auditoría completa del trámite |
| `users` | `{ email: 1 }` | Único | Login y validación de duplicados |
| `users` | `{ is_active: 1, "departments.dept_id": 1 }` | Regular | Asignación y reasignación de tareas |
| `active_sessions` | `{ expires_at: 1 }` | **TTL** | Auto-limpieza de sesiones STOMP |
| `active_sessions` | `{ resource_type: 1, resource_id: 1 }` | Regular | Presencia en diagrama |
| `onlyoffice_sessions` | `{ expires_at: 1 }` | **TTL** | Auto-limpieza de sesiones OnlyOffice |
| `onlyoffice_sessions` | `{ document_id: 1, webhook_status: 1 }` | Regular | Sesiones PENDING por documento |
| `onlyoffice_sessions` | `{ session_key: 1, webhook_status: 1 }` | Regular | Correlacionar webhook de OnlyOffice |
| `ml_predictions` | `{ process_instance_id: 1, type: 1, generated_at: -1 }` | Regular | Última predicción por trámite |
