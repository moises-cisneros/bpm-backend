# API Contract Web (Angular)

Version: 2026-04-26 (Fase 5.6 - SLA por minutos + Dashboard)
Base URL REST: [http://localhost:8080](http://localhost:8080)
WebSocket endpoint: [ws://localhost:8080/ws](ws://localhost:8080/ws) (SockJS)

Este documento define los contratos para el frontend web del Diseñador de Políticas, con foco en:

- persistencia segura del grafo BPMN;
- soporte de propiedades Fase 3 (acciones, decisiones condicional/ciclo, formularios dinámicos y swimlanes);
- ciclo de vida DRAFT -> PUBLISHED.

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

## 2) Politicas (REST)

Auth: Bearer JWT (ROLE_ADMIN)

### GET /api/v1/policies

Uso: listado general para panel/selector.

Query param opcional:

- status: DRAFT | PUBLISHED | COMPLETED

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

### GET /api/v1/policies/drafts

Uso: recuperar solo borradores editables (fuente para listado de edición).

Response 200: mismo formato de /api/v1/policies.

### GET /api/v1/policies/{id}

Uso: cargar política completa (independiente de su estado).

### GET /api/v1/policies/drafts/{id}

Uso: recuperar un borrador editable por id.

- Si la política no está en DRAFT, retorna conflicto de edición.

Request:

- Method: GET
- Path param: id (string)
- Headers requeridos:
  - Authorization: Bearer {token}
  - Accept: application/json
- Body: no aplica (request sin payload)

Errores comunes:

- 401 Unauthorized: token ausente, mal formado o expirado.
- 403 Forbidden: usuario autenticado sin permisos efectivos en capa de negocio.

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
      "departmentId": "dept-comercial",
      "parentId": null,
      "group": null,
      "size": "1200 280",
      "width": 1200,
      "height": 280,
      "label": "Carril Comercial",
      "description": "Swimlane principal",
      "formSchema": [],
      "prerequisites": null,
      "actionType": null,
      "conditions": null
    },
    {
      "id": "task-1",
      "type": "ACTION",
      "category": "ACTION",
      "departmentName": null,
      "departmentId": null,
      "parentId": "lane-1",
      "group": "lane-1",
      "size": "260 100",
      "width": 260,
      "height": 100,
      "label": "Solicitar documentos",
      "description": "Carga inicial",
      "formSchema": [],
      "prerequisites": null,
      "actionType": "UPLOAD_DOCUMENT",
      "conditions": null
    },
    {
      "id": "decision-1",
      "type": "DECISION",
      "category": "DECISION",
      "departmentName": null,
      "departmentId": null,
      "parentId": "lane-1",
      "group": "lane-1",
      "label": "Documentación completa?",
      "decisionType": "CONDITIONAL",
      "loopCount": null,
      "conditions": ["SI", "NO"]
    }
  ],
  "edges": [
    {
      "id": "edge-1",
      "sourceNodeId": "task-1",
      "targetNodeId": "decision-1",
      "condition": null
    }
  ]
}
```

### POST /api/v1/policies

Uso: crear política en DRAFT.

Request:

```json
{
  "name": "Nueva Politica",
  "description": "Descripcion opcional"
}
```

### PUT /api/v1/policies/{id}/metadata

Uso: actualizar metadatos de política DRAFT.

Headers requeridos:

- Authorization: Bearer {token}
- Content-Type: application/json

### DELETE /api/v1/policies/{id}

Uso: eliminar política en estado DRAFT.

### POST /api/v1/policies/{id}/publish

Uso: publicar política (DRAFT -> PUBLISHED) con validación de grafo + configuración SLA Fase 4.

Headers requeridos:

- Authorization: Bearer {token}
- Content-Type: application/json

Request body (obligatorio):

```json
{
  "expiresAt": "2026-04-30T23:59:00Z",
  "slaConfiguration": {
    "action-node-1": {
      "days": 0,
      "hours": 2,
      "minutes": 15
    },
    "action-node-2": {
      "days": 0,
      "hours": 1,
      "minutes": 30
    }
  }
}
```

Reglas:

- `expiresAt` siempre en UTC (ISO-8601).
- `slaConfiguration` usa `nodeId -> { days, hours, minutes }`.
- El backend consolida el SLA por nodo como: `(days * 1440) + (hours * 60) + minutes`.
- Todos los nodos `ACTION` deben tener SLA > 0.
- El backend valida que la ruta crítica no exceda la ventana `publishedAt -> expiresAt`.
- El backend valida que la ruta crítica no exceda la ventana `publishedAt -> expiresAt`.
- **NUEVO (Fase 5.8 - Reingeniería de Instanciación)**: Al publicar, el backend exige que los nodos `ACTION` tengan asociado correctamente su `departmentId` (heredado del swimlane), `actionType` y `formSchema`. El motor iterará sobre *TODOS* los nodos `ACTION` definidos y creará sus respectivos `TaskRecord` en estado pre-calculado (`AVAILABLE` para los iniciales, `PENDING` para el resto).
- **Validación Estricta**: Si un nodo `ACTION` carece de un `departmentId` válido (ej. está huérfano fuera de un swimlane), la transacción abortará lanzando una excepción de integridad y el 400 Bad Request impedirá la publicación.

Response 200:

```json
{
  "id": "policy-1",
  "status": "PUBLISHED",
  "message": "Politica publicada correctamente"
}
```

Errores esperados al publicar:

- 400 /errors/policy-graph-invalid: grafo inválido (ej: sin START o sin END).
- 409 /errors/policy-not-editable: la política ya fue publicada.

### GET /api/v1/tasks/admin/kpi

Uso: panel KPI de administración para tareas activas/no finalizadas.

Response 200 (ejemplo):

```json
[
  {
    "instanceId": "inst-1",
    "taskId": "task-1",
    "nodeId": "node-1",
    "departmentId": "dept-comercial",
    "assigneeId": "funcionario@bpm.com",
    "clientName": "Juan Perez",
    "policyName": "Alta de servicio",
    "status": "IN_PROGRESS",
    "assignedAt": "2026-04-25T18:00:00Z",
    "deadline": "2026-04-25T20:00:00Z",
    "overdue": true
  }
]
```

### POST /api/v1/tasks/{taskId}/reassign

Uso: penalizar/reasignar tarea vencida desde panel KPI.

Request:

```json
{
  "newDeadlineMinutes": 120
}
```

Response 200:

```json
{
  "instanceId": "inst-1",
  "taskId": "task-1",
  "status": "AVAILABLE",
  "message": "Tarea reasignada por admin@bpm.com y penalización aplicada al usuario previo."
}
```

Efectos de negocio:

- Revoca asignación actual.
- Agrega assignee previo a `blockedUserIds`.
- Regresa tarea a `AVAILABLE`.
- Recalcula `deadline` desde `now()` con el nuevo plazo.

## 3) Catalogo Maestro de Departamentos

### GET /api/v1/departments

Uso: poblar paleta drag and drop y selector de departamento para swimlanes.

## 3.1) Dashboard Operativo (Fase 5.5)

### GET /api/v1/dashboard/departments-status

Uso: alimentar el Monitor de Departamentos en Vivo del Home Dashboard.

Auth: Bearer JWT (ROLE_ADMIN)

Response 200 (ejemplo):

```json
[
  {
    "departmentId": "dept-comercial",
    "departmentName": "Comercial",
    "colorCode": "#E67E22",
    "users": [
      {
        "userId": "u-1",
        "email": "comercial@bpm.com",
        "fullName": "Funcionario Comercial",
        "assigned": true
      }
    ]
  }
]
```

Notas:

- `assigned=true` indica que el funcionario tiene al menos una tarea activa en estado asignado (`IN_PROGRESS` u `OVERDUE`).
- La relación continúa normalizada por `departmentId`.

## 3.2) Endpoints operativos del Home Dashboard (Fase 5.6)

Los siguientes endpoints alimentan el Home renovado (métricas + monitor de departamentos):

- `GET /api/v1/dashboard/departments-status`: áreas + funcionarios + estado `ASSIGNED/LIBRE`.
- `GET /api/v1/tasks/admin/kpi`: tarjetas KPI rápidas del estado de tareas administrativas.

## 4) IA para comandos de diagrama

### POST /api/v1/ai/diagram/command

Uso: pedir sugerencias de cambios al diagrama.

## 5) WebSocket STOMP para colaboración

### Handshake

- Endpoint: /ws (SockJS habilitado)
- Header requerido en CONNECT: Authorization: Bearer {jwt}

### Seguridad

- Para SUBSCRIBE y SEND en canales de diagrama se requiere ROLE_ADMIN.

### Suscripción

- SUBSCRIBE /topic/diagram/{policyId}

Payload recibido (DiagramSnapshotResponse):

```json
{
  "policyId": "policy-1",
  "sessionId": "8f01b",
  "clientSessionId": "tab-123",
  "nodes": [
    {
      "id": "task-1",
      "type": "ACTION",
      "category": "ACTION",
      "departmentName": null,
      "departmentId": null,
      "parentId": "lane-1",
      "group": "lane-1",
      "size": "320 100",
      "width": 320,
      "height": 100,
      "label": "Validar requisitos",
      "description": "Revision inicial",
      "formSchema": [
        {
          "fieldName": "numeroSolicitud",
          "description": "Número único del trámite",
          "fieldType": "TEXT",
          "required": true,
          "options": []
        },
        {
          "fieldName": "tipoServicio",
          "description": "Tipo de servicio solicitado",
          "fieldType": "DROPDOWN",
          "required": true,
          "options": ["Residencial", "Comercial", "Industrial"]
        }
      ],
      "prerequisites": null,
      "actionType": "FORM",
      "decisionType": null,
      "loopCount": null,
      "conditions": null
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

### Publicación de cambios

- SEND /app/diagram/{policyId}/update
- Modo recomendado: guardado manual (botón "Aplicar cambios").
- El backend solo persiste cuando `applyChanges=true`.

Payload esperado (DiagramUpdateRequest):

```json
{
  "nodes": [
    {
      "id": "lane-1",
      "type": "SWIMLANE",
      "category": "SWIMLANE",
      "departmentName": "Comercial",
      "departmentId": "dept-comercial",
      "parentId": null,
      "group": null,
      "size": "1450 280",
      "width": 1450,
      "height": 280,
      "label": "Carril Comercial"
    },
    {
      "id": "task-1",
      "type": "ACTION",
      "category": "ACTION",
      "parentId": "lane-1",
      "group": "lane-1",
      "departmentId": "dept-comercial",
      "label": "Solicitar documentos",
      "actionType": "UPLOAD_DOCUMENT",
      "formSchema": [
        {
          "fieldName": "archivo",
          "description": "Suba documento de respaldo",
          "fieldType": "FILE",
          "required": true,
          "options": []
        },
        {
          "fieldName": "multiple",
          "description": "true",
          "fieldType": "CHECKBOX",
          "required": false,
          "options": []
        }
      ],
      "loopCount": null,
      "loc": "640 240",
      "size": "260 100",
      "width": 260,
      "height": 100
    },
    {
      "id": "decision-1",
      "type": "DECISION",
      "category": "DECISION",
      "parentId": "lane-1",
      "group": "lane-1",
      "label": "Aprobado?",
      "decisionType": "CONDITIONAL",
      "loopCount": null,
      "conditions": ["SI", "NO"],
      "loc": "930 260",
      "size": "140 140",
      "width": 140,
      "height": 140
    }
  ],
  "edges": [
    {
      "id": "edge-1",
      "sourceNodeId": "task-1",
      "targetNodeId": "decision-1",
      "condition": null
    }
  ],
  "applyChanges": true,
  "isClearAll": false,
  "clientSessionId": "tab-123"
}
```

Campos de control del request STOMP:

- applyChanges: boolean (obligatorio para persistir). Si viene null/false, el backend ignora el update.
- isClearAll: boolean (opcional) para autorizar borrado total.
- clientSessionId: string (opcional) para anti-eco de UI.

## 6) Modelo Node (Fase 3)

Campos del nodo:

- id: string (obligatorio)
- type: SWIMLANE | START | END | ACTION | DECISION | PARALLEL
- category: SWIMLANE | START | END | ACTION | DECISION | PARALLEL | null
- departmentName: string | null
- departmentId: string | null
- parentId: string | null
- group: string | null
- size: string | null (ej. "1450 280")
- width: number | null
- height: number | null
- loc: string | null (ej. "150 220")
- label: string | null
- description: string | null
- formSchema: array de mapas JSON | null
- prerequisites: object | null
- actionType: FORM | UPLOAD_DOCUMENT | REGISTER_DATA | APPROVAL | NOTIFICATION | null
- decisionType: CONDITIONAL | LOOP | null
- loopCount: number | null
- conditions: string[] | null
- propiedades dinámicas adicionales: se aceptan y se reenvían sin pérdida.

Regla de publicación para DECISION condicional:

- Si type = DECISION y decisionType = CONDITIONAL, los 2 edges salientes deben tener condition exactamente "SI" y "NO".

## 6.1) Estructura exacta de formSchema

formSchema es un arreglo JSON de objetos con esta forma:

```json
[
  {
    "fieldName": "string",
    "description": "string",
    "fieldType": "TEXT | NUMBER | DROPDOWN | CHECKBOX | FILE",
    "required": "boolean",
    "options": ["string"]
  }
]
```

Reglas:

- fieldName: obligatorio, identificador lógico del dato.
- description: obligatorio para mostrar ayuda en UI.
- fieldType: obligatorio.
- required: obligatorio (boolean). Usar false si no aplica.
- options: obligatorio como arreglo; usar [] cuando no aplique.
- Para DROPDOWN, options debe incluir al menos 1 valor.

Ejemplos recomendados por ActionType:

1. ActionType = FORM

```json
[
  {
    "fieldName": "nombres",
    "description": "Nombres del solicitante",
    "fieldType": "TEXT",
    "required": true,
    "options": []
  },
  {
    "fieldName": "edad",
    "description": "Edad en años",
    "fieldType": "NUMBER",
    "required": false,
    "options": []
  },
  {
    "fieldName": "tipoCliente",
    "description": "Clasificación del cliente",
    "fieldType": "DROPDOWN",
    "required": true,
    "options": ["Residencial", "Comercial"]
  }
]
```

1. ActionType = UPLOAD_DOCUMENT

```json
[
  {
    "fieldName": "dniFrontal",
    "description": "Archivo frontal del DNI",
    "fieldType": "FILE",
    "required": true,
    "options": []
  },
  {
    "fieldName": "aceptaDeclaracion",
    "description": "Confirmación de veracidad",
    "fieldType": "CHECKBOX",
    "required": false,
    "options": []
  }
]
```

1. ActionType = REGISTER_DATA

```json
[
  {
    "fieldName": "codigoPredio",
    "description": "Código catastral",
    "fieldType": "TEXT",
    "required": true,
    "options": []
  },
  {
    "fieldName": "consumoEstimado",
    "description": "Consumo mensual estimado",
    "fieldType": "NUMBER",
    "required": false,
    "options": []
  }
]
```

## 6.2) Configuración esperada por ActionType en Property Panel / Modal

1. FORM

- UI: modal de constructor de campos dinámicos.
- Debe permitir definir N campos con:
  - fieldName
  - description
  - fieldType (TEXT, NUMBER, DROPDOWN, CHECKBOX, FILE)
  - options (solo para DROPDOWN)

1. UPLOAD_DOCUMENT

- UI: modal enfocado a carga de archivos.
- Debe permitir definir:
  - descripción del/los archivo(s) requerido(s)
  - tipo(s) de archivo esperado(s) (ej: PDF, PNG)
  - cantidad permitida/requerida de archivos
- Recomendación de payload: representar cada requisito como campo FILE dentro de formSchema.

1. REGISTER_DATA

- UI: catálogo preestablecido de datos personales/públicos (dirección, nombre, apellido, sexo, edad, correo, nacionalidad, etc.).
- El admin selecciona qué campos incluir, no los diseña completamente desde cero.
- Recomendación de payload: enviar esos campos seleccionados dentro de formSchema como TEXT/NUMBER/DROPDOWN/CHECKBOX.

1. APPROVAL

- UI mínima recomendada: texto de instrucción + opción binaria de aprobación.
- Recomendación de payload: formSchema con un CHECKBOX o DROPDOWN de decisión final.

1. NOTIFICATION

- UI mínima recomendada: templateId, destinatario, canal y plantilla de mensaje.
- Recomendación de payload: formSchema con `templateId` (NUMBER entero positivo), `destinatario`, `canal`, `asunto`, `mensaje`.

## 6.3) Nodos DECISION: comportamiento funcional esperado

1. DECISION con decisionType=CONDITIONAL

- Debe exponer exactamente 2 salidas.
- Los `edge.condition` deben ser exactamente `SI` y `NO`.
- Si una salida se define como `SI`, la otra debe forzarse a `NO` (y viceversa) en UI.

1. DECISION con decisionType=LOOP

- Debe capturar `loopCount` como entero positivo.
- Debe modelar repetición de la(s) última(s) acción(es) según el flujo que retorna al bloque previo.
- En escenarios paralelos, la rama de retorno debe conectar con el bloque de acciones a repetir.

## 7) Reglas críticas para jerarquía y persistencia

- Si un nodo hijo pertenece a swimlane, enviar group y parentId consistentes.
- El backend normaliza casos con solo uno de los dos campos (group o parentId).
- El backend rechaza payload vacío accidental cuando ya existe grafo persistido, salvo isClearAll=true.
- Para redimensionamiento de swimlane, enviar size completo y/o width + height; no enviar valores parciales inconsistentes.
- El backend no filtra ni descarta campos geométricos loc, size, width, height de nodos hermanos movidos indirectamente.
- El backend sincroniza geometría: si llega `size`, completa `width`/`height` faltantes; si llegan `width` y `height`, recalcula `size`.

## 7.1) Reglas de UI para evitar fallos críticos

- No mostrar como editables al usuario final campos internos: type, category, id, parentId, group, isGroup.
- No auto-guardar por cada tecla en Property Panel.
- Solo enviar update STOMP cuando el usuario presiona "Aplicar cambios" (applyChanges=true).
- En "Aplicar cambios", actualizar propiedades en GoJS usando `diagram.model.setDataProperty(...)` para asegurar que el cambio entre al snapshot STOMP.

## 8) Reglas anti-sobrescritura (obligatorio en frontend)

1. Abrir editor:
   - primero GET /api/v1/policies/drafts/{id} (o GET /api/v1/policies/{id} según vista);
   - luego hidratar GoJS;
   - recién después habilitar SEND STOMP.
2. No enviar payload vacío en reconexión automática.
3. Si falla carga REST inicial, bloquear envíos STOMP de sincronización.
4. Enviar snapshots completos (nodes + edges), no diffs parciales.

## 9) CORS

Orígenes permitidos:

- [http://localhost:4200](http://localhost:4200)
- [http://localhost:3000](http://localhost:3000)
- [http://localhost:\*](http://localhost:*)
- [http://127.0.0.1:\*](http://127.0.0.1:*)
- [http://10.0.2.2:\*](http://10.0.2.2:*)

Headers permitidos:

- Authorization
- Content-Type
- Accept
- allowedHeaders: \*

## 10) Reglas de Integridad Estructural del Payload STOMP (Fase 3)

### 10.1 Nodos obligatorios

Todo payload enviado via STOMP debe contener **al menos un nodo START y un nodo END**.  
Si el backend detecta que falta alguno, rechaza silenciosamente la persistencia y emite un log `[DIAGRAM INTEGRITY]`.

**Impacto en frontend:**

- Los nodos START y END tienen `deletable: false` en GoJS — el usuario no puede borrarlos con teclado ni con menú.
- Si por bug o desincronización el payload llega sin ellos, el backend actúa como última línea de defensa.

### 10.2 Protección de links de DECISION

Los links que salen de nodos de tipo DECISION **no pueden borrarse manualmente** desde el lienzo.  
El `BpmCommandHandler` en `diagram-factory.ts` bloquea `canDeleteSelection()` si algún link seleccionado parte de un DECISION.  
La única forma de modificar esas conexiones es editar el nodo desde el panel de propiedades.

### 10.3 Reemplazo atómico de edges

Al recibir el payload, el backend hace un reemplazo completo (`$set`) de la lista de edges en MongoDB.  
No existen "edges fantasma": si un edge fue borrado en el frontend y no aparece en el payload, se elimina de la BD en esa misma operación.

### 10.4 Diccionario de errores de publicación (traducción a lenguaje natural)

El frontend traduce todos los errores técnicos del endpoint `POST /publish` (status 400) antes de mostrarlos:

| Patrón técnico detectado | Mensaje en UI |
|---|---|
| `START` + `out-degree\|sin salida` | "El proceso debe tener una flecha que salga desde el nodo Inicio." |
| `END` + `in-degree\|multiple` | "El paso de Fin solo puede recibir una conexión entrante." |
| `node END` + `in/out-degree` | "El flujo debe terminar correctamente: el paso de Fin debe tener una sola entrada y no debe tener salidas." |
| `isolated\|not connected\|unreachable` | "Hay pasos en el diagrama que no están conectados al flujo principal. Conéctalos con flechas." |
| `loopCount\|loop.*null\|ciclo.*sin` | "Falta definir la cantidad de repeticiones para el bucle. Edita el nodo de ciclo y especifica un valor." |
| `formSchema.*empty\|sin.*campo` | "Un paso de acción no tiene campos configurados. Abre su configuración y añade al menos un campo." |
| `DECISION` + `condition\|SI\|NO` | "El nodo de decisión debe tener exactamente dos salidas etiquetadas SI y NO." |
| `in-degree\|out-degree` (genérico) | "Hay conexiones del flujo que no son válidas. Revisa cómo entran y salen las flechas de cada paso." |
| UUID visible en mensaje | "Hay un problema en la estructura del flujo. Revisa las conexiones entre pasos y vuelve a intentar." |

Los UUIDs nunca se muestran al usuario final. El servicio los filtra y reemplaza por `[nodo]` como fallback.
