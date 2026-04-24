# API-CONTRACT-MOBILE

Version: 2026-04-23 (Fase 3)
Base URL: http://localhost:8080/api/v1/mobile
Tipado cliente: estricto (Freezed + JsonSerializable)

Este contrato define la integracion de Flutter con el motor BPM para render dinamico de tareas y envio de resultados.

## 1) Protocolo general

1. Auth

- Header obligatorio: Authorization: Bearer <JWT>
- Rol esperado de ejecucion: ROLE_FUNCIONARIO

1. Regla de versionado funcional

- El cliente no debe cachear schema indefinidamente.
- El server puede rechazar submit si la version activa de politica difiere del schema local.

## 2) Endpoints clave para Flutter

### GET /tasks/{id}/render

Uso:

- Obtener definicion dinamica de tarea para construir DynamicFormWidget.

Response 200 (ejemplo):

```json
{
  "taskId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
  "actionType": "FORM",
  "schema": [
    {
      "fieldName": "numeroSolicitud",
      "description": "Numero unico del tramite",
      "fieldType": "TEXT",
      "required": true,
      "options": []
    }
  ],
  "instructions": "Complete la informacion obligatoria antes de enviar"
}
```

Notas:

- `actionType` define renderer mobile (`FORM`, `UPLOAD_DOCUMENT`, `REGISTER_DATA`, `APPROVAL`, `NOTIFICATION`).
- `schema` se usa para inflar DynamicFormWidget.

### POST /tasks/{id}/submit

Uso:

- Enviar datos capturados y adjuntos de evidencia.

Request body (ejemplo):

```json
{
  "data": {
    "field_id": "value"
  },
  "files": [
    "base64_or_multipart"
  ]
}
```

Response 200 (ejemplo):

```json
{
  "taskId": "d290f1ee-6c54-4b01-90e6-d701748f0851",
  "status": "COMPLETED",
  "message": "Tarea completada"
}
```

## 3) Codigos de estado especificos

1. 409 Conflict

- Tarea ya procesada o reclamada por otro actor (escenario de latencia).

1. 422 Unprocessable Entity

- El payload enviado no coincide con el `formSchema` activo de la politica.

1. 503 Service Unavailable

- Motor de estados recalculando flujo o dependencia temporalmente no disponible.
- Recomendacion cliente: reintento exponencial con backoff.

## 4) Reglas de seguridad y consistencia

1. El cliente solo envia `data` y `files`.
2. Cualquier intento de inyectar/modificar schema desde mobile debe ser ignorado y/o rechazado.
3. El backend valida que el submit respete el schema activo y la asignacion de tarea.

## 5) Recomendacion Freezed (Flutter)

Modelos sugeridos:

1. `TaskRenderResponse`
2. `DynamicFieldSchema`
3. `TaskSubmitRequest`
4. `ApiProblemDetail`

Para resiliencia:

1. Mapear `422` y `409` a estados de UI recuperables.
2. En `503`, habilitar cola local temporal y retry exponencial.
