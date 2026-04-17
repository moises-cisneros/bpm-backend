# API Contract Web (Angular)

Version: 2026-04-17
Base URL REST: http://localhost:8080
WebSocket endpoint: ws://localhost:8080/ws (SockJS)

Este documento define los contratos que el frontend web debe cumplir para evitar perdida de datos del diagrama (sobrescritura con payload vacio o sin jerarquia de grupos).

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

## 2) Politicas (fuente de verdad para carga inicial)

Auth: Bearer JWT (ROLE_ADMIN)

### GET /api/v1/policies

Uso: listado de politicas para selector/panel.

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

### GET /api/v1/policies/{id}

Uso: cargar el estado completo del editor de diagrama. Este endpoint es la fuente de verdad al abrir/recargar pantalla.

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
      "parentId": null,
      "group": null,
      "label": "Calle Comercial",
      "description": "Swimlane principal",
      "formSchema": [],
      "prerequisites": null
    },
    {
      "id": "task-1",
      "type": "ACTION",
      "category": "ACTION",
      "departmentName": null,
      "parentId": "lane-1",
      "group": "lane-1",
      "label": "Validar requisitos",
      "description": "Revision inicial",
      "formSchema": [],
      "prerequisites": null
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

### POST /api/v1/policies

Uso: crear politica draft.

Request:

```json
{
  "name": "Nueva Politica",
  "description": "Descripcion opcional"
}
```

### PUT /api/v1/policies/{id}/metadata

Uso: actualizar metadatos de politica draft.

Request:

```json
{
  "name": "Instalar Medidor v2",
  "description": "Nueva descripcion"
}
```

### POST /api/v1/policies/{id}/publish

Uso: publicar politica (DRAFT -> PUBLISHED) con validacion de grafo.

## 3) Catalogo Maestro de Departamentos

### GET /api/v1/departments

Uso: poblar paleta drag and drop en GoJS.

Response 200:

```json
[
  {
    "id": "67fa...",
    "name": "Medicion",
    "description": "Departamento de medidores y lectura de consumo",
    "color_code": "#4A90D9"
  }
]
```

## 4) IA para comandos de diagrama

### POST /api/v1/ai/diagram/command

Uso: pedir sugerencias de cambios al diagrama.

Request:

```json
{
  "prompt": "Agregar aprobacion tecnica despues de inspeccion",
  "policyId": "policy-1"
}
```

## 5) WebSocket STOMP para colaboracion

### Handshake

- Endpoint: /ws (SockJS habilitado)
- Header requerido en CONNECT:
  - Authorization: Bearer <JWT>

### Seguridad

- Para SUBSCRIBE y SEND en canales de diagrama se requiere ROLE_ADMIN.
- No enviar CONNECT sin Authorization.

### Suscripcion

- SUBSCRIBE /topic/diagram/{policyId}

Payload recibido en el frontend (DiagramSnapshotResponse):

```json
{
  "policyId": "policy-1",
  "nodes": [
    {
      "id": "task-1",
      "type": "ACTION",
      "category": "ACTION",
      "parentId": "lane-1",
      "group": "lane-1",
      "label": "Validar requisitos",
      "description": "Revision inicial",
      "formSchema": [],
      "prerequisites": null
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

### Publicacion de cambios

- SEND /app/diagram/{policyId}/update

Payload esperado (DiagramUpdateRequest):

```json
{
  "nodes": [
    {
      "id": "task-1",
      "type": "ACTION",
      "category": "ACTION",
      "departmentName": null,
      "parentId": "lane-1",
      "group": "lane-1",
      "label": "Validar requisitos",
      "description": "Revision inicial",
      "formSchema": [],
      "prerequisites": null
    }
  ],
  "edges": [
    {
      "id": "edge-1",
      "sourceNodeId": "lane-1",
      "targetNodeId": "task-1",
      "condition": null
    }
  ],
  "isClearAll": false
}
```

## 6) Tipos esperados por frontend

### Node (estructura minima recomendada)

- id: string (obligatorio)
- type: string (SWIMLANE | START | END | ACTION | DECISION | PARALLEL)
- category: string (mismo dominio que type)
- departmentName: string | null
- parentId: string | null
- group: string | null
- label: string | null
- description: string | null
- formSchema: array
- prerequisites: object | null

### Edge

- id: string (obligatorio)
- sourceNodeId: string (obligatorio)
- targetNodeId: string (obligatorio)
- condition: string | null

### Reglas criticas para no perder jerarquia

- Si un nodo hijo pertenece a una swimlane, enviar siempre group y parentId.
- No eliminar group accidentalmente al serializar/deserializar desde GoJS.
- Si la politica persistida tiene nodos con group y se envia un snapshot con 0 nodos agrupados, el backend puede rechazar el update para evitar corrupcion.

## 7) Reglas anti-sobrescritura (obligatorio en frontend)

1. Al abrir editor:
   - Primero GET /api/v1/policies/{id}
   - Cargar modelo GoJS con nodes/edges de REST
   - Solo despues habilitar envio STOMP

2. No enviar payload vacio al conectar:
   - Si nodes = [] y edges = [] en reconexion, no enviar automaticamente
   - Para borrar todo de forma intencional, enviar isClearAll = true

3. No enviar si carga inicial REST falla:
   - Mantener bloqueado el canal de salida STOMP
   - Mostrar reintento de carga

4. Enviar snapshots completos y consistentes:
   - El backend espera snapshot completo, no diffs parciales
   - Evitar mezclar estructuras parciales del front (por ejemplo nodeDataArray sin mapear a nodes)

## 8) Mapeo recomendado GoJS -> API

Si el modelo de GoJS usa nodeDataArray/linkDataArray, mapear explicitamente:

```ts
const payload = {
  nodes: diagram.model.nodeDataArray.map((n: any) => ({
    id: n.id,
    type: n.type,
    category: n.category,
    departmentName: n.departmentName ?? null,
    parentId: n.parentId ?? null,
    group: n.group ?? null,
    label: n.label ?? null,
    description: n.description ?? null,
    formSchema: Array.isArray(n.formSchema) ? n.formSchema : [],
    prerequisites: n.prerequisites ?? null
  })),
  edges: diagram.model.linkDataArray.map((e: any) => ({
    id: e.id,
    sourceNodeId: e.sourceNodeId,
    targetNodeId: e.targetNodeId,
    condition: e.condition ?? null
  })),
  isClearAll: false
};
```

## 9) CORS

Origenes permitidos:

- http://localhost:4200
- http://localhost:3000
- http://localhost:*
- http://127.0.0.1:*
- http://10.0.2.2:*

Headers permitidos:

- Authorization
- Content-Type
- Accept
- allowedHeaders: *
