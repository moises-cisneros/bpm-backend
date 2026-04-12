# API Contract — BPM Backend (Fase 2)

> **Fuente única de verdad** para Frontend (Angular) y Mobile (Flutter).  
> Cubre: endpoints REST de la Iteración 1 + canales WebSocket STOMP de la Fase 2.  
> Última actualización: 2026-04-12. Base URL REST: `http://localhost:8080`  
> Endpoint WebSocket: `ws://localhost:8080/ws` (con SockJS fallback)

---

## Convenciones Globales

### Formato de Errores — RFC 9457 ProblemDetail

**Todas** las respuestas de error siguen [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457):

```json
{
  "type": "/errors/<error-type>",
  "title": "<HTTP Status Text>",
  "status": 4xx,
  "detail": "<Mensaje legible>",
  "instance": "/api/v1/...",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

Errores de validación (400) incluyen además:

```json
{
  "fields": { "campoConError": "must not be blank" }
}
```

### Códigos HTTP usados

| Código | Significado |
|--------|-------------|
| `200` | Éxito |
| `400` | Validación fallida / request malformado |
| `401` | JWT ausente, inválido o expirado |
| `403` | Rol insuficiente |
| `404` | Recurso no encontrado |
| `409` | Conflicto de estado (tarea ya reclamada, estado incorrecto) |

### Timestamps

Todos los timestamps: ISO 8601 UTC — `"2026-04-12T18:30:00Z"`.

### Autenticación REST

```
Authorization: Bearer <JWT>
```

El JWT se obtiene del endpoint `POST /api/v1/auth/login`. Expira en 24 h.  
El `departmentName` **nunca** se envía desde el cliente; el backend lo extrae del JWT.

### Roles

| Rol | Acceso |
|-----|--------|
| `ROLE_ADMIN` | `/api/v1/policies/**`, `/api/v1/kpi/**`, `/api/v1/departments/**`, `/api/v1/tasks/**` |
| `ROLE_FUNCIONARIO` | `/api/v1/tasks/**`, `/api/v1/process-instances/**` |

---

## Cuentas precargadas (Seeder)

| Email | Contraseña | Rol | Departamento |
|-------|-----------|-----|--------------|
| `admin@bpm.com` | `admin123` | `ROLE_ADMIN` | — |
| `medicion@bpm.com` | `func123` | `ROLE_FUNCIONARIO` | Medición |
| `comercial@bpm.com` | `func123` | `ROLE_FUNCIONARIO` | Comercial |
| `tecnico@bpm.com` | `func123` | `ROLE_FUNCIONARIO` | Técnico |
| `administracion@bpm.com` | `func123` | `ROLE_FUNCIONARIO` | Administración |

---

## Sección A — Endpoints REST

---

### A1. `POST /api/v1/auth/login`

Endpoint **público**. Devuelve el JWT para usar en todos los demás endpoints.

**Headers requeridos**

| Header | Valor |
|--------|-------|
| `Content-Type` | `application/json` |

**Request Body**

```json
{
  "email": "medicion@bpm.com",
  "password": "func123"
}
```

| Campo | Tipo | Validación | |
|-------|------|------------|-|
| `email` | `string` | `@Email`, `@NotBlank` | ✅ requerido |
| `password` | `string` | `@NotBlank` | ✅ requerido |

> ⚠️ El campo es `email`, no `username`.

**Response 200 OK**

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoiUk9MRV9GVU5DSU9OQVJJT...",
  "email": "medicion@bpm.com",
  "role": "ROLE_FUNCIONARIO",
  "fullName": "Funcionario Medición"
}
```

| Campo | Tipo | Descripción |
|-------|------|-------------|
| `token` | `string` | JWT firmado HS256, expira 24 h |
| `email` | `string` | Email del usuario autenticado |
| `role` | `string` | `"ROLE_ADMIN"` \| `"ROLE_FUNCIONARIO"` |
| `fullName` | `string` | Nombre completo |

**Response 400 — Validación fallida**

```json
{
  "type": "/errors/validation",
  "title": "Bad Request",
  "status": 400,
  "detail": "Validación fallida",
  "timestamp": "2026-04-12T18:30:00Z",
  "fields": {
    "email": "must not be blank"
  }
}
```

**Response 401 — Credenciales inválidas**

```json
{
  "type": "/errors/unauthorized",
  "title": "Unauthorized",
  "status": 401,
  "detail": "Credenciales inválidas o token expirado.",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

**cURL**

```bash
curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"medicion@bpm.com","password":"func123"}'
```

**Postman**

```
POST http://localhost:8080/api/v1/auth/login
Headers: Content-Type: application/json
Body (raw JSON): {"email":"medicion@bpm.com","password":"func123"}
Test: pm.environment.set("JWT_TOKEN", pm.response.json().token)
```

---

### A2. `GET /api/v1/tasks/available`

Tablero Pull del funcionario. Devuelve las tareas en estado `AVAILABLE` de su departamento.  
El `departmentName` se extrae del JWT — **el cliente NO lo envía**.

**Headers requeridos**

| Header | Valor |
|--------|-------|
| `Authorization` | `Bearer <JWT>` |

**Request Body** — Ninguno (GET)

**Response 200 OK — Con tareas**

```json
[
  {
    "instanceId": "6630a1f2e4b0c8a1d2e3f4a5",
    "taskId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
    "nodeId": "b5c7d8e9-1234-5678-9abc-def012345678",
    "departmentName": "Medición",
    "clientName": "Juan Pérez",
    "policyName": "Instalar Medidor",
    "status": "AVAILABLE",
    "availableAt": "2026-04-12T14:30:00Z"
  }
]
```

**Response 200 OK — Sin tareas** → `[]`

| Campo | Tipo | Descripción |
|-------|------|-------------|
| `instanceId` | `string` | ObjectId MongoDB del `ProcessInstance` |
| `taskId` | `string` | UUID del `TaskRecord` — **usar en `/claim` y `/complete`** |
| `nodeId` | `string` | UUID del nodo del grafo de la política |
| `departmentName` | `string` | Departamento responsable |
| `clientName` | `string` | Nombre del cliente del trámite |
| `policyName` | `string` | Nombre de la política |
| `status` | `string` | Siempre `"AVAILABLE"` en este endpoint |
| `availableAt` | `string\|null` | ISO 8601 UTC |

**Response 401** — ver formato global

**cURL**

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"medicion@bpm.com","password":"func123"}' | jq -r '.token')

curl -s -X GET http://localhost:8080/api/v1/tasks/available \
  -H "Authorization: Bearer $TOKEN"
```

**Postman**

```
GET http://localhost:8080/api/v1/tasks/available
Headers: Authorization: Bearer {{JWT_TOKEN}}
```

---

### A3. `POST /api/v1/tasks/{taskId}/claim`

Auto-asignación atómica mediante `findAndModify` MongoDB. Sin condición de carrera.

**Path Parameters**

| Parámetro | Tipo | Descripción |
|-----------|------|-------------|
| `taskId` | `string` | UUID del `TaskRecord` obtenido de `/available` |

**Headers requeridos**

| Header | Valor |
|--------|-------|
| `Authorization` | `Bearer <JWT>` |

**Request Body** — Ninguno. El servidor usa el JWT para asignación.

**Response 200 OK**

```json
{
  "instanceId": "6630a1f2e4b0c8a1d2e3f4a5",
  "taskId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
  "assigneeId": "medicion@bpm.com",
  "departmentName": "Medición",
  "status": "IN_PROGRESS",
  "message": "Tarea reclamada exitosamente."
}
```

> ⚠️ El `status` tras el claim es `"IN_PROGRESS"`, **NO** `"CLAIMED"`.

**Response 404 — Tarea no encontrada**

```json
{
  "type": "/errors/task-not-found",
  "title": "Not Found",
  "status": 404,
  "detail": "Tarea no encontrada con id: d290f1ee-...",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

**Response 409 — Tarea ya reclamada (condición de carrera)**

```json
{
  "type": "/errors/task-already-claimed",
  "title": "Conflict",
  "status": 409,
  "detail": "La tarea 'd290f1ee-...' ya fue reclamada o no está disponible.",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

**Cuándo ocurre 409:** otro funcionario reclamó antes (atomicidad garantizada), la tarea no está en `AVAILABLE`, o el `departmentName` del JWT no coincide con el de la tarea.

**cURL**

```bash
# Reemplazar TASK_ID con un taskId del endpoint /available
curl -s -X POST http://localhost:8080/api/v1/tasks/TASK_ID/claim \
  -H "Authorization: Bearer $TOKEN"
```

**Postman**

```
POST http://localhost:8080/api/v1/tasks/{{TASK_ID}}/claim
Headers: Authorization: Bearer {{JWT_TOKEN}}
Body: ninguno
```

---

### A4. `PATCH /api/v1/tasks/{taskId}/complete`

Completa una tarea `IN_PROGRESS` enviando los datos del formulario. Activa la Máquina de Estados que libera las siguientes tareas según el grafo de la política y emite eventos WebSocket.

**Path Parameters**

| Parámetro | Tipo | Descripción |
|-----------|------|-------------|
| `taskId` | `string` | UUID del `TaskRecord` en estado `IN_PROGRESS` |

**Headers requeridos**

| Header | Valor |
|--------|-------|
| `Authorization` | `Bearer <JWT>` |
| `Content-Type` | `application/json` |

**Request Body**

```json
{
  "formData": {
    "approved": "true",
    "comments": "Medidor instalado correctamente",
    "readingValue": "1250"
  }
}
```

| Campo | Tipo | Validación | |
|-------|------|------------|-|
| `formData` | `object` | `@NotNull` — mapa arbitrario de campos del formulario | ✅ requerido |

> Los campos dentro de `formData` son libres (definidos por el `formSchema` del nodo). Los valores del mapa son siempre `string` desde el cliente. El evaluador de condiciones los convierte según el operador (`eq`, `neq`, `gt`, `lt`).

**Response 200 OK**

```json
{
  "instanceId": "6630a1f2e4b0c8a1d2e3f4a5",
  "taskId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
  "taskStatus": "COMPLETED",
  "instanceStatus": "ACTIVE",
  "message": "Tarea completada. El flujo ha avanzado."
}
```

Si era la última tarea del flujo, `instanceStatus` será `"COMPLETED"`:

```json
{
  "instanceId": "6630a1f2e4b0c8a1d2e3f4a5",
  "taskId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
  "taskStatus": "COMPLETED",
  "instanceStatus": "COMPLETED",
  "message": "Tarea completada. El flujo ha avanzado."
}
```

| Campo | Tipo | Descripción |
|-------|------|-------------|
| `instanceId` | `string` | ObjectId MongoDB del `ProcessInstance` |
| `taskId` | `string` | UUID del `TaskRecord` completado |
| `taskStatus` | `string` | Siempre `"COMPLETED"` en éxito |
| `instanceStatus` | `string` | `"ACTIVE"` \| `"COMPLETED"` \| `"CANCELLED"` |
| `message` | `string` | Mensaje de confirmación |

**Response 400 — formData nulo**

```json
{
  "type": "/errors/validation",
  "title": "Bad Request",
  "status": 400,
  "detail": "Validación fallida",
  "timestamp": "2026-04-12T18:30:00Z",
  "fields": {
    "formData": "must not be null"
  }
}
```

**Response 404 — Tarea no encontrada**

```json
{
  "type": "/errors/task-not-found",
  "title": "Not Found",
  "status": 404,
  "detail": "Tarea no encontrada con id: d290f1ee-...",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

**Response 409 — Tarea no está en IN_PROGRESS**

```json
{
  "type": "/errors/task-not-in-progress",
  "title": "Conflict",
  "status": 409,
  "detail": "La tarea 'd290f1ee-...' no está en estado IN_PROGRESS. Estado actual: AVAILABLE",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

**cURL — flujo completo**

```bash
# 1. Login
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"medicion@bpm.com","password":"func123"}' | jq -r '.token')

# 2. Ver tareas disponibles
TASK_ID=$(curl -s -X GET http://localhost:8080/api/v1/tasks/available \
  -H "Authorization: Bearer $TOKEN" | jq -r '.[0].taskId')

# 3. Reclamar tarea
curl -s -X POST "http://localhost:8080/api/v1/tasks/$TASK_ID/claim" \
  -H "Authorization: Bearer $TOKEN"

# 4. Completar tarea con formData
curl -s -X PATCH "http://localhost:8080/api/v1/tasks/$TASK_ID/complete" \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"formData":{"approved":"true","comments":"Revisado OK"}}'
```

**Postman**

```
PATCH http://localhost:8080/api/v1/tasks/{{TASK_ID}}/complete
Headers:
  Authorization: Bearer {{JWT_TOKEN}}
  Content-Type: application/json
Body (raw JSON):
  {"formData":{"approved":"true","comments":"Revisado OK"}}
```

**Efecto secundario (WebSocket):** tras completar exitosamente, la Máquina de Estados emite automáticamente un mensaje en `/topic/tickets/{departmentName}` para cada tarea siguiente liberada (ver Sección B).

---

## Sección B — Canales WebSocket (STOMP)

### Conexión

**Endpoint de handshake:** `ws://localhost:8080/ws` (con SockJS: `http://localhost:8080/ws`)

**Seguridad del handshake:** El JWT se envía en el header STOMP `CONNECT`:

```
CONNECT
Authorization:Bearer eyJhbGci...
```

Si el JWT está ausente, es inválido o está expirado → la conexión **es rechazada** en el `ChannelInterceptor` antes de que el cliente pueda suscribirse.

**Código cliente Angular/SockJS:**

```javascript
const socket = new SockJS('http://localhost:8080/ws');
const stompClient = Stomp.over(socket);
stompClient.connect(
  { 'Authorization': 'Bearer ' + jwtToken },
  (frame) => { /* conexión OK */ },
  (error) => { /* 1008 Policy Violation — JWT inválido */ }
);
```

---

### B1. Canal `/topic/tickets/{departmentName}`

**Propósito:** Tablero Pull — notifica a todos los funcionarios de un departamento cuando una nueva tarea queda disponible.

**Emisor:** `WorkflowStateMachine` (automáticamente al completar una tarea via `PATCH /complete`).

**Seguridad de suscripción:** El `StompAuthChannelInterceptor` valida que el `departmentName` del JWT del suscriptor coincida **exactamente** con el `{departmentName}` en la URL del canal. Un funcionario de Medición NO puede suscribirse a `/topic/tickets/Comercial`.

**Suscripción cliente:**

```javascript
stompClient.subscribe(
  '/topic/tickets/Medición',
  (message) => {
    const task = JSON.parse(message.body);
    // Agregar al tablero Pull
  }
);
```

**Payload emitido (mensaje JSON):**

```json
{
  "taskId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
  "nodeId": "b5c7d8e9-1234-5678-9abc-def012345678",
  "departmentName": "Medición",
  "availableAt": "2026-04-12T18:35:00Z"
}
```

| Campo | Tipo | Descripción |
|-------|------|-------------|
| `taskId` | `string` | UUID del `TaskRecord` — usar en `POST /claim` |
| `nodeId` | `string` | UUID del nodo del grafo |
| `departmentName` | `string` | Departamento al que pertenece la tarea |
| `availableAt` | `string` | ISO 8601 UTC — cuándo quedó disponible |

> **Modelo Pull:** recibir este mensaje NO asigna la tarea. El funcionario debe llamar a `POST /api/v1/tasks/{taskId}/claim` para tomarla.

---

### B2. Canal `/topic/diagram/{policyId}`

**Propósito:** Colaboración en tiempo real — múltiples admins editan el mismo grafo de política `DRAFT` simultáneamente.

**Emisor:** El servidor, al recibir actualizaciones en `/app/diagram/{policyId}/update` (ver B3).

**Seguridad de suscripción:** Solo `ROLE_ADMIN` puede suscribirse. El `StompAuthChannelInterceptor` rechaza suscripciones de funcionarios a este canal.

**Suscripción cliente:**

```javascript
stompClient.subscribe(
  `/topic/diagram/${policyId}`,
  (message) => {
    const snapshot = JSON.parse(message.body);
    // Actualizar el canvas del diagrama con snapshot.nodes + snapshot.edges
  }
);
```

**Payload emitido (snapshot del grafo completo):**

```json
{
  "policyId": "6640b2c3e5d1f9b2e3f5a7b8",
  "nodes": [
    {
      "id": "b5c7d8e9-1234-5678-9abc-def012345678",
      "type": "ACTION",
      "departmentName": "Medición",
      "parentId": "a1b2c3d4-0000-0000-0000-000000000001",
      "label": "Inspección en campo",
      "formSchema": [],
      "prerequisites": { "mode": "ALL", "nodeIds": [] }
    }
  ],
  "edges": [
    {
      "id": "e1f2a3b4-5678-9012-3456-789012345678",
      "sourceNodeId": "b5c7d8e9-1234-5678-9abc-def012345678",
      "targetNodeId": "c6d8e9f0-2345-6789-abcd-ef0123456789",
      "condition": "approved:eq:true"
    }
  ]
}
```

---

### B3. Destino `/app/diagram/{policyId}/update`

**Propósito:** Un admin envía modificaciones al grafo. El servidor valida y hace broadcast a `/topic/diagram/{policyId}`.

**Quién puede publicar:** Solo `ROLE_ADMIN`. El servidor verifica además que la política esté en estado `DRAFT` — si está `PUBLISHED`, el servidor responde con error STOMP.

**Publicación cliente:**

```javascript
stompClient.send(
  `/app/diagram/${policyId}/update`,
  {},
  JSON.stringify(diagramUpdatePayload)
);
```

**Payload enviado al servidor:**

```json
{
  "nodes": [
    {
      "id": "b5c7d8e9-1234-5678-9abc-def012345678",
      "type": "ACTION",
      "departmentName": "Medición",
      "parentId": "a1b2c3d4-0000-0000-0000-000000000001",
      "label": "Inspección en campo",
      "formSchema": [],
      "prerequisites": { "mode": "ALL", "nodeIds": [] }
    }
  ],
  "edges": [
    {
      "id": "e1f2a3b4-5678-9012-3456-789012345678",
      "sourceNodeId": "b5c7d8e9-1234-5678-9abc-def012345678",
      "targetNodeId": "c6d8e9f0-2345-6789-abcd-ef0123456789",
      "condition": null
    }
  ]
}
```

| Campo | Tipo | Descripción |
|-------|------|-------------|
| `nodes` | `Node[]` | Lista completa de nodos del grafo |
| `edges` | `Edge[]` | Lista completa de aristas del grafo |

> **El servidor hace broadcast del grafo completo** (no solo el delta) a todos los admins suscritos a `/topic/diagram/{policyId}`.

---

## Sección C — Flujo E2E Completo

```
┌─────────────────────────────────────────────────────────────────────┐
│ REST — Flujo de funcionario                                        │
├──┬──────────────────────────────────────────────────────────────────┤
│1 │ POST /api/v1/auth/login                                         │
│  │ {"email":"medicion@bpm.com","password":"func123"}               │
│  │ → token JWT con claim departmentName="Medición"                 │
├──┼──────────────────────────────────────────────────────────────────┤
│2 │ WS CONNECT /ws  (Header: Authorization: Bearer <token>)         │
│  │ → Interceptor valida JWT → conexión aceptada                    │
├──┼──────────────────────────────────────────────────────────────────┤
│3 │ WS SUBSCRIBE /topic/tickets/Medición                            │
│  │ → Interceptor verifica dept coincide → suscripción aceptada     │
├──┼──────────────────────────────────────────────────────────────────┤
│4 │ GET /api/v1/tasks/available                                     │
│  │ → Lista de tareas AVAILABLE para dept "Medición"                │
├──┼──────────────────────────────────────────────────────────────────┤
│5 │ POST /api/v1/tasks/{taskId}/claim                               │
│  │ → findAndModify atómico → status: IN_PROGRESS                   │
├──┼──────────────────────────────────────────────────────────────────┤
│6 │ PATCH /api/v1/tasks/{taskId}/complete                           │
│  │ {"formData":{"approved":"true","comments":"OK"}}                │
│  │ → WorkflowStateMachine evalúa condiciones, libera siguiente     │
│  │ → Emite a /topic/tickets/Comercial (próximo departamento)       │
│  │ → Response: taskStatus=COMPLETED, instanceStatus=ACTIVE         │
├──┼──────────────────────────────────────────────────────────────────┤
│7 │ WS recibe en /topic/tickets/Comercial:                          │
│  │ {"taskId":"...","departmentName":"Comercial","availableAt":"..."} │
└──┴──────────────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────────────────┐
│ WebSocket — Flujo de admin (edición colaborativa)                   │
├──┬──────────────────────────────────────────────────────────────────┤
│1 │ POST /api/v1/auth/login → token JWT ROLE_ADMIN                  │
├──┼──────────────────────────────────────────────────────────────────┤
│2 │ WS CONNECT /ws (Header: Authorization: Bearer <token>)          │
├──┼──────────────────────────────────────────────────────────────────┤
│3 │ WS SUBSCRIBE /topic/diagram/{policyId}                          │
├──┼──────────────────────────────────────────────────────────────────┤
│4 │ WS SEND /app/diagram/{policyId}/update → {nodes, edges}         │
│  │ → Servidor valida ROLE_ADMIN + DRAFT                            │
│  │ → Persiste en MongoDB                                           │
│  │ → Broadcast a /topic/diagram/{policyId} con grafo actualizado   │
└──┴──────────────────────────────────────────────────────────────────┘
```

---

## Sección D — Errores de WebSocket

| Situación | Comportamiento del servidor |
|-----------|----------------------------|
| CONNECT sin JWT | Conexión rechazada — `StompAuthChannelInterceptor` lanza `MessageDeliveryException` |
| CONNECT con JWT expirado | Ídem — conexión rechazada |
| SUBSCRIBE a `/topic/tickets/OtroDept` | Suscripción rechazada — `departmentName` del JWT no coincide |
| SUBSCRIBE a `/topic/diagram/...` siendo FUNCIONARIO | Suscripción rechazada — rol insuficiente |
| SEND a `/app/diagram/...` siendo FUNCIONARIO | Mensaje rechazado — `@PreAuthorize("hasRole('ADMIN')")` |
| SEND sobre política PUBLISHED | Mensaje rechazado — error STOMP de regla de negocio |
