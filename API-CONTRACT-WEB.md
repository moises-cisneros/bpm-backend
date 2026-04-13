# API Contract Web (Angular)

Version: 2026-04-12
Base URL REST: http://localhost:8080
WebSocket endpoint: ws://localhost:8080/ws

Este documento resume los endpoints que el frontend web debe consumir en esta iteracion.

## 1) Autenticacion

### POST /api/v1/auth/login

Uso: obtener JWT para el resto de llamadas REST y STOMP.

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

## 2) Catalogo Maestro de Departamentos (Paleta Swimlanes)

### GET /api/v1/departments

Auth: Bearer JWT (ROLE_ADMIN)
Uso: poblar paleta Drag & Drop en GoJS.

Headers:

- Authorization: Bearer <JWT>

Response 200:

```json
[
  {
    "id": "67fa...",
    "name": "Medicion",
    "description": "Departamento de medidores y lectura de consumo",
    "color_code": "#4A90D9"
  },
  {
    "id": "67fb...",
    "name": "Comercial",
    "description": "Departamento comercial y atencion al cliente",
    "color_code": "#E67E22"
  },
  {
    "id": "67fc...",
    "name": "Tecnico",
    "description": "Departamento de soporte tecnico en campo",
    "color_code": "#27AE60"
  }
]
```

## 3) IA para comandos de diagrama

### POST /api/v1/ai/diagram/command

Auth: Bearer JWT (ROLE_ADMIN)
Uso: pedir a IA comandos para modificar el diagrama.

Request:

```json
{
  "prompt": "Agregar aprobacion tecnica despues de inspeccion",
  "policyId": "demo-policy"
}
```

Response 200:

```json
{
  "commands": [
    {
      "action": "add_node",
      "nodeType": "ACTION",
      "label": "Aprobacion tecnica"
    }
  ],
  "explanation": "Se agrega una tarea de aprobacion tecnica."
}
```

## 4) WebSocket STOMP para colaboracion del diagrama

### Handshake

- Endpoint: /ws (SockJS habilitado)
- Header STOMP requerido en CONNECT:
  - Authorization: Bearer <JWT>

### Seguridad de contexto STOMP

- La autenticacion se fija en CONNECT y se propaga internamente a los hilos boundChannel.
- No enviar CONNECT sin Authorization, porque @PreAuthorize en MessageMapping requiere Authentication.
- Para publicar en /app/diagram/{policyId}/update se exige ROLE_ADMIN.

### Suscripcion de diagrama

- SUBSCRIBE /topic/diagram/{policyId}
- Requiere ROLE_ADMIN.

### Publicacion de cambios de diagrama

- SEND /app/diagram/{policyId}/update
- Requiere ROLE_ADMIN.

Payload DiagramUpdateRequest:

```json
{
  "nodes": [
    {
      "id": "node-1",
      "type": "SWIMLANE",
      "category": "SWIMLANE",
      "departmentName": "Comercial",
      "parentId": null,
      "label": "Calle Comercial",
      "formSchema": [],
      "prerequisites": null
    },
    {
      "id": "node-2",
      "type": "ACTION",
      "category": "ACTION",
      "departmentName": null,
      "parentId": "node-1",
      "label": "Validar requisitos",
      "formSchema": [],
      "prerequisites": null
    }
  ],
  "edges": [
    {
      "id": "edge-1",
      "sourceNodeId": "node-1",
      "targetNodeId": "node-2",
      "condition": null
    }
  ]
}
```

Notas de compatibilidad:

- Node.category ahora acepta: SWIMLANE, START, END, ACTION, DECISION.
- Para nodos de calle, enviar category=SWIMLANE evita errores de deserializacion.

## 5) Headers y CORS

CORS permitido para web:

- http://localhost:4200
- http://localhost:3000
- http://localhost:\*
- http://127.0.0.1:\*
- http://10.0.2.2:\*

Headers permitidos en preflight:

- Authorization
- Content-Type
- Accept
- y cualquier header adicional (allowedHeaders = \*)
