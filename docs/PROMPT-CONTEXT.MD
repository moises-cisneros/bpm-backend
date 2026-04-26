# Documento de Contexto y Hoja de Ruta: Fase 5 (Mobile)

Este documento aterriza el desarrollo mobile al estado real del backend actual (Spring Boot), separando claramente lo que ya puede implementarse de inmediato y lo que sigue como brecha tecnica.

Decision de alcance vigente:

- Fase 4 (IA en lienzo + proxy service-ai) se mantiene como fase independiente del mobile.
- Fase 5 (mobile) se ejecuta en paralelo funcional, sin bloquearse por Fase 4.
- OCR no es prioridad en esta etapa y queda fuera del alcance del arranque mobile.

## 1. Estado Real Verificado del Backend para Mobile

### 1.1 Capacidades ya implementadas (listas para consumir)

1. Autenticación JWT:

- `POST /api/v1/auth/login` retorna token con claims de `role`, `fullName` y `departmentName` (si aplica).

1. Flujo operativo de tareas del funcionario:

- `GET /api/v1/tasks/available` (el backend filtra por `departmentName` extraído del JWT; el cliente no lo envía).
- `POST /api/v1/tasks/{taskId}/claim` (claim atómico).
- `PATCH /api/v1/tasks/{taskId}/complete` con `formData`.

1. Tiempo real por STOMP/WebSocket:

- Handshake en `/ws` (SockJS habilitado).
- Suscripción por departamento en `/topic/tickets/{departmentName}`.
- El JWT se valida en `CONNECT` y `SUBSCRIBE`.
- Un funcionario solo puede suscribirse a su propio departamento; `ROLE_ADMIN` puede monitorear cualquier canal de tickets.
- Al liberar tareas, el backend emite evento con: `taskId`, `nodeId`, `departmentName`, `availableAt`.

1. Modelo de datos y reglas vigentes:

- `ActionType` vigente: `FORM`, `UPLOAD_DOCUMENT`, `REGISTER_DATA`, `APPROVAL`, `NOTIFICATION`.
- `OTHER` fue eliminado; fallback legacy controlado a `FORM`.
- `FormFieldSchema.required` ya existe en backend.
- Ciclos `LOOP` con guard `MAX_LOOP_COUNT = 100`.

### 1.2 Brechas actuales (no implementado todavia)

1. No existe base movil dedicada `/api/v1/mobile`.

2. No existe endpoint de render de tarea:

- Faltante: `GET /tasks/{id}/render` (o equivalente en `/api/v1/tasks/...`) para entregar `actionType + formSchema` de la tarea concreta.

1. No existe endpoint `POST /tasks/{id}/submit`:

- El cierre real actual es `PATCH /api/v1/tasks/{taskId}/complete`.

1. OCR queda fuera de alcance para esta etapa mobile:

- No se requiere implementar `POST /api/v1/ocr/extract` para iniciar Fase 5.

1. Aun no hay validación de schema en submit con semántica `422`:

- Actualmente hay validaciones de formato (ej. `formData` no nulo) y conflictos de estado (`409`), pero no una validación completa que garantice `422` por desalineación `formData` vs `formSchema`.

1. No existe endpoint expuesto de `process-instances` para consulta mobile detallada de contexto de tarea.

## 2. Viabilidad de Desarrollo Mobile Ahora Mismo

### 2.1 Sí es viable iniciar ya (CU-03 + parte de CU-05)

Con el backend actual, ya se puede desarrollar:

1. Login y gestión de sesión JWT.
2. Tablero pull inicial (`available`) + actualización en vivo por STOMP.
3. Claim atómico de tareas.
4. Confirmación de usuario y cierre técnico de tarea vía `PATCH /complete`.
5. Manejo robusto de errores con rollback local para `409`, `400`, `401`, `403`, `404` y errores de red.

### 2.2 No es viable cerrar CU-04 completo sin cambios backend

Para completar formulario verdaderamente dinamico faltan contratos backend explicitos para:

1. Render de tarea (`task -> actionType + formSchema`).
2. Validacion semantica de submit (respuesta `422` consistente).

Nota de alcance:

- CU-07 (OCR inteligente) no se considera bloqueante para el inicio de Fase 5 y se atiende como caso de uso extra en una etapa posterior.

## 3. Fase 4 IA y Relacion con Mobile

1. Fase 4 (IA en lienzo + proxy) sigue vigente y separada de mobile:

- Endpoint de IA: `POST /api/v1/ai/diagram/command`.
- Su avance no bloquea la construccion del flujo base de funcionario en mobile.

1. Seguridad IA en tres capas:

- JWT valido.
- Rol `ADMIN`.
- Verificacion de propiedad (`hostAdminId`) en backend (`AiProxyService`), con `403` si no coincide.

1. El frontend no envia `availableDepartments` ni `currentDiagramJson`:

- Spring Boot los inyecta desde MongoDB y reenvia con `X-Internal-Token` hacia FastAPI.

## 4. Alineacion PUDS y Deuda Tecnica (Estado real)

1. Endpoint backend válido para IA de diseño:

- `POST /api/v1/ai/diagram/command`.

1. Seguridad en tres capas:

- JWT válido.
- Rol `ADMIN`.
- Verificación de propiedad (`hostAdminId`) en backend (`AiProxyService`), con `403` si no coincide.

1. El frontend no envía `availableDepartments` ni `currentDiagramJson`:

- Spring Boot los inyecta desde MongoDB y reenvía con `X-Internal-Token` hacia FastAPI.

1. Persistencia explicita con `applyChanges=true` para diagrama colaborativo (Angular/STOMP) se mantiene como regla activa.

2. Validaciones estructurales activas:

- `FormSchemaEnforcer`.
- `PolicyGraphValidatorService`.

1. Deuda tecnica abierta y no cerrada en backend:

- DT-001: `approvalSteps` multinivel para `APPROVAL` (pendiente).
- DT-002: versionado optimista real con `@Version` en `Policy` (pendiente).
- DT-003: migración batch de documentos legacy `OTHER -> FORM` (pendiente).

## 5. Documentos actualizados en esta revision

Se actualizaron para mantener consistencia con Fase 5 y alcance sin OCR prioritario:

1. `API-CONTRACT-MOBILE.md`

- Rutas reales actuales (`/api/v1/tasks/...`).
- Base URL corregida (sin `/api/v1/mobile`).
- OCR fuera del alcance prioritario.

1. `GENERAL-CONTEXT-IMPLEMENTED.md`

- Endpoint IA corregido (`/api/v1/ai/diagram/command`).
- Seccion de readiness mobile agregada.

1. `GENERAL-REVISION-REPORT.md`

- Estado de madurez mobile y separacion Fase 4/Fase 5.

Tambien se actualizaron:

1. `API-CONTRACT-ITERATION-3.md`

- Nota de fase y dependencia respecto a mobile.

1. `BACKEND-AUDIT-REPORT.md`

- Hallazgos de contratos faltantes para Flutter (`render`, `submit`) y OCR no prioritario.

1. `BACKEND-PREP-FOR-MOBILE.md`

- Documento de contexto previo para desarrollo backend de soporte a Fase 5.
- Lista concreta de endpoints, servicios y entidades minimas para dejar mobile listo sin errores de contrato.

## 6. Paquete Documental Recomendado para el Prompt de Desarrollo Mobile

Para iniciar con alta precisión, entregar al agente de desarrollo mobile este paquete mínimo:

1. `PROMPT-CONTEXT.MD` (este documento actualizado).
2. `API-CONTRACT-MOBILE.md` (actualizado a rutas reales).
3. `API-CONTRACT-ITERATION-3.md`.
4. `API-CONTRACT-WEB.md` (referencia de errores y semánticas de seguridad).
5. `GENERAL-CONTEXT-IMPLEMENTED.md`.
6. `GENERAL-REVISION-REPORT.md`.
7. `BACKEND-AUDIT-REPORT.md`.
8. `BACKEND-PREP-FOR-MOBILE.md`.

## 7. Prompt Sugerido para Empezar Desarrollo Mobile (Flutter)

Usa este prompt base para iniciar con enfoque incremental y alineado al backend real:

"Implementa la app mobile del funcionario en Flutter usando Clean Architecture + Riverpod, conectada al backend Spring Boot actual.

Estado real del backend:

- Login JWT: POST /api/v1/auth/login.
- Tareas: GET /api/v1/tasks/available, POST /api/v1/tasks/{taskId}/claim, PATCH /api/v1/tasks/{taskId}/complete.
- WebSocket STOMP con JWT en handshake: /ws y suscripcion a /topic/tickets/{departmentName}.
- Errores con ProblemDetail y conflictos de claim/estado via 409.

Objetivo de esta primera etapa:

1) Construir login y almacenamiento seguro de JWT.
2) Construir tablero pull con carga inicial + actualizacion por STOMP.
3) Permitir claim atomico y cierre de tarea con confirmacion previa.
4) Implementar rollback local en UI ante error de red o 409.
5) Dejar una capa desacoplada lista para integrar luego task-render cuando exista el endpoint backend.

Restricciones:

- No asumir endpoints inexistentes (render, submit dedicado).
- No enviar departmentName desde app; usar solo JWT.
- Mantener tipado fuerte de modelos y mapeo de ProblemDetail.
- Diseñar notifiers para tolerar reconexion WebSocket y retries controlados.

Entrega esperada:

- Estructura de carpetas por capas.
- Contratos de repositorio y datasource para endpoints actuales.
- Estados de Riverpod para listado, claim y complete con rollback.
- Checklist de integracion para habilitar fase 2 (render dinamico) cuando backend lo exponga."

## 8. Referencia de Preparacion Backend Previa a Mobile

Antes de iniciar el desarrollo completo de mobile, usar como referencia obligatoria:

- `docs/BACKEND-PREP-FOR-MOBILE.md`

Ese documento define el minimo de endpoints/servicios/entidades que debe quedar listo para evitar errores de contrato durante Fase 5.
