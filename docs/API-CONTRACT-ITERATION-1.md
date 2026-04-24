# API Contract — Iteración 1 (v1.0.0)

> **Fuente única de verdad** para Frontend (Angular) y Mobile (Flutter).  
> Última actualización: 2026-04-12.  
> Backend: Spring Boot 3.5 + MongoDB  
> Base URL: `http://localhost:8080`

---

## Convenciones Globales

### Formato de Errores — RFC 9457 (ProblemDetail)

**Todas** las respuestas de error del servidor siguen el estándar [RFC 9457 Problem Detail](https://www.rfc-editor.org/rfc/rfc9457). No usar `{error, message, path}` del formato legacy de Spring Boot.

```json
{
  "type": "/errors/<error-type>",
  "title": "<HTTP Status Text>",
  "status": 400,
  "detail": "<Mensaje legible para humanos>",
  "instance": "/api/v1/...",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

| Campo       | Tipo     | Descripción |
|-------------|----------|-------------|
| `type`      | `string` | URI que identifica el tipo de error. Siempre empieza con `/errors/`. |
| `title`     | `string` | Nombre del HTTP status (`Bad Request`, `Conflict`, `Not Found`, etc). |
| `status`    | `integer`| Código HTTP numérico. |
| `detail`    | `string` | Descripción legible del error específico. |
| `instance`  | `string` | Path del endpoint que generó el error. |
| `timestamp` | `string` | ISO 8601 UTC. |
| `fields`    | `object` | *Solo en errores de validación (400)*. Mapa `{campo: mensaje}`. |

### Timestamps

Todos los timestamps usan ISO 8601 en UTC: `"2026-04-12T18:30:00Z"`.

### Autenticación

Todos los endpoints protegidos requieren:

```
Authorization: Bearer <JWT>
```

El JWT se obtiene desde `POST /api/v1/auth/login`. Los claims embebidos incluyen `role`, `fullName` y `departmentName` (para funcionarios). **El cliente nunca debe enviar `departmentName` como parámetro;** el backend lo extrae del JWT.

### Roles

| Rol                | Acceso |
|--------------------|--------|
| `ROLE_ADMIN`       | `/api/v1/policies/**`, `/api/v1/kpi/**`, `/api/v1/departments/**`, `/api/v1/tasks/**` |
| `ROLE_FUNCIONARIO` | `/api/v1/tasks/**`, `/api/v1/process-instances/**` |

---

## Cuentas precargadas por el Seeder

| Email                      | Contraseña | Rol                  | Departamento   |
|----------------------------|------------|----------------------|----------------|
| `admin@bpm.com`            | `admin123` | `ROLE_ADMIN`         | —              |
| `medicion@bpm.com`         | `func123`  | `ROLE_FUNCIONARIO`   | Medición       |
| `comercial@bpm.com`        | `func123`  | `ROLE_FUNCIONARIO`   | Comercial      |
| `tecnico@bpm.com`          | `func123`  | `ROLE_FUNCIONARIO`   | Técnico        |
| `administracion@bpm.com`   | `func123`  | `ROLE_FUNCIONARIO`   | Administración |

---

## 1. `POST /api/v1/auth/login`

Autenticación de usuario. Endpoint **público** — no requiere JWT.

### Headers Requeridos

| Header         | Valor                |
|----------------|----------------------|
| `Content-Type` | `application/json`   |

### Request Body

```json
{
  "email": "medicion@bpm.com",
  "password": "func123"
}
```

| Campo      | Tipo     | Validación            | Requerido |
|------------|----------|-----------------------|-----------|
| `email`    | `string` | `@Email`, `@NotBlank` | ✅        |
| `password` | `string` | `@NotBlank`           | ✅        |

> ⚠️ **El campo se llama `email`, NO `username`.** El backend autentica por email.

### Response `200 OK`

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9.eyJyb2xlIjoiUk9MRV9GVU5DSU9OQVJJT...",
  "email": "medicion@bpm.com",
  "role": "ROLE_FUNCIONARIO",
  "fullName": "Funcionario Medición"
}
```

| Campo      | Tipo     | Descripción |
|------------|----------|-------------|
| `token`    | `string` | JWT firmado con HS256. Expira en 24h (86400000ms). |
| `email`    | `string` | Email del usuario autenticado. |
| `role`     | `string` | `"ROLE_ADMIN"` o `"ROLE_FUNCIONARIO"`. |
| `fullName` | `string` | Nombre completo del usuario. |

> **Nota:** El JWT contiene claims embebidos: `role`, `fullName`, `departmentName`. El campo `departmentName` solo está presente para funcionarios (no para admins). Los clientes **no necesitan** extraer estos claims; el backend los lee internamente para autorización.

### Response `400 Bad Request` — Validación fallida

```json
{
  "type": "/errors/validation",
  "title": "Bad Request",
  "status": 400,
  "detail": "Validación fallida",
  "instance": "/api/v1/auth/login",
  "timestamp": "2026-04-12T18:30:00Z",
  "fields": {
    "email": "must not be blank",
    "password": "must not be blank"
  }
}
```

### Response `401 Unauthorized` — Credenciales inválidas

```json
{
  "type": "/errors/unauthorized",
  "title": "Unauthorized",
  "status": 401,
  "detail": "Credenciales inválidas o token expirado.",
  "instance": "/api/v1/auth/login",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

### Ejemplo cURL

```bash
# Login como funcionario de Medición
curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"medicion@bpm.com","password":"func123"}'

# Login como administrador
curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@bpm.com","password":"admin123"}'
```

### Ejemplo Postman

1. **Method:** `POST`
2. **URL:** `http://localhost:8080/api/v1/auth/login`
3. **Headers:**
   - `Content-Type: application/json`
4. **Body → raw → JSON:**

   ```json
   {
     "email": "medicion@bpm.com",
     "password": "func123"
   }
   ```

5. **Test script** (guardar token automáticamente):

   ```javascript
   if (pm.response.code === 200) {
     const json = pm.response.json();
     pm.environment.set("JWT_TOKEN", json.token);
   }
   ```

---

## 2. `GET /api/v1/tasks/available`

Obtiene las tareas disponibles (estado `AVAILABLE`) para el departamento del funcionario autenticado. Este es el **Tablero Pull** descrito en `ARCHITECTURE.md §2.3`.

El backend filtra por `departmentName` extraído del JWT — **el cliente NO envía `departmentName` ni `departmentId`**. Si el cliente lo envía, será ignorado.

### Headers Requeridos

| Header          | Valor                    |
|-----------------|--------------------------|
| `Authorization` | `Bearer <JWT>`           |

### Request Body

**Ninguno.** Este endpoint es `GET` sin body.

### Response `200 OK` — Tareas disponibles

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
  },
  {
    "instanceId": "6630a1f2e4b0c8a1d2e3f4a6",
    "taskId": "a1b2c3d4-5678-9012-3456-789012345678",
    "nodeId": "c6d8e9f0-2345-6789-abcd-ef0123456789",
    "departmentName": "Medición",
    "clientName": "María García",
    "policyName": "Instalar Medidor",
    "status": "AVAILABLE",
    "availableAt": "2026-04-12T15:00:00Z"
  }
]
```

| Campo            | Tipo          | Descripción |
|------------------|---------------|-------------|
| `instanceId`     | `string`      | ID de la `ProcessInstance` (ObjectId de MongoDB). |
| `taskId`         | `string`      | UUID del `TaskRecord` embebido. **Este es el ID que se usa en `/claim`.** |
| `nodeId`         | `string`      | UUID del nodo del grafo de la política. |
| `departmentName` | `string`      | Departamento responsable (copiado del Swimlane padre). |
| `clientName`     | `string`      | Nombre del cliente que inició el trámite. |
| `policyName`     | `string`      | Nombre de la política de origen. |
| `status`         | `string`      | Siempre `"AVAILABLE"` en este endpoint. |
| `availableAt`    | `string|null` | ISO 8601 UTC — cuándo la tarea pasó a AVAILABLE. `null` si no registrado. |

### Response `200 OK` — Sin tareas disponibles

```json
[]
```

> El endpoint retorna `200` con un array vacío, **nunca `404`**.

### Response `401 Unauthorized` — JWT ausente o inválido

Spring Security retorna directamente:

```json
{
  "type": "/errors/unauthorized",
  "title": "Unauthorized",
  "status": 401,
  "detail": "Credenciales inválidas o token expirado.",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

### Response `403 Forbidden` — Rol insuficiente

```json
{
  "type": "/errors/forbidden",
  "title": "Forbidden",
  "status": 403,
  "detail": "Access Denied",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

### Ejemplo cURL

```bash
# Paso 1: obtener token
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"medicion@bpm.com","password":"func123"}' | jq -r '.token')

# Paso 2: consultar tareas disponibles
curl -s -X GET http://localhost:8080/api/v1/tasks/available \
  -H "Authorization: Bearer $TOKEN"
```

### Ejemplo Postman

1. **Method:** `GET`
2. **URL:** `http://localhost:8080/api/v1/tasks/available`
3. **Headers:**
   - `Authorization: Bearer {{JWT_TOKEN}}` *(variable de entorno configurada en login)*
4. **Body:** ninguno
5. **Expected:** Array JSON de objetos `AvailableTaskResponse`

---

## 3. `POST /api/v1/tasks/{taskId}/claim`

Auto-asignación atómica de una tarea al funcionario autenticado. Usa `findAndModify` de MongoDB — **garantiza que no hay condición de carrera** si dos funcionarios reclaman la misma tarea simultáneamente.

### Path Parameters

| Parámetro | Tipo     | Descripción |
|-----------|----------|-------------|
| `taskId`  | `string` | UUID del `TaskRecord` a reclamar (el campo `taskId` del endpoint `/available`). |

### Headers Requeridos

| Header          | Valor                    |
|-----------------|--------------------------|
| `Authorization` | `Bearer <JWT>`           |

### Request Body

**Ninguno.** El servidor identifica al funcionario y su departamento desde el JWT. Cualquier body enviado será ignorado.

### Response `200 OK` — Tarea reclamada exitosamente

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

| Campo            | Tipo     | Descripción |
|------------------|----------|-------------|
| `instanceId`     | `string` | ID de la `ProcessInstance` modificada. |
| `taskId`         | `string` | UUID del `TaskRecord` reclamado. |
| `assigneeId`     | `string` | Email del funcionario que reclamó la tarea. |
| `departmentName` | `string` | Departamento de la tarea. |
| `status`         | `string` | Siempre `"IN_PROGRESS"` tras un claim exitoso. |
| `message`        | `string` | Mensaje de confirmación legible. |

> ⚠️ **El status tras el claim es `"IN_PROGRESS"`, NO `"CLAIMED"`.** El enum `TaskStatus` del backend es: `PENDING → AVAILABLE → IN_PROGRESS → COMPLETED | SKIPPED`.

### Response `404 Not Found` — Tarea no existe

```json
{
  "type": "/errors/task-not-found",
  "title": "Not Found",
  "status": 404,
  "detail": "Tarea no encontrada con id: d290f1ee-6c54-4b01-90e6-d701748f0851",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

### Response `409 Conflict` — Tarea ya reclamada (condición de carrera)

```json
{
  "type": "/errors/task-already-claimed",
  "title": "Conflict",
  "status": 409,
  "detail": "La tarea 'd290f1ee-6c54-4b01-90e6-d701748f0851' ya fue reclamada o no está disponible.",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

> **Cuándo ocurre esto:**  
>
> - Otro funcionario reclamó la tarea milisegundos antes (condición de carrera resuelta por `findAndModify`).  
> - La tarea no está en estado `AVAILABLE` (ya en `IN_PROGRESS`, `COMPLETED`, etc.).  
> - El `departmentName` del JWT del funcionario no coincide con el de la tarea.

### Response `401 Unauthorized` — JWT ausente o inválido

```json
{
  "type": "/errors/unauthorized",
  "title": "Unauthorized",
  "status": 401,
  "detail": "Credenciales inválidas o token expirado.",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

### Ejemplo cURL

```bash
# Paso 1: obtener token de funcionario
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"medicion@bpm.com","password":"func123"}' | jq -r '.token')

# Paso 2: ver tareas disponibles y copiar un taskId
curl -s -X GET http://localhost:8080/api/v1/tasks/available \
  -H "Authorization: Bearer $TOKEN"

# Paso 3: reclamar la tarea (reemplazar TASK_ID con un taskId del paso 2)
curl -s -X POST http://localhost:8080/api/v1/tasks/TASK_ID/claim \
  -H "Authorization: Bearer $TOKEN"

# Paso 4: intentar reclamar la misma tarea de nuevo → debe dar 409 Conflict
curl -s -X POST http://localhost:8080/api/v1/tasks/TASK_ID/claim \
  -H "Authorization: Bearer $TOKEN"
```

### Ejemplo Postman

1. **Method:** `POST`
2. **URL:** `http://localhost:8080/api/v1/tasks/{{TASK_ID}}/claim`
3. **Headers:**
   - `Authorization: Bearer {{JWT_TOKEN}}`
4. **Body:** ninguno
5. **Variables de entorno requeridas:**
   - `JWT_TOKEN` → obtenido del endpoint de login
   - `TASK_ID` → obtenido del endpoint `/available`
6. **Test script** para validar atomicidad:

   ```javascript
   if (pm.response.code === 200) {
     const json = pm.response.json();
     pm.expect(json.status).to.eql("IN_PROGRESS");
     pm.expect(json.assigneeId).to.not.be.null;
   }
   ```

---

## Flujo Completo de Prueba (E2E)

```
┌──────────────────────────────────────────────────────────────────┐
│ 1. POST /api/v1/auth/login                                      │
│    Body: {"email":"medicion@bpm.com","password":"func123"}        │
│    → Guardar "token" del response                                │
├──────────────────────────────────────────────────────────────────┤
│ 2. GET /api/v1/tasks/available                                   │
│    Header: Authorization: Bearer <token>                         │
│    → Array de tareas AVAILABLE para dept "Medición"              │
│    → Copiar "taskId" de la primera tarea                         │
├──────────────────────────────────────────────────────────────────┤
│ 3. POST /api/v1/tasks/{taskId}/claim                             │
│    Header: Authorization: Bearer <token>                         │
│    → 200: {"status":"IN_PROGRESS","assigneeId":"medicion@bpm.com"}│
├──────────────────────────────────────────────────────────────────┤
│ 4. POST /api/v1/tasks/{taskId}/claim  (mismo taskId)             │
│    Header: Authorization: Bearer <token>                         │
│    → 409: {"type":"/errors/task-already-claimed",...}             │
├──────────────────────────────────────────────────────────────────┤
│ 5. GET /api/v1/tasks/available  (verificar)                      │
│    → La tarea reclamada ya NO aparece en la lista                │
└──────────────────────────────────────────────────────────────────┘
```

---

## Mapeo de Códigos HTTP

| Código | Significado en este API | Tipo ProblemDetail |
|--------|------------------------|--------------------|
| `200`  | Operación exitosa | — |
| `400`  | Validación fallida / request malformado | `/errors/validation`, `/errors/bad-request` |
| `401`  | JWT ausente, inválido o expirado | `/errors/unauthorized` |
| `403`  | Rol insuficiente para el endpoint | `/errors/forbidden` |
| `404`  | Tarea no encontrada | `/errors/task-not-found` |
| `409`  | Tarea ya reclamada (condición de carrera) | `/errors/task-already-claimed` |

---

## Diferencias Críticas vs. Versión Anterior del Contrato

| Aspecto | ❌ Versión anterior (INCORRECTA) | ✅ Versión actual (CORRECTA) |
|---------|----------------------------------|------------------------------|
| Login field | `username` | `email` |
| Login response | Objeto anidado `user{}` con `tokenType`, `expiresIn` | Plano: `{token, email, role, fullName}` |
| Error format | `{timestamp, status, error, message, path}` | RFC 9457 ProblemDetail: `{type, title, status, detail}` |
| Task status tras claim | `"CLAIMED"` | `"IN_PROGRESS"` |
| Claim response | `{claimedBy:{id, username, departmentId}}` | `{instanceId, taskId, assigneeId, departmentName, status, message}` |
| Available tasks fields | `title`, `description`, `dueDate`, `priority`, `candidateDepartments` | `instanceId`, `taskId`, `nodeId`, `departmentName`, `clientName`, `policyName`, `status`, `availableAt` |
| Claim error 409 | No existía (usaba 400) | `409 Conflict` con `/errors/task-already-claimed` |
| Department identifier | `departmentId` (UUID) | `departmentName` (String, ej: `"Medición"`) |
