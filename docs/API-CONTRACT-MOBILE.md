# API Contract Mobile (Flutter)

Version: 2026-04-12
Base URL REST: http://localhost:8080
WebSocket endpoint: ws://localhost:8080/ws

Este documento resume los endpoints para la app mobile de funcionarios.

## 1) Autenticacion

### POST /api/v1/auth/login

Uso: obtener JWT del funcionario para consumir tareas.

Request:

```json
{
  "email": "medicion@bpm.com",
  "password": "func123"
}
```

Response 200:

```json
{
  "token": "<jwt>",
  "email": "medicion@bpm.com",
  "role": "ROLE_FUNCIONARIO",
  "fullName": "Funcionario Medicion"
}
```

## 2) Tablero Pull de tareas disponibles

### GET /api/v1/tasks/available

Auth: Bearer JWT (ROLE_FUNCIONARIO o ROLE_ADMIN)
Uso: listar tareas AVAILABLE del departamento del usuario autenticado.

Headers:

- Authorization: Bearer <JWT>

Response 200:

```json
[
  {
    "instanceId": "6630a1f2e4b0c8a1d2e3f4a5",
    "taskId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
    "nodeId": "b5c7d8e9-1234-5678-9abc-def012345678",
    "departmentName": "Medicion",
    "clientName": "Juan Perez",
    "policyName": "Instalar Medidor",
    "status": "AVAILABLE",
    "availableAt": "2026-04-12T14:30:00Z"
  }
]
```

Sin resultados:

```json
[]
```

## 3) Reclamar tarea

### POST /api/v1/tasks/{taskId}/claim

Auth: Bearer JWT (ROLE_FUNCIONARIO o ROLE_ADMIN)
Uso: autoasignar una tarea AVAILABLE de su departamento.

Headers:

- Authorization: Bearer <JWT>

Response 200:

```json
{
  "instanceId": "6630a1f2e4b0c8a1d2e3f4a5",
  "taskId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
  "assigneeId": "medicion@bpm.com",
  "departmentName": "Medicion",
  "status": "IN_PROGRESS",
  "message": "Tarea reclamada correctamente"
}
```

Response 409 (ejemplo):

- La tarea ya fue reclamada por otro funcionario.
- El departamento del usuario no coincide.

## 4) Completar tarea

### PATCH /api/v1/tasks/{taskId}/complete

Auth: Bearer JWT (ROLE_FUNCIONARIO o ROLE_ADMIN)
Uso: completar una tarea IN_PROGRESS enviando formData.

Request:

```json
{
  "formData": {
    "approved": true,
    "comment": "Aprobado en sitio"
  }
}
```

Response 200:

```json
{
  "instanceId": "6630a1f2e4b0c8a1d2e3f4a5",
  "taskId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
  "taskStatus": "COMPLETED",
  "instanceStatus": "ACTIVE",
  "message": "Tarea completada"
}
```

## 5) WebSocket STOMP para notificaciones por departamento

### Handshake

- Endpoint: /ws (SockJS habilitado)
- Header STOMP requerido en CONNECT:
  - Authorization: Bearer <JWT>

### Seguridad de contexto STOMP

- La autenticacion del CONNECT se propaga a los hilos boundChannel del broker.
- Sin Authorization en CONNECT, los controladores MessageMapping protegidos fallan por falta de Authentication.

### Suscripcion de notificaciones

- SUBSCRIBE /topic/tickets/{departmentName}
- Validacion: el claim departmentName del JWT debe coincidir con el canal.

Payload de notificacion (emitido por workflow):

```json
{
  "instanceId": "6630a1f2e4b0c8a1d2e3f4a5",
  "taskId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
  "departmentName": "Medicion",
  "clientName": "Juan Perez",
  "policyName": "Instalar Medidor",
  "availableAt": "2026-04-12T14:30:00Z"
}
```

## 6) CORS y emulador Flutter

Para pruebas web/multiplataforma se aceptan origenes dinamicos relevantes:

- http://localhost:\*
- http://127.0.0.1:\*
- http://10.0.2.2:\*

Nota Android emulador:

- 10.0.2.2 apunta al host local desde el emulador.
