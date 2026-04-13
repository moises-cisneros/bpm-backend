# API Contract - Policy Management

Base URL: `http://localhost:8080`
Ultima actualizacion: 2026-04-12

Este contrato cubre exclusivamente el CRUD de politicas y la publicacion con validacion de grafo BPM.

## Seguridad

Todos los endpoints requieren:

- `Authorization: Bearer <JWT>`
- Rol `ROLE_ADMIN`

Si el usuario no cumple permisos:

- `401 Unauthorized` cuando falta token o es invalido
- `403 Forbidden` cuando no tiene rol ADMIN

## Modelo de Respuesta de Listado

`GET /api/v1/policies` retorna una lista de `PolicySummaryResponse`:

```json
{
  "id": "6640b2c3e5d1f9b2e3f5a7b8",
  "name": "Instalar Medidor",
  "description": "Flujo principal de instalacion",
  "version": 1,
  "status": "DRAFT | PUBLISHED | COMPLETED",
  "metrics": {
    "totalInstances": 12,
    "activeInstances": 2,
    "completedInstances": 9,
    "cancelledInstances": 1
  }
}
```

Regla de `metrics`:

- Si `status` es `DRAFT`: `metrics` es `null`.
- Si `status` es `PUBLISHED`: `metrics` es `null`.
- Si `status` es `COMPLETED`: `metrics` contiene contadores basicos de ejecucion.

## Endpoints

### 1) GET /api/v1/policies

Lista politicas. Soporta filtro opcional por estado de vista.

Query params:

- `status` (opcional): `DRAFT | PUBLISHED | COMPLETED`

Response `200 OK`:

```json
[
  {
    "id": "p1",
    "name": "Instalar Medidor",
    "description": null,
    "version": 1,
    "status": "DRAFT",
    "metrics": null
  },
  {
    "id": "p2",
    "name": "Corte por mora",
    "description": "Version productiva",
    "version": 3,
    "status": "COMPLETED",
    "metrics": {
      "totalInstances": 40,
      "activeInstances": 3,
      "completedInstances": 35,
      "cancelledInstances": 2
    }
  }
]
```

Error `400 Bad Request` por filtro invalido:

```json
{
  "type": "/errors/bad-request",
  "title": "Bad Request",
  "status": 400,
  "detail": "status invalido. Valores permitidos: DRAFT, PUBLISHED, COMPLETED",
  "timestamp": "2026-04-12T20:30:00Z"
}
```

### 2) POST /api/v1/policies

Crea una politica en estado `DRAFT` con grafo vacio.

Request body:

```json
{
  "name": "Nueva Politica"
}
```

Campos:

- `name` (requerido)

Response `201 Created`:

```json
{
  "id": "p3",
  "name": "Nueva Politica",
  "description": null,
  "version": 1,
  "status": "DRAFT",
  "metrics": null
}
```

Error `400 Bad Request` por validacion:

```json
{
  "type": "/errors/validation",
  "title": "Bad Request",
  "status": 400,
  "detail": "Validacion fallida",
  "timestamp": "2026-04-12T20:30:00Z",
  "fields": {
    "name": "name es requerido"
  }
}
```

### 3) PUT /api/v1/policies/{id}/metadata

Edita metadatos de una politica `DRAFT`.

Request body (al menos un campo):

```json
{
  "name": "Instalar Medidor - v2",
  "description": "Flujo con nuevos controles"
}
```

Response `200 OK`:

```json
{
  "id": "p1",
  "name": "Instalar Medidor - v2",
  "description": "Flujo con nuevos controles",
  "version": 1,
  "status": "DRAFT",
  "metrics": null
}
```

Errores:

- `404 Not Found` si la politica no existe
- `409 Conflict` si la politica no esta en `DRAFT`

### 4) DELETE /api/v1/policies/{id}

Elimina una politica solo si esta en `DRAFT`.

Response `204 No Content`.

Errores:

- `404 Not Found` si la politica no existe
- `409 Conflict` si la politica no esta en `DRAFT`

### 5) POST /api/v1/policies/{id}/publish

Publica una politica (`DRAFT -> PUBLISHED`) ejecutando validacion estricta del grafo.

Response `200 OK` cuando valida correctamente:

```json
{
  "id": "p1",
  "status": "PUBLISHED",
  "message": "Politica publicada correctamente"
}
```

Error `400 Bad Request` si falla validacion algoritmica:

```json
{
  "type": "/errors/policy-graph-invalid",
  "title": "Bad Request",
  "status": 400,
  "detail": "La politica 'p1' no puede publicarse porque el grafo contiene errores de validacion.",
  "timestamp": "2026-04-12T20:30:00Z",
  "errors": [
    "El nodo 'n7' debe tener parentId apuntando a un SWIMLANE.",
    "El nodo ACTION/estandar 'n4' debe tener in-degree=1 y out-degree<=1."
  ]
}
```

Errores adicionales:

- `404 Not Found` si la politica no existe
- `409 Conflict` si la politica ya no esta en `DRAFT`

## Reglas Algoritmicas de Publicacion

Al publicar, el backend valida:

1. Contencion en swimlanes: todo nodo no `SWIMLANE` debe tener `parentId` valido apuntando a un `SWIMLANE`.
2. Nodos `ACTION`/estandar: exactamente 1 entrada y maximo 1 salida.
3. Nodos `DECISION`: 1 entrada y exactamente 2 salidas.
4. Nodos `PARALLEL`: 1 entrada y una o multiples salidas.
5. Inicio/Fin: exactamente 1 `START` (0 entradas, 1 salida) y al menos 1 `END` (1 entrada, 0 salidas).

Si falla cualquier regla:

- se corta la publicacion,
- se responde `400` con detalle de errores,
- la politica permanece en estado `DRAFT`.

## Restriccion de Edicion por WebSocket

Canal de edicion colaborativa:

- `SEND /app/diagram/{policyId}/update`

Regla:

- Si la politica esta `PUBLISHED`, el backend rechaza cualquier modificacion del grafo (inmutable).
