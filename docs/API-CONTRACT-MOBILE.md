# API-CONTRACT-MOBILE (Phase 5.8 Optimized)

> [!IMPORTANT]
> **Directiva de Rendimiento (ANR Prevention):** 
> Todas las respuestas de API con payloads complejos (ej: `AvailableTaskResponse` con `formSchema`) **DEBEN** ser deserializadas usando `compute()` o Isolates secundarios para evitar el bloqueo del hilo principal (Signal 3).

Version: 2026-04-26 (Fase 5.8 - Isolate/compute)
Base URL: `<API_BASE_URL>/api/v1`
Tipado cliente: estricto (Freezed + JsonSerializable)

Este contrato define la integracion de Flutter con el backend BPM para el flujo operativo del funcionario.

Alcance de esta fase:

- Incluye tablero pull, claim atomico, confirmacion y complete.
- Incluye soporte WebSocket STOMP para actualizacion en vivo.
- OCR no es prioridad y no se incluye en este contrato.

## 1) Protocolo general

### 1.1 Regla obligatoria de entorno (.env)

- Prohibido hardcodear hosts (`localhost`, `127.0.0.1`, túneles o IPs) en código fuente.
- `DioClient` debe leer exclusivamente `API_BASE_URL` desde `.env`.
- `StompClient` debe leer exclusivamente `WS_BASE_URL` desde `.env`.
- `WS_BASE_URL` debe iniciar con `ws://` o `wss://` y no debe concatenar protocolos duplicados.

Formato requerido:

- `API_BASE_URL=http://10.0.2.2:8080` (sin `/` final)
- `WS_BASE_URL=ws://10.0.2.2:8080/ws` (incluye path `/ws`)

Fallbacks operativos del cliente Flutter (si `.env` no existe):

- `API_BASE_URL=http://10.0.2.2:8080`
- `WS_BASE_URL=ws://10.0.2.2:8080/ws`

1. Auth

- Header obligatorio: Authorization: Bearer <JWT>
- Rol esperado de ejecucion: ROLE_FUNCIONARIO (ROLE_ADMIN tambien puede consumir en pruebas operativas)

1. Regla de identidad de departamento

- El cliente mobile no envia `departmentName` en requests.
- El backend extrae `departmentId` desde el JWT.

## 2) Endpoints disponibles hoy (backend implementado)

### GET /tasks/available, /tasks/assigned, /tasks/completed

Uso:

- Carga de los listados del tablero Kanban segmentado. Devuelve un **DTO ligero (TaskSummaryResponse)** sin el `formSchema`.

Response 200 (ejemplo):

```json
[
  {
    "instanceId": "6651f2ee-6c54-4b01-90e6-d701748f1111",
    "taskId": "6651f2ee-6c54-4b01-90e6-d701748f2222",
    "policyName": "Alta de servicio",
    "actionDescription": "Aprobar solicitud",
    "status": "AVAILABLE",
    "deadline": "2026-04-25T17:10:00Z",
    "overdue": false,
    "departmentId": "dept-comercial"
  }
]
```

Precisión temporal:

- Los deadlines se muestran y calculan con precisión de minutos (`HH:mm`).
- El tiempo restante en UI debe usar diferencia exacta en minutos.

### GET /tasks/{taskId}

Uso:

- Obtener el detalle completo de la tarea bajo demanda (On-Demand Loading), incluyendo el esquema dinámico (`formSchema`) necesario para trabajar en ella. Devuelve un **DTO pesado (TaskDetailResponse)**.

Response 200 (ejemplo):

```json
{
  "instanceId": "6651f2ee-6c54-4b01-90e6-d701748f1111",
  "taskId": "6651f2ee-6c54-4b01-90e6-d701748f2222",
  "taskName": "Aprobar solicitud",
  "nodeId": "node-15",
  "departmentId": "dept-comercial",
  "clientName": "Juan Perez",
  "policyName": "Alta de servicio",
  "status": "AVAILABLE",
  "availableAt": "2026-04-25T15:10:00Z",
  "assignedAt": null,
  "deadline": "2026-04-25T17:10:00Z",
  "blockedUserIds": ["funcionario1@bpm.com"],
  "overdue": false,
  "actionType": "FORM",
  "formSchema": [
    {
      "fieldName": "motivo_rechazo",
      "description": "Motivo del rechazo",
      "fieldType": "TEXT",
      "required": true,
      "options": []
    }
  ]
}
```

Estados relevantes de tarea para mobile:

- `AVAILABLE`
- `IN_PROGRESS`
- `OVERDUE`
- `COMPLETED`

### POST /tasks/{taskId}/claim

Uso:

- Auto-asignacion atomica de una tarea available.

Response 200 (ejemplo):

```json
{
  "instanceId": "6651f2ee-6c54-4b01-90e6-d701748f1111",
  "taskId": "6651f2ee-6c54-4b01-90e6-d701748f2222",
  "assigneeId": "funcionario@bpm.com",
  "departmentId": "dept-comercial",
  "status": "IN_PROGRESS",
  "message": "Tarea reclamada correctamente"
}
```

### PATCH /tasks/{taskId}/complete

Uso:

- Completar tarea en progreso enviando formData.

Request body:

```json
{
  "formData": {
    "fieldA": "value",
    "fieldB": true
  }
}
```

Response 200 (ejemplo):

```json
{
  "instanceId": "6651f2ee-6c54-4b01-90e6-d701748f1111",
  "taskId": "6651f2ee-6c54-4b01-90e6-d701748f2222",
  "taskStatus": "COMPLETED",
  "instanceStatus": "ACTIVE",
  "message": "Tarea completada"
}
```

## 3) WebSocket STOMP para tablero pull

1. Handshake:

- Endpoint: /ws
- JWT en header Authorization durante CONNECT.

1. Suscripcion de tickets:

- Destino: /topic/tickets/{departmentId}
- Regla: funcionario solo puede suscribirse a su propio `departmentId`.

1. Evento de nueva disponibilidad:

```json
{
  "taskId": "6651f2ee-6c54-4b01-90e6-d701748f2222",
  "nodeId": "node-15",
  "departmentId": "dept-comercial",
  "availableAt": "2026-04-25T15:10:00Z"
}
```

## 4) Renderizado Polimórfico (UI) y Compleción (Fase 5.8)

> [!IMPORTANT]
> **Directiva de Rendimiento (ANR Prevention):** 
> Todas las respuestas de API con payloads complejos (ej: `AvailableTaskResponse` con `formSchema`) **DEBEN** ser deserializadas usando `compute()` o Isolates secundarios para evitar el bloqueo del hilo principal (Signal 3).

El cliente Flutter debe utilizar el campo `actionType` del DTO de tarea para renderizar diferentes interfaces y enviar el payload correspondiente al completar:
- `FORM`: Mostrar el formulario dinámico configurado en `formSchema`. Payload de completitud: el diccionario con las claves siendo el `fieldName` y los valores lo ingresado por el usuario.
- `UPLOAD_DOCUMENT`: Mostrar selector de archivos y permitir la carga. Payload: enviar un JSON con los URLs de los archivos subidos.
- `REGISTER_DATA`: Mostrar campos preestablecidos de registro en el backend. Payload: JSON con los datos del registro principal (ej. `codigoPredio`).
- `APPROVAL`: Renderizar botones de "Aprobar/Rechazar". Payload: `{ "approved": true/false, "comment": "..." }`.
- `NOTIFICATION`: Puede auto-completarse o requerir un tap. Payload: `{ "sent": true }`.

El envío de cualquier resultado usará el endpoint `PATCH /tasks/{taskId}/complete`. Todas las claves van dentro de `formData`.

## 5) Codigos de estado esperados en mobile

1. 400 Bad Request

- Payload invalido (por ejemplo formData nulo).

1. 401 Unauthorized

- Token ausente, invalido o expirado.

1. 403 Forbidden

- Rol sin permisos para la operacion.

1. 404 Not Found

- Tarea inexistente.

1. 409 Conflict

- Tarea ya reclamada o no esta en estado esperado.

1. 422 Unprocessable Entity

- Reservado para validacion semantica contra schema activo cuando se implemente render/validacion completa.

## 6) Reglas de seguridad y consistencia

1. El cliente no puede enviar departmentName como fuente de verdad.
2. Cualquier intento de inyectar schema desde mobile debe ignorarse/rechazarse.
3. El backend debe validar estado de tarea antes de claim/complete.
4. Si el usuario está en `blockedUserIds`, la tarea no debe mostrarse en el tablero pull.
5. Si `status == OVERDUE` o `now() > deadline`, la UI debe bloquear claim/complete.

## 7) Modelos sugeridos para Flutter

1. AvailableTaskDto
2. ClaimTaskResponseDto
3. CompleteTaskRequestDto
4. CompleteTaskResponseDto
5. ApiProblemDetail

Resiliencia recomendada:

1. Mapear 409 a rollback local sin crash.
2. Reconexion STOMP con re-suscripcion automatica al canal de departamento.
