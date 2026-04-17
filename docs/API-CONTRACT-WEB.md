# API Contract Web (Angular)

Version: 2026-04-17 (Fase 2)
Base URL REST: [http://localhost:8080](http://localhost:8080)
WebSocket endpoint: [ws://localhost:8080/ws](ws://localhost:8080/ws) (SockJS)

Este documento define los contratos para el frontend web del Diseñador de Políticas, con foco en:

- persistencia segura del grafo BPMN;
- soporte de propiedades Fase 2 (acciones, decisiones, swimlanes);
- ciclo de vida DRAFT -> PUBLISHED.

## 1) Autenticacion

### POST /api/v1/auth/login

Uso: obtener JWT para llamadas REST y STOMP.

Request:

```json
{
  "email": "admin@bpm.com",
  "password": "admin123"
}
```

Response 200:

```json
{
  "token": "<jwt>",
  "email": "admin@bpm.com",
  "role": "ROLE_ADMIN",
  "fullName": "Administrador Global"
}
```

## 2) Politicas (REST)

Auth: Bearer JWT (ROLE_ADMIN)

### GET /api/v1/policies

Uso: listado general para panel/selector.

Query param opcional:

- status: DRAFT | PUBLISHED | COMPLETED

Response 200 (resumen):

```json
[
  {
    "id": "policy-1",
    "name": "Instalar Medidor",
    "description": "Flujo principal",
    "version": 1,
    "status": "DRAFT",
    "metrics": null
  }
]
```

### GET /api/v1/policies/drafts

Uso: recuperar solo borradores editables (fuente para listado de edición).

Response 200: mismo formato de /api/v1/policies.

### GET /api/v1/policies/{id}

Uso: cargar política completa (independiente de su estado).

### GET /api/v1/policies/drafts/{id}

Uso: recuperar un borrador editable por id.

- Si la política no está en DRAFT, retorna conflicto de edición.

Request:

- Method: GET
- Path param: id (string)
- Headers requeridos:
  - Authorization: Bearer {token}
  - Accept: application/json
- Body: no aplica (request sin payload)

Errores comunes:

- 401 Unauthorized: token ausente, mal formado o expirado.
- 403 Forbidden: usuario autenticado sin permisos efectivos en capa de negocio.

Response 200 (detalle completo):

```json
{
  "id": "policy-1",
  "name": "Instalar Medidor",
  "description": "Flujo principal",
  "version": 1,
  "status": "DRAFT",
  "hostAdminId": "admin@bpm.com",
  "nodes": [
    {
      "id": "lane-1",
      "type": "SWIMLANE",
      "category": "SWIMLANE",
      "departmentName": "Comercial",
      "departmentId": "dept-comercial",
      "parentId": null,
      "group": null,
      "size": "1200 280",
      "width": 1200,
      "height": 280,
      "label": "Carril Comercial",
      "description": "Swimlane principal",
      "formSchema": [],
      "prerequisites": null,
      "actionType": null,
      "actionName": null,
      "conditions": null
    },
    {
      "id": "task-1",
      "type": "ACTION",
      "category": "ACTION",
      "departmentName": null,
      "departmentId": null,
      "parentId": "lane-1",
      "group": "lane-1",
      "size": "260 100",
      "width": 260,
      "height": 100,
      "label": "Solicitar documentos",
      "description": "Carga inicial",
      "formSchema": [],
      "prerequisites": null,
      "actionType": "UPLOAD_DOCUMENT",
      "actionName": "Carga de DNI",
      "conditions": null
    },
    {
      "id": "decision-1",
      "type": "DECISION",
      "category": "DECISION",
      "departmentName": null,
      "departmentId": null,
      "parentId": "lane-1",
      "group": "lane-1",
      "label": "Documentación completa?",
      "conditions": ["Completa", "Incompleta"]
    }
  ],
  "edges": [
    {
      "id": "edge-1",
      "sourceNodeId": "task-1",
      "targetNodeId": "decision-1",
      "condition": null
    }
  ]
}
```

### POST /api/v1/policies

Uso: crear política en DRAFT.

Request:

```json
{
  "name": "Nueva Politica",
  "description": "Descripcion opcional"
}
```

### PUT /api/v1/policies/{id}/metadata

Uso: actualizar metadatos de política DRAFT.

Headers requeridos:

- Authorization: Bearer {token}
- Content-Type: application/json

### DELETE /api/v1/policies/{id}

Uso: eliminar política en estado DRAFT.

### POST /api/v1/policies/{id}/publish

Uso: publicar política (DRAFT -> PUBLISHED) con validación de grafo.

Headers requeridos:

- Authorization: Bearer {token}
- Content-Type: application/json

Response 200:

```json
{
  "id": "policy-1",
  "status": "PUBLISHED",
  "message": "Politica publicada correctamente"
}
```

Errores esperados al publicar:

- 400 /errors/policy-graph-invalid: grafo inválido (ej: sin START o sin END).
- 409 /errors/policy-not-editable: la política ya fue publicada.

## 3) Catalogo Maestro de Departamentos

### GET /api/v1/departments

Uso: poblar paleta drag and drop y selector de departamento para swimlanes.

## 4) IA para comandos de diagrama

### POST /api/v1/ai/diagram/command

Uso: pedir sugerencias de cambios al diagrama.

## 5) WebSocket STOMP para colaboración

### Handshake

- Endpoint: /ws (SockJS habilitado)
- Header requerido en CONNECT: Authorization: Bearer {jwt}

### Seguridad

- Para SUBSCRIBE y SEND en canales de diagrama se requiere ROLE_ADMIN.

### Suscripción

- SUBSCRIBE /topic/diagram/{policyId}

Payload recibido (DiagramSnapshotResponse):

```json
{
  "policyId": "policy-1",
  "sessionId": "8f01b",
  "clientSessionId": "tab-123",
  "nodes": [
    {
      "id": "task-1",
      "type": "ACTION",
      "category": "ACTION",
      "departmentName": null,
      "departmentId": null,
      "parentId": "lane-1",
      "group": "lane-1",
      "size": "320 100",
      "width": 320,
      "height": 100,
      "label": "Validar requisitos",
      "description": "Revision inicial",
      "formSchema": [],
      "prerequisites": null,
      "actionType": "FORM",
      "actionName": "Formulario comercial",
      "conditions": null
    }
  ],
  "edges": [
    {
      "id": "edge-1",
      "sourceNodeId": "lane-1",
      "targetNodeId": "task-1",
      "condition": null
    }
  ]
}
```

### Publicación de cambios

- SEND /app/diagram/{policyId}/update

Payload esperado (DiagramUpdateRequest):

```json
{
  "nodes": [
    {
      "id": "lane-1",
      "type": "SWIMLANE",
      "category": "SWIMLANE",
      "departmentName": "Comercial",
      "departmentId": "dept-comercial",
      "parentId": null,
      "group": null,
      "size": "1450 280",
      "width": 1450,
      "height": 280,
      "label": "Carril Comercial"
    },
    {
      "id": "decision-1",
      "type": "DECISION",
      "category": "DECISION",
      "parentId": "lane-1",
      "group": "lane-1",
      "label": "Aprobado?",
      "conditions": ["Si", "No"]
    }
  ],
  "edges": [
    {
      "id": "edge-1",
      "sourceNodeId": "task-1",
      "targetNodeId": "decision-1",
      "condition": null
    }
  ],
  "isClearAll": false,
  "clientSessionId": "tab-123"
}
```

## 6) Modelo Node (Fase 2)

Campos del nodo:

- id: string (obligatorio)
- type: SWIMLANE | START | END | ACTION | DECISION | PARALLEL
- category: SWIMLANE | START | END | ACTION | DECISION | PARALLEL | null
- departmentName: string | null
- departmentId: string | null
- parentId: string | null
- group: string | null
- size: string | null (ej. "1450 280")
- width: number | null
- height: number | null
- loc: string | null (ej. "150 220")
- label: string | null
- description: string | null
- formSchema: array | null
- prerequisites: object | null
- actionType: FORM | UPLOAD_DOCUMENT | REGISTER_DATA | APPROVAL | NOTIFICATION | OTHER | null
- actionName: string | null
- conditions: string[] | null
- propiedades dinámicas adicionales: se aceptan y se reenvían sin pérdida.

## 7) Reglas críticas para jerarquía y persistencia

- Si un nodo hijo pertenece a swimlane, enviar group y parentId consistentes.
- El backend normaliza casos con solo uno de los dos campos (group o parentId).
- El backend rechaza payload vacío accidental cuando ya existe grafo persistido, salvo isClearAll=true.
- Para redimensionamiento de swimlane, enviar size completo y/o width + height; no enviar valores parciales inconsistentes.

## 8) Reglas anti-sobrescritura (obligatorio en frontend)

1. Abrir editor:
   - primero GET /api/v1/policies/drafts/{id} (o GET /api/v1/policies/{id} según vista);
   - luego hidratar GoJS;
   - recién después habilitar SEND STOMP.
2. No enviar payload vacío en reconexión automática.
3. Si falla carga REST inicial, bloquear envíos STOMP de sincronización.
4. Enviar snapshots completos (nodes + edges), no diffs parciales.

## 9) CORS

Orígenes permitidos:

- [http://localhost:4200](http://localhost:4200)
- [http://localhost:3000](http://localhost:3000)
- [http://localhost:\*](http://localhost:*)
- [http://127.0.0.1:\*](http://127.0.0.1:*)
- [http://10.0.2.2:\*](http://10.0.2.2:*)

Headers permitidos:

- Authorization
- Content-Type
- Accept
- allowedHeaders: \*
