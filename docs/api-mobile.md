# Contrato API: Clientes y Mobile (bpm-mobile-flutter ↔ bpm-backend)

Este documento especifica el contrato de la API para la aplicación móvil en Flutter.

---

## 1. Autenticación y Registro

### `POST /api/v1/auth/register`

**Propósito:** Auto-registro exclusivo para nuevos ciudadanos/clientes.

- **Seguridad:** Pública (No requiere JWT).
- **Request Body:**

  ```json
  {
    "fullName": "Juan Pérez",
    "email": "juan@example.com",
    "password": "Password123!"
  }
  ```

- **Response (201 Created):**

  ```json
  {
    "message": "Cuenta creada exitosamente.",
    "email": "juan@example.com",
    "fullName": "Juan Pérez",
    "role": "ROLE_CLIENTE"
  }
  ```

### `POST /api/v1/auth/login`

**Propósito:** Iniciar sesión y obtener JWT y Refresh Token.

- **Seguridad:** Pública.
- **Request Body:**

  ```json
  {
    "email": "juan@example.com",
    "password": "Password123!"
  }
  ```

- **Response (200 OK):**

  ```json
  {
    "token": "eyJhbG...",
    "refreshToken": "uuid-v4",
    "email": "juan@example.com",
    "roles": ["ROLE_CLIENTE"],
    "fullName": "Juan Pérez"
  }
  ```

---

## 2. Trámites y Seguimiento

### `POST /api/v1/processes`

**Propósito:** Iniciar un nuevo trámite desde la app móvil.

- **Seguridad:** JWT (`ROLE_CLIENTE` o `ROLE_FUNCIONARIO`).
- **Request Body:**

  ```json
  {
    "policyId": "uuid-politica",
    "clientData": {
      "name": "Juan Pérez",
      "phone": "555-1234"
    }
  }
  ```

- **Response (201 Created):** Retorna el ID del nuevo trámite (`ProcessInstance`).

### `GET /api/v1/processes/{id}/status`

**Propósito:** Seguimiento de estado de un trámite por el cliente.

- **Seguridad:** JWT (`ROLE_CLIENTE`, debe ser el propietario del trámite).
- **Response (200 OK):**

  ```json
  {
    "processInstanceId": "ObjectId",
    "policyName": "Instalación de Medidor",
    "status": "ACTIVE",
    "startDate": "2026-06-08T10:00:00Z",
    "activeNodes": ["uuid-nodo-actual"],
    "history": [
      {
        "nodeName": "Recepción",
        "status": "COMPLETED",
        "completedAt": "2026-06-08T10:30:00Z"
      }
    ]
  }
  ```

---

## 3. Gestión de Tareas (Para Funcionarios en Campo)

### `GET /api/v1/tasks/assigned`

**Propósito:** Obtener tareas asignadas al funcionario autenticado.

- **Seguridad:** JWT (`ROLE_FUNCIONARIO`).
- **Response (200 OK):** Lista de tareas `PENDING` o `IN_PROGRESS`.

### `POST /api/v1/tasks/{taskId}/complete`

**Propósito:** Completar una tarea y subir formulario/audio.

- **Seguridad:** JWT (`ROLE_FUNCIONARIO`).
- **Request Body:**

  ```json
  {
    "formData": {
      "observaciones": "Visita completada satisfactoriamente",
      "lectura": 1500
    }
  }
  ```

- **Response (200 OK):** Confirma la transición del nodo en el motor de workflow.

---

## 4. Gestión Documental

### `POST /api/v1/documents/upload`

**Propósito:** Subir documento respaldatorio desde el dispositivo móvil (foto, PDF) y adjuntarlo al trámite.

- **Seguridad:** JWT (`ROLE_FUNCIONARIO`).
- **Request (Multipart):** `file`, `processInstanceId`, `nodeId`.
- **Response (201 Created):** Retorna la metadata del documento guardado.
