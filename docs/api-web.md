# Contrato API: Panel de Administración Web (bpm-web ↔ bpm-backend)

Este documento especifica el contrato de la API utilizada por el frontend en Angular.

---

## 1. Gestión de Usuarios y Roles

### `GET /api/v1/users`

**Propósito:** Listado de todos los usuarios (incluyendo inactivos).

- **Seguridad:** JWT (`ROLE_ADMIN`).
- **Response (200 OK):** Lista completa de usuarios con roles y departamentos.

### `PATCH /api/v1/users/{id}/deactivate`

**Propósito:** Soft-delete de un usuario con motivo obligatorio.

- **Seguridad:** JWT (`ROLE_ADMIN`).
- **Request Body:**

  ```json
  {
    "reason": "Transferencia a otra sucursal"
  }
  ```

### `POST /api/v1/tasks/reassign`

**Propósito:** Delegación masiva de tareas de un funcionario inactivo a otro activo.

- **Seguridad:** JWT (`ROLE_ADMIN`).
- **Request Body:**

  ```json
  {
    "fromUserId": "ObjectId",
    "toUserId": "ObjectId",
    "departmentId": "ObjectId"
  }
  ```

---

## 2. Gestión de Políticas de Negocio

### `POST /api/v1/policies`

**Propósito:** Crear una nueva política de negocio en estado DRAFT.

- **Seguridad:** JWT (`ROLE_ADMIN`).
- **Request Body:**

  ```json
  {
    "name": "Nueva Política",
    "description": "Descripción general"
  }
  ```

### `PUT /api/v1/policies/{id}/nodes`

**Propósito:** Guardar el grafo de nodos y conexiones de la política.

- **Seguridad:** JWT (`ROLE_ADMIN`).
- **Request Body:**

  ```json
  {
    "nodes": [
      {
        "id": "uuid",
        "type": "ACTION",
        "label": "Validación",
        "departmentId": "ObjectId",
        "documentPermission": "VIEW_EDIT"
      }
    ],
    "edges": [
      {
        "sourceNodeId": "uuid-start",
        "targetNodeId": "uuid-action"
      }
    ]
  }
  ```

### `POST /api/v1/policies/{id}/publish`

**Propósito:** Promover política DRAFT a PUBLISHED, generando una nueva versión inmutable.

- **Seguridad:** JWT (`ROLE_ADMIN`, debe ser el creador de la política).

---

## 3. Gestión Documental y S3

### `POST /api/v1/documents/upload`

**Propósito:** Subir documento a AWS S3 y registrar en MongoDB.

- **Seguridad:** JWT (`ROLE_FUNCIONARIO`, debe tener permisos `VIEW_EDIT` o `FULL_ACCESS` en el nodo actual del trámite).
- **Request (Multipart):** `file`, `processInstanceId`, `nodeId`.

### `GET /api/v1/documents/{id}/url`

**Propósito:** Obtener Presigned URL de AWS S3 para previsualizar/descargar.

- **Seguridad:** JWT (Requiere permiso mínimo `VIEW_ONLY`).

### `GET /api/v1/documents/audit`

**Propósito:** Consultar historial de accesos/trazabilidad documental.

- **Seguridad:** JWT (`ROLE_ADMIN`).
- **Response (200 OK):** Arreglo de `document_audit_logs`.

### `POST /api/v1/documents/etherpad/session`

**Propósito:** Iniciar una sesión de edición colaborativa en tiempo real (Etherpad).

- **Seguridad:** JWT (`ROLE_FUNCIONARIO`, `ROLE_ADMIN`).
- **Request Parameters:** `processInstanceId`.
- **Response (200 OK):** `authorId`, `groupId`, `padId`, `sessionId`, `etherpadUrl`.

---

## 4. Dashboard y Analítica

### `GET /api/v1/analytics/kpis`

**Propósito:** Obtener métricas y cuellos de botella de los procesos.

- **Seguridad:** JWT (`ROLE_ADMIN`).
- **Query Params:** `policyId` (opcional), `from`, `to`.
- **Response (200 OK):**

  ```json
  {
    "totalInstances": 150,
    "avgCompletionTimeHours": 48.5,
    "bottlenecks": [
      {
        "nodeId": "uuid-revisión",
        "avgDelayHours": 12.4
      }
    ]
  }
  ```

### `POST /api/v1/reports/execute`

**Propósito:** Ejecutar reportes en lenguaje natural generados vía IA.

- **Seguridad:** JWT (`ROLE_ADMIN`).
- **Request Body:**

  ```json
  {
    "collection": "process_instances",
    "pipeline": [ { "$match": { "status": "COMPLETED" } } ],
    "naturalLanguageQuery": "Trámites completados"
  }
  ```
