# API Contract — BPM Backend (Fase 3: AI Proxy)

> **Fuente única de verdad** para Frontend (Angular) y Mobile (Flutter).  
> Cubre: endpoint REST del proxy IA + flujo interno hacia microservicio FastAPI.  
> Última actualización: 2026-04-24. Base URL: `http://localhost:8080`  
> FastAPI (inaccesible desde el exterior): `http://localhost:8000`

## Nota de planeacion de fases

1. Este contrato pertenece funcionalmente a la Fase 4 (IA en lienzo + proxy service-ai).
2. La ejecucion de Fase 5 mobile no depende de cerrar primero esta fase para los CU operativos de funcionario.
3. OCR no forma parte de este contrato ni del alcance prioritario de inicio mobile.

---

## Principio Fundamental de Seguridad

```
Angular / Flutter
      │
      │  POST /api/v1/ai/diagram/command    ← único punto de entrada para IA
      ▼
Spring Boot (BPM Backend — puerto 8080)
      │
      │  POST http://localhost:8000/diagram/command
      │  Header: X-Internal-Token: <secreto>   ← el cliente NUNCA ve este token
      ▼
FastAPI (puerto 8000) — inaccesible directamente desde el exterior
```

**El frontend nunca conoce la URL de FastAPI ni el `X-Internal-Token`.**  
Cualquier intento de llamar directamente a FastAPI fallará por la validación del `X-Internal-Token`.

---

## Cadena de Seguridad — 3 Capas

| Capa | Mecanismo | Resultado si falla |
|------|-----------|-------------------|
| **Capa 1** — JWT válido | `JwtAuthenticationFilter` | `401 Unauthorized` |
| **Capa 2** — Rol ADMIN | `@PreAuthorize("hasRole('ADMIN')")` | `403 Forbidden` |
| **Capa 3** — hostAdminId | `AiProxyService.validateHostAdmin()` | `403 Forbidden` con `/errors/ai-access-denied` |

> La Capa 3 garantiza que **solo el admin dueño de la política** puede enviar prompts sobre ella.  
> Un ROLE_ADMIN que no sea el `hostAdminId` de la política recibe 403.

---

## Configuración (application.properties)

```properties
# URL del microservicio FastAPI — inaccesible desde el exterior
ai.service.base-url=http://localhost:8000

# Token secreto compartido entre Spring Boot y FastAPI (NO exponer al cliente)
ai.internal-secret=bpm-internal-secret-2026-fastapi
```

> En producción Docker: `ai.service.base-url=http://ai-service:8000`

---

## Endpoints REST

---

### `POST /api/v1/ai/diagram/command`

Genera un comando de modificación del diagrama BPM usando Inteligencia Artificial.

**Quién puede llamarlo:** solo `ROLE_ADMIN` que sea el `hostAdminId` de la política.

#### Headers requeridos

| Header | Valor |
|--------|-------|
| `Authorization` | `Bearer <JWT de ROLE_ADMIN>` |
| `Content-Type` | `application/json` |

#### Request Body — enviado desde el cliente

```json
{
  "prompt": "Agrega un nodo de aprobación en el departamento Comercial después de la inspección",
  "policyId": "6640b2c3e5d1f9b2e3f5a7b8"
}
```

| Campo | Tipo | Validación | |
|-------|------|------------|-|
| `prompt` | `string` | `@NotBlank` | ✅ requerido |
| `policyId` | `string` | `@NotBlank` | ✅ requerido |

> ⚠️ **El cliente NUNCA envía `availableDepartments` ni `currentDiagramJson`.**  
> El backend los extrae de MongoDB antes de reenviar a FastAPI.

#### Body interno enviado a FastAPI (enriquecido por Spring Boot)

```json
{
  "prompt": "Agrega un nodo de aprobación en el departamento Comercial después de la inspección",
  "policyId": "6640b2c3e5d1f9b2e3f5a7b8",
  "currentDiagramJson": "{\"nodes\":[{\"id\":\"uuid-1\",\"type\":\"SWIMLANE\",\"departmentName\":\"Medición\",...}],\"edges\":[...]}",
  "availableDepartments": [
    { "nodeId": "uuid-1", "departmentName": "Medición" },
    { "nodeId": "uuid-2", "departmentName": "Comercial" },
    { "nodeId": "uuid-3", "departmentName": "Técnico" }
  ]
}
```

| Campo añadido por Spring Boot | Origen |
|-------------------------------|--------|
| `currentDiagramJson` | Serialización JSON de `policy.nodes + policy.edges` desde MongoDB |
| `availableDepartments` | Proyección de nodos tipo `SWIMLANE` de la política |

Header añadido automáticamente por Spring Boot a la llamada a FastAPI:

```
X-Internal-Token: bpm-internal-secret-2026-fastapi
```

#### Response `200 OK` — Respuesta de FastAPI reenviada al cliente

```json
{
  "commands": [
    {
      "action": "add_node",
      "nodeType": "ACTION",
      "label": "Aprobación Comercial",
      "departmentName": "Comercial",
      "afterNodeId": "uuid-inspeccion"
    },
    {
      "action": "add_edge",
      "sourceNodeId": "uuid-inspeccion",
      "targetNodeId": "uuid-new-1",
      "condition": null
    }
  ],
  "explanation": "Se añadirá un nodo de acción 'Aprobación Comercial' en el departamento Comercial, conectado desde el nodo de Inspección."
}
```

| Campo | Tipo | Descripción |
|-------|------|-------------|
| `commands` | `array` | Lista de comandos de modificación del diagrama. Estructura libre definida por FastAPI. |
| `explanation` | `string` | Descripción en lenguaje natural de los cambios propuestos. Presentar al admin antes de confirmar. |

> **El cliente recibe los comandos y los presenta al admin para confirmación.**  
> Solo después de que el admin confirme, el frontend puede llamar al WebSocket  
> `SEND /app/diagram/{policyId}/update` con el grafo modificado para persistirlo.

#### Response `400 Bad Request` — Prompt vacío o policyId ausente

```json
{
  "type": "/errors/validation",
  "title": "Bad Request",
  "status": 400,
  "detail": "Validación fallida",
  "timestamp": "2026-04-12T18:30:00Z",
  "fields": {
    "prompt": "prompt no puede estar vacío",
    "policyId": "policyId no puede estar vacío"
  }
}
```

#### Response `401 Unauthorized` — JWT ausente o inválido

```json
{
  "type": "/errors/unauthorized",
  "title": "Unauthorized",
  "status": 401,
  "detail": "Credenciales inválidas o token expirado.",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

#### Response `403 Forbidden` — No es ROLE_ADMIN

```json
{
  "type": "/errors/forbidden",
  "title": "Forbidden",
  "status": 403,
  "detail": "Access Denied",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

#### Response `403 Forbidden` — ES admin pero NO es el hostAdmin de la política

```json
{
  "type": "/errors/ai-access-denied",
  "title": "Forbidden",
  "status": 403,
  "detail": "Solo el host admin de la política '6640b2c3e5d1f9b2e3f5a7b8' puede enviar prompts a la IA. Solicitante: otroadmin@bpm.com",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

#### Response `404 Not Found` — Política no encontrada

```json
{
  "type": "/errors/policy-not-found",
  "title": "Not Found",
  "status": 404,
  "detail": "Política no encontrada con id: 6640b2c3e5d1f9b2e3f5a7b8",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

#### Response `502 Bad Gateway` — FastAPI no disponible o retornó error

```json
{
  "type": "/errors/ai-service-unavailable",
  "title": "Bad Gateway",
  "status": 502,
  "detail": "Error en el microservicio IA: FastAPI HTTP 500: Internal Server Error",
  "timestamp": "2026-04-12T18:30:00Z"
}
```

#### Ejemplo cURL completo

```bash
# Paso 1: Login como admin (debe ser el hostAdmin de la política)
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@bpm.com","password":"admin123"}' | jq -r '.token')

echo "JWT obtenido: ${TOKEN:0:50}..."

# Paso 2: Enviar prompt a la IA
curl -s -X POST http://localhost:8080/api/v1/ai/diagram/command \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "prompt": "Agrega un nodo de aprobación en el departamento Comercial",
    "policyId": "6640b2c3e5d1f9b2e3f5a7b8"
  }' | jq .

# Resultado esperado:
# {
#   "commands": [...],
#   "explanation": "Se añadirá..."
# }

# Paso 3: Si el admin confirma los comandos, aplicar al diagrama via WebSocket
# stompClient.send('/app/diagram/6640b2c3e5d1f9b2e3f5a7b8/update', {}, JSON.stringify(updatedGraph))
```

#### Ejemplo Postman

```
POST http://localhost:8080/api/v1/ai/diagram/command
Headers:
  Authorization: Bearer {{JWT_TOKEN}}   (debe ser admin@bpm.com o el hostAdmin de la política)
  Content-Type: application/json
Body (raw JSON):
  {
    "prompt": "Agrega un nodo de aprobación en el departamento Comercial",
    "policyId": "{{POLICY_ID}}"
  }
Test script:
  if (pm.response.code === 200) {
    pm.environment.set("AI_COMMANDS", JSON.stringify(pm.response.json().commands));
    console.log("Explicación:", pm.response.json().explanation);
  }
```

---

## Flujo Completo E2E — Edición con IA

```
┌─────────────────────────────────────────────────────────────────────────────┐
│ 1. Admin hace login                                                        │
│    POST /api/v1/auth/login {"email":"admin@bpm.com","password":"admin123"}  │
│    → token JWT con ROLE_ADMIN                                               │
├─────────────────────────────────────────────────────────────────────────────┤
│ 2. Admin envía prompt a la IA                                               │
│    POST /api/v1/ai/diagram/command                                          │
│    Body: {"prompt":"...","policyId":"..."}                                  │
│                                                                             │
│    Spring Boot internamente:                                                │
│    a) Valida JWT (Capa 1)                                                   │
│    b) Verifica ROLE_ADMIN (Capa 2)                                          │
│    c) Verifica hostAdminId (Capa 3)                                         │
│    d) Extrae Swimlanes → availableDepartments desde MongoDB                 │
│    e) Serializa grafo → currentDiagramJson desde MongoDB                    │
│    f) POST http://localhost:8000/diagram/command                            │
│       Header: X-Internal-Token: bpm-internal-secret-2026-fastapi            │
│       Body enriquecido: {prompt, policyId, currentDiagramJson,              │
│                          availableDepartments}                              │
│    g) Recibe {commands[], explanation} de FastAPI                           │
│    h) Retorna al cliente                                                    │
│                                                                             │
│    → Response: {commands:[...], explanation:"..."}                          │
├─────────────────────────────────────────────────────────────────────────────┤
│ 3. Frontend presenta los commands al admin para confirmación               │
│    UI: "¿Deseas aplicar estos cambios? [Confirmar] [Cancelar]"              │
├─────────────────────────────────────────────────────────────────────────────┤
│ 4. Admin confirma → Frontend aplica los commands al canvas local            │
│    → Genera el grafo modificado {nodes, edges}                              │
├─────────────────────────────────────────────────────────────────────────────┤
│ 5. Frontend persiste via WebSocket (ver API-CONTRACT.md §B3)               │
│    WS SEND /app/diagram/{policyId}/update                                   │
│    Body: {nodes:[...], edges:[...]}                                         │
│    → Servidor valida ROLE_ADMIN + DRAFT, persiste en MongoDB               │
│    → Broadcast a /topic/diagram/{policyId} para todos los admins            │
└─────────────────────────────────────────────────────────────────────────────┘
```

---

## Diferencias Críticas — Lo que el Cliente NUNCA debe enviar

| Campo | ¿Lo envía el cliente? | ¿Quién lo genera? |
|-------|----------------------|-------------------|
| `availableDepartments` | ❌ NUNCA | Spring Boot desde MongoDB (nodos SWIMLANE) |
| `currentDiagramJson` | ❌ NUNCA | Spring Boot desde MongoDB (serialización del grafo) |
| `X-Internal-Token` | ❌ NUNCA | Spring Boot automáticamente en la llamada a FastAPI |
| `prompt` | ✅ Sí | El admin vía Angular/Flutter |
| `policyId` | ✅ Sí | El admin vía Angular/Flutter |

---

## Diseñador (Angular + GoJS) — Semántica de “Aplicar cambios”

El panel de propiedades trabaja con **edición local** y un commit explícito para persistencia/sincronización.

### Reglas

1. **Cambios no aplicados**: mientras el admin no presione “Aplicar cambios”, el estado NO se persiste en MongoDB ni se transmite por STOMP.
2. **Aplicar cambios**: al confirmar, el frontend:
   - Actualiza el `GoJS model` con `setDataProperty(...)` dentro de una transacción.
   - Emite un snapshot con `applyChanges=true`.
   - Publica inmediatamente vía STOMP `SEND /app/diagram/{policyId}/update` (flush) para sincronizar a todos los admins en `/topic/diagram/{policyId}`.
3. **Validaciones mínimas (UX)**:
   - `label` no vacío.
   - `ACTION + FORM` requiere al menos 1 field en `formSchema`.
   - `DECISION + LOOP` requiere `loopCount >= 1`.
   - Cambiar `ActionType` o `DecisionType` muestra advertencia y requiere confirmación explícita (checkbox) por impacto potencial en el avance del flujo.

---

## Códigos HTTP del módulo AI

| Código | Tipo ProblemDetail | Cuándo ocurre |
|--------|--------------------|---------------|
| `200` | — | Comando IA generado exitosamente |
| `400` | `/errors/validation` | `prompt` o `policyId` vacíos |
| `401` | `/errors/unauthorized` | JWT ausente o expirado |
| `403` | `/errors/forbidden` | No es ROLE_ADMIN |
| `403` | `/errors/ai-access-denied` | Es ROLE_ADMIN pero no es hostAdmin de la política |
| `404` | `/errors/policy-not-found` | La política no existe en MongoDB |
| `502` | `/errors/ai-service-unavailable` | FastAPI no disponible o retornó error |

---

## Estructura de Clases Implementada

```
ai/
├── AiProxyController.java         POST /api/v1/ai/diagram/command
├── AiProxyService.java            3 capas seguridad + inyección departments + WebClient
├── config/
│   └── WebClientConfig.java       Bean WebClient con base-url de application.properties
├── dto/
│   ├── AiDiagramCommandRequest.java    DTO del frontend: {prompt, policyId}
│   ├── DepartmentDto.java              {nodeId, departmentName} — proyección Swimlane
│   ├── FastApiDiagramCommandRequest.java  Body enriquecido hacia FastAPI
│   └── DiagramCommandResponse.java    {commands[], explanation} — respuesta FastAPI
└── exception/
    ├── AiProxyAccessDeniedException.java  403 — no es hostAdmin (Capa 3)
    └── AiServiceException.java            502 — FastAPI no disponible
```
