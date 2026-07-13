# API Web (Angular REST)

## Authentication (`/api/v1/auth`)

### `POST /login`

- **Roles:** `permitAll()`
- **Request:**

  ```typescript
  { email: string; password: string; }
  ```

- **Response:**

  ```typescript
  { token: string; refreshToken: string; email: string; roles: string[]; fullName: string; }
  ```

### `POST /register`

- **Roles:** `permitAll()`
- **Request:**

  ```typescript
  { email: string; password: string; fullName: string; }
  ```

- **Response:** `{ message: string; email: string; fullName: string; role: string; }`

### `POST /refresh`

- **Request:** `{ refreshToken: string; }`
- **Response:** `{ token: string; refreshToken: string; }`

### `POST /logout`

- **Request:** `{ refreshToken: string; }`

---

## Users (`/api/v1/users`)

### `GET /`

- **Roles:** `hasRole('ADMIN')`
- **Response:** `UserDTO[]`

### `GET /active`

- **Roles:** `hasRole('ADMIN')`
- **Response:** `UserDTO[]`

### `POST /`

- **Roles:** `hasRole('ADMIN')`
- **Roles:** `hasRole('ADMIN')`
- **Request:** `UserCreateDTO`

  ```typescript
  { email: string; password: string; firstName: string; lastName: string; phone: string; role: string; department: { deptId: string, name: string } }
  ```

- **Response:** `UserDTO`

  ```typescript
  { id: string; email: string; firstName: string; lastName: string; phone: string; role: string; department: { deptId: string, name: string }, isActive: boolean }
  ```

### `PATCH /{id}/deactivate`

- **Roles:** `hasRole('ADMIN')`
- **Request:** `{ reason: string; }`

---

## Departments (`/api/v1/departments`)

### `GET /`

- **Roles:** `hasRole('ADMIN')`
- **Response:** `Department[]`

### `POST /`

- **Roles:** `hasRole('ADMIN')`
- **Request:**

  ```typescript
  { name: string; description: string; colorCode: string; }
  ```

- **Response:** `DepartmentResponse`

  ```typescript
  { id: string; name: string; description: string; color_code: string; funcionarios_asignados: { id: string; nombre: string; apellido: string; correo: string }[] }
  ```

### `PATCH /api/v1/users/{userId}/departments?departmentId={deptId}`

- **Roles:** `hasRole('ADMIN')`
- **Response:** `SystemUser`

---

## Customers (`/api/v1/customers`)

### `GET /`

- **Roles:** `hasRole('ADMIN')`
- **Response:** `ClientResponse[]`

  ```typescript
  {
    id: string;
    firstName: string;
    lastName: string;
    email: string;
    phone: string;
    isActive: boolean;
    tramites: { processId: string; policyName: string; status: string; expectedEndDate: string; assignedOfficialName: string }[];
  }
  ```

### `GET /{id}/processes`

- **Roles:** `hasRole('ADMIN')`
- **Response:** `ClientProcessResponse[]`

---

## Policies (`/api/v1/policies`)

### `GET /`

- **Roles:** `hasAnyRole('ADMIN')`
- **Response:** `PolicySummaryResponse[]`

### `GET /shared`

- **Roles:** `hasRole('ADMIN')`
- **Response:** `PolicySummaryResponse[]`

### `GET /me`

- **Roles:** `hasRole('ADMIN')`
- **Response:** `PolicySummaryResponse[]`

### `POST /`

- **Roles:** `hasRole('ADMIN')`
- **Request:** `{ name: string; description: string; }`
- **Response:** `PolicySummaryResponse`

### `GET /{id}`

- **Roles:** `hasAnyRole('ADMIN', 'FUNCIONARIO')`
- **Response:** `PolicyDetailResponse`

### `POST /{id}/publish`

- **Roles:** `hasRole('ADMIN')`
- **Request:** `{ versionNotes: string; }`
- **Response:** `PolicyPublishResponse`

### `POST /{id}/clone`

- **Roles:** `hasRole('ADMIN')`
- **Response:** `PolicySummaryResponse` (Crea una nueva versión en DRAFT)

### `PUT /{id}/collaborators`

- **Roles:** `hasRole('ADMIN')`
- **Request:** `{ userId: string; }`
- **Response:** `PolicyDetailResponse`

### `PATCH /{id}/nodes/{nodeId}/form`

- **Roles:** `hasRole('ADMIN')`
- **Request:** `FormFieldSchema[]`
- **Response:** `Policy`

---

## Workflow / Tasks (`/api/v1/tasks`)

### `GET /available`

- **Roles:** `hasAnyRole('FUNCIONARIO', 'ADMIN')`
- **Response:** `TaskSummaryResponse[]`

### `POST /{taskId}/claim`

- **Roles:** `hasAnyRole('FUNCIONARIO', 'ADMIN')`
- **Response:** `ClaimTaskResponse`

### `POST /{taskId}/unclaim`

- **Roles:** `hasAnyRole('FUNCIONARIO', 'ADMIN')`
- **Response:** `UnclaimTaskResponse`

### `PATCH /{taskId}/complete`

- **Roles:** `hasAnyRole('FUNCIONARIO', 'ADMIN')`
- **Request:** `{ formData: Record<string, any> }`
- **Response:** `CompleteTaskResponse`

### `POST /bulk-reassign`

- **Roles:** `hasRole('ADMIN')`
- **Request:** `{ fromUserId: string; toUserId: string; }`
- **Response:** `{ reassignCount: number; ... }`

---

## Processes (`/api/v1/processes`)

### `POST /`

- **Roles:** `hasAnyRole('ADMIN', 'FUNCIONARIO', 'CLIENTE')`
- **Request:**

  ```typescript
  { policyId: string; clientName?: string; clientId?: string; clientData: Record<string, any>; }
  ```

- **Response:** `ProcessInstance`

### `GET /{id}/status`

- **Roles:** `hasAnyRole('ADMIN', 'FUNCIONARIO', 'CLIENTE')`
- **Response:** `ProcessStatusResponse`

---

## Analytics & Reports

### `GET /api/v1/analytics/kpis`

- **Roles:** `hasRole('ADMIN')`
- **Response:** `{ totalProcesses: number; ... }`

### `POST /api/v1/reports/execute`

- **Roles:** `hasRole('ADMIN')`
- **Request:**

  ```typescript
  { collection: string; pipeline: any[]; naturalLanguageQuery: string; }
  ```

- **Response:** `any[]` (Resultado de la aggregation en MongoDB)

---

## AI Proxy (`/api/v1/ai`)

### `POST /diagram/command`

- **Roles:** `hasRole('ADMIN')`
- **Request:** `{ prompt: string; policyId: string; }`
- **Response:** `{ explanation: string; commands: any[] }`
