# CONTEXTO-GENERAL-IMPLEMENTADO.md — Estado del Sistema BPM

**Última Actualización:** 2026-04-25 — Actualización del contexto
**Proyecto:** BPM Platform — Parcial1-SW1-2026

---

## 1. Módulos Activos

### 1.1 Auth (JWT)

- **Tecnología:** Spring Security + JWT (Bearer Token)
- **Roles:** `ROLE_ADMIN` (diseñador/publicador), `ROLE_FUNCIONARIO` (operador de tareas)
- **Flujo:** Login → JWT emisión → Token en headers HTTP y STOMP
- **Guard de WebSocket:** Validación de JWT en el handshake STOMP antes de suscribirse a canales de diagrama
- **Endpoint:** `POST /api/v1/auth/login`

### 1.2 Designer (GoJS + WebSockets)

- **Frontend:** Angular 19 + GoJS para el editor visual de grafos BPM
- **Canal STOMP:** `/app/diagram/{policyId}/update` → Broadcast a `/topic/diagram/{policyId}`
- **Persistencia Colaborativa:** Debounce + throttle + dirty checking vía `DiagramPersistenceCoordinator`
- **Escudo Anti-Sobreescritura:** Rechaza payloads vacíos que borren grafos existentes
- **Normalización de Geometría:** Sincronización bidireccional de `size` ↔ `width`/`height` y `group` ↔ `parentId`
- **Swimlanes:** Pool/Lane con redimensionamiento bidireccional (LENGTH en X, BREADTH en Y)
- **Hotfix visual:** PoolMaster fuerza `loc="0 0"` al hidratar + Groups usan `locationSpot=TopLeft` (evita swimlanes invisibles por loc legacy/NaN)
- **Nodos de Decisión:** Etiquetado automático SI/NO para CONDITIONAL, soporte LOOP con loopCount

### 1.3 Workflow Engine (Spring State Machine)

- **Motor:** `WorkflowStateMachine` con flujo basado en grafos dirigidos
- **Algoritmo de Avance:**
  1. Completar tarea actual (PENDING → COMPLETED)
  2. Evaluar aristas salientes con `ConditionEvaluator`
  3. Verificar prerrequisitos del nodo destino
  4. Activar o re-encolar tareas según resultado
- **Ciclos LOOP:** Re-encolamiento con nuevo UUID por iteración, guard de seguridad `MAX_LOOP_COUNT = 100`
- **Instancias:** Documento `ProcessInstance` con `List<TaskRecord>` embebido (evita N+1)

---

## 2. Arquitectura

### 2.1 Stack Tecnológico

| Capa | Tecnología |
|------|-----------|
| Backend | Spring Boot 3.x + Java 17+ |
| Frontend Web | Angular 19 (standalone components, signals) |
| Editor Visual | GoJS (diagrama de swimlanes/BPMN) |
| Base de Datos | MongoDB (documentos embebidos) |
| Tiempo Real | STOMP over WebSocket (SockJS fallback) |
| Seguridad | Spring Security + JWT |
| AI Proxy | WebClient → FastAPI microservicio privado |

### 2.2 Persistencia Basada en Documentos Embebidos

La arquitectura usa **documentos embebidos** como patrón principal para evitar joins:

```
Policy (colección: policies)
├── id, name, description, status, version
├── nodes: List<Node>            ← Embebido
│   ├── id, type, category, label
│   ├── actionType (FORM | UPLOAD_DOCUMENT | REGISTER_DATA | APPROVAL | NOTIFICATION)
│   ├── formSchema: List<FormFieldSchema>  ← Polimórfico por actionType
│   ├── decisionType (CONDITIONAL | LOOP)
│   ├── loopCount: Integer
│   ├── prerequisites: Prerequisites
│   ├── loc, size, width, height  ← Geometría GoJS
│   └── dynamicProperties: Map<String, Object>  ← @JsonAnySetter
├── edges: List<Edge>            ← Embebido
│   └── id, sourceNodeId, targetNodeId, condition
└── metadata (createdAt, updatedAt, createdBy)

ProcessInstance (colección: process_instances)
├── id, policyId, policyVersion, clientName, status
└── taskRecords: List<TaskRecord>  ← Embebido
    ├── id (UUID único por iteración)
    ├── nodeId, departmentName, status
    ├── assigneeId, formData
    └── startedAt, completedAt
```

### 2.3 Pipeline de Persistencia del Diagrama

```
Frontend (GoJS)
    │
    ▼ (STOMP: snapshot completo)
PolicyDiagramController
    │ ── normalizeHierarchy()
    │ ── normalizeGeometry()
    │ ── validaciones de integridad
    ▼
DiagramPersistenceCoordinator
    │ ── debounce + throttle + dirty check (hash SHA-256)
    │ ── FormSchemaEnforcer.enforceAll()  ← Normalización polimórfica
    ▼
MongoDB (policy.nodes + policy.edges)
    │
    ▼ (Broadcast STOMP)
Otros clientes suscritos al canal
```

---

## 3. Reglas Activas

### 3.1 Validación de Grafos UML en Tiempo Real

| Regla | Validador | Momento |
|-------|-----------|---------| 
| Exactamente 1 nodo START | `PolicyGraphValidatorService` | Publicación |
| Al menos 1 nodo END | `PolicyGraphValidatorService` | Publicación |
| START: in=0, out=1 | `PolicyGraphValidatorService` + `linkValidation` GoJS | Publicación + Tiempo real |
| END: in>=1, out=0 (múltiples entradas permitidas) | `PolicyGraphValidatorService` + `linkValidation` GoJS | Publicación + Tiempo real |
| ACTION: in>=1, out<=1 (múltiples entradas permitidas) | `PolicyGraphValidatorService` + `linkValidation` GoJS | Publicación + Tiempo real |
| Todos los nodos conectados (grafo conexo) | `PolicyGraphValidatorService` | Publicación |
| Nodos DECISION CONDITIONAL con exactamente 2 aristas SI/NO | `validateConditionalDecisionEdges` | Publicación |
| Nodos DECISION LOOP con `loopCount > 0` | `validateNodeConfiguration` | Publicación |
| Nodos ACTION con `actionType != null` | `validateNodeConfiguration` | Publicación |
| formSchema coherente con actionType | `FormSchemaEnforcer.validate()` | Publicación |
| REGISTER_DATA contiene campos maestros obligatorios | `FormSchemaEnforcer.validate()` | Publicación |
| Etiquetado automático SI/NO en enlaces de decisión | `diagram-factory.ts` | Tiempo real (frontend) |
| Bloqueo de edición manual de etiquetas SI/NO | Link template `editable: false` | Tiempo real (frontend) |
| Unificación legacy de nombre | `label` acepta `actionName`/`nodeName` vía `@JsonAlias` | Persistencia/DTO |


### 3.2 Persistencia Geométrica Bidireccional

| Dirección | Campos | Mecanismo |
|-----------|--------|-----------|
| Frontend → Backend | `loc`, `size`, `width`, `height`, `group` | Snapshot STOMP completo |
| Backend → MongoDB | Los mismos + `@JsonAnySetter` extras | `normalizeGeometry()` sincroniza `size` ↔ `width/height` |
| MongoDB → Frontend | Rehidratación con `toDiagramNode()` | Normalización de `category`, `isGroup`, `text`, `size` |
| Swimlane resize | Handles LENGTH (X) + BREADTH (Y) | `LaneResizingTool` con persistencia en `PartResized` listener |

### 3.3 Modelo de ActionType — formSchema Polimórfico

| ActionType | formSchema Estructura | Comportamiento del Enforcer |
|------------|----------------------|----------------------------|
| FORM | Campos libres definidos por el admin | Sin transformación, al menos 1 campo requerido |
| UPLOAD_DOCUMENT | `archivo` (FILE), `tipoArchivo` (TEXT), `multiple` (CHECKBOX) | Inyecta campos faltantes |
| REGISTER_DATA | `nombre`, `apellido`, `direccion`, `nacionalidad`, `documento` | Fuerza campos maestros obligatorios |
| APPROVAL | `instruccionAprobacion` (TEXT), `decisionAprobacion` (CHECKBOX/DROPDOWN) | Inyecta campos faltantes |
| NOTIFICATION | `templateId`, `destinatario`, `canal`, `asunto`, `mensaje` | Inyecta campos faltantes y normaliza `templateId` |

---

## 4. Convenciones de Código

### Backend (Spring Boot)

- `@Data` **prohibido** en `@Document`. Usar `@Getter + @Setter + @Builder`
- Inyección por constructor con `@RequiredArgsConstructor` (no `@Autowired`)
- Capas: `domain/model`, `application/usecase`, `application/dto`, `infrastructure/web`, `infrastructure/persistence`
- `@JsonAnySetter` + `@JsonAnyGetter` + `Map<String, Object>` para extensibilidad sin schema rígido

### Frontend (Angular)

- Standalone components con signals (`signal()`, `input()`, `effect()`)
- GoJS se ejecuta fuera de Angular zone (`runOutsideAngular`) para rendimiento
- Modelos tipados en `shared/models/` (no tipos `any` excepto interop GoJS documentado)
- Sin dependencia de `ActionType.OTHER` — fallback a `'FORM'` en todos los normalizadores

---

## 5. Endpoints Principales

| Método | Ruta | Descripción | Auth |
|--------|------|-------------|------|
| POST | `/api/v1/auth/login` | Login → JWT | Público |
| GET | `/api/v1/policies` | Listar políticas | Admin |
| GET | `/api/v1/policies/drafts/{id}` | Obtener draft | Admin |
| POST | `/api/v1/policies` | Crear política | Admin |
| POST | `/api/v1/policies/{id}/publish` | Publicar política (validación de grafo) | Admin |
| DELETE | `/api/v1/policies/{id}` | Eliminar draft | Admin |
| STOMP | `/app/diagram/{id}/update` | Actualización de diagrama en tiempo real | Admin |
| POST | `/api/v1/ai/diagram/command` | Proxy AI para comandos de diagrama | Admin |
| GET | `/api/v1/departments` | Listar departamentos | Admin/Funcionario |

---

## 5.1 Readiness Mobile (Fase 5)

### Capacidades backend disponibles para iniciar mobile

1. Login JWT: `POST /api/v1/auth/login`.
2. Tablero pull: `GET /api/v1/tasks/available`.
3. Claim atomico: `POST /api/v1/tasks/{taskId}/claim`.
4. Complete de tarea: `PATCH /api/v1/tasks/{taskId}/complete`.
5. STOMP de tickets por departamento: `/topic/tickets/{departmentName}` con validacion de JWT en CONNECT/SUBSCRIBE.

### Brechas para cerrar flujo mobile completo

1. Falta endpoint de render de tarea: `GET /tasks/{taskId}/render` (o equivalente bajo `/api/v1/tasks/...`).
2. Falta validacion semantica completa de submit contra schema activo (422 consistente).
3. OCR no es prioridad de Fase 5 y queda fuera de alcance en esta etapa.

### Relacion con Fase 4 (IA en lienzo + proxy)

1. La Fase 4 se mantiene activa e independiente.
2. El avance de mobile no depende de completar Fase 4 para habilitar CU operativos del funcionario.

---

## 6. Reglas de Protección e Integridad (Fase 3 — 2026-04-25)

### 6.1 Nodos no borrables

| Nodo | Mecanismo |
|------|-----------|
| START | `deletable: false` en GoJS template |
| END | `deletable: false` en GoJS template |

### 6.2 Links de DECISION protegidos

- `BpmCommandHandler.canDeleteSelection()` bloquea cualquier intento de borrar links cuyo `fromNode.type === 'DECISION'`.
- El usuario debe modificar las conexiones desde el panel de propiedades del nodo DECISION.

### 6.3 Integridad en persistencia (backend)

- `DiagramPersistenceCoordinator.persistEnvelope()` verifica que el payload contenga al menos un `type=START` y un `type=END`.
- Si faltan → el update se rechaza sin lanzar excepción. Log: `[DIAGRAM INTEGRITY]`.

### 6.4 Pipeline de borrado completo (sin código adicional)

```
Usuario presiona Delete en GoJS
    │
    ▼ (GoJS CommandHandler — BpmCommandHandler)
canDeleteSelection() → ¿es link de DECISION? → bloquea / permite
    │
    ▼ (transacción GoJS completada)
ModelChangedListener (canvas.component.ts)
    │
    ▼
getSnapshot() → incluye nodos y edges restantes (sin el borrado)
    │
    ▼ (STOMP)
DiagramPersistenceCoordinator → auditoría START/END → MongoDB
    │
    ▼ (broadcast)
Otros clientes actualizados en tiempo real
```

### 6.5 Humanización de errores de publicación

- `designer-actions.service.ts → toUserFriendlyMessage()`: 9 categorías de errores.
- Los UUIDs se filtran antes de mostrarse al usuario.
- Ver tabla completa en `FRONTEND-COHERENCE-REPORT.md §7`.

---

## 7. Fase 4: Gestión de Tiempos y SLA (Completada)

Cambios implementados:

- Publicación de política con contrato temporal: `expiresAt` global + `slaConfiguration` (`nodeId -> minutos`).
- Validación de ruta crítica al publicar: si la duración máxima del grafo supera la ventana global, se rechaza la publicación.
- Nuevos campos de ciclo de vida:
  - `Policy`/`ProcessInstance`: `publishedAt`, `expiresAt`, `slaConfiguration`.
  - `TaskRecord`: `assignedAt`, `deadline`, `blockedUserIds`.
- Reasignación/penalización administrativa: `POST /api/v1/tasks/{taskId}/reassign`.
- Monitor KPI administrativo: `GET /api/v1/tasks/admin/kpi` con marca `overdue`.
- Seguridad de disponibilidad: exclusión estricta de tareas donde el usuario esté en `blockedUserIds`.

Estrategia de zonas horarias:

- **Backend:** cálculo, validación y persistencia en UTC (`Instant`) para mantener consistencia.
- **Web y Mobile:** conversión a hora local solo para visualización.
- **Contrato API:** timestamps intercambiados en ISO-8601 UTC (`Z`).

---

## 8. Fase 5.5 Completada (UX + Centro Operativo)

Resumen de cierre:

- Web:
  - Modal de publicación centrado y con overflow controlado.
  - Calculadora SLA interactiva (Días/Horas), con contador de tiempo restante y bloqueo de publicación por excedente.
  - Dashboard inicial operativo con navegación rápida y monitor de departamentos en vivo.
- Backend:
  - Nuevo endpoint `GET /api/v1/dashboard/departments-status` para estado operativo por funcionario.
  - Sin cambios disruptivos a la arquitectura base de SLA/penalizaciones ya implementada.
- Mobile:
  - Se mantiene integración con `ThemeData` global.
  - Se conserva bloqueo de UI para `OVERDUE` o `deadline < now()`.

---

## 9. Fase 5.6 Completada

Resumen transversal:

- **Refinamiento SLA minuto a minuto**
  - Backend: `PolicyPublishRequest` y `SlaConfiguration` soportan `days/hours/minutes`.
  - Cálculo canónico por nodo: `(días * 1440) + (horas * 60) + minutos`.
  - Deadlines operativos conservan precisión en minutos en web y mobile.
- **Dashboard renovado**
  - Web: Home con tarjetas rápidas + monitor por departamentos.
  - Backend: endpoints de soporte para estado por área y estado `ASSIGNED`.
- **Estabilización operativa**
  - Bug de tareas invisibles mitigado con normalización robusta de `departmentId` (JWT vs Mongo).
  - Trigger de carga de tareas disponibles tras login/reconexión reforzado en clientes.
- **Entornos Mobile sin hardcode**
  - `DioClient` usa `API_BASE_URL` desde `.env`.
  - `StompClient` usa `WS_BASE_URL` desde `.env` con validación de protocolo.
  - Eliminada dependencia de rutas de red estáticas en conectividad principal.

---

## 10. Fase 5.7 Completada - Motor Polimórfico Integrado

Resumen transversal:

- **Instanciación Polimórfica (Backend)**
  - `TaskRecord` ahora almacena `actionType` y `formSchema`.
  - Al publicar (`WorkflowService`/`ProcessInstanceFactory`) y al generar ciclos (`WorkflowStateMachine`), el backend extrae estos datos directamente del nodo `ACTION` y el `departmentId` del nodo padre (swimlane) para inyectarlos en la tarea, preservando el modelo semántico en tiempo de ejecución.
  - La proyección `AvailableTaskResponse` incluye esta metadata.
- **Frontend y JSON Contract**
  - El frontend de Angular inyecta `actionType`, `formSchema`, `group` y `parentId` dentro de los nodos en cada snapshot `STOMP` y payload `/publish`.
- **UI Dinámica (Mobile)**
  - `AvailableTaskDto` y el modelo de dominio `Ticket` en Flutter incluyen `actionType` y parsean de forma segura `formSchema`.
  - `DynamicFormWidget` actúa como orquestador visual para renderizar componentes adaptados al `actionType` (`FORM`, `UPLOAD_DOCUMENT`, `REGISTER_DATA`, `APPROVAL`), eliminando los crashes de null-schema y previniendo bucles visuales en Flutter.

---

## 11. Fase 5.8 Completada - Reingeniería del Motor de Persistencia

Resumen transversal:

- **Instanciación Polimórfica Total (Backend)**
  - `TaskRecord` consolidado como entidad polimórfica (`actionType`, `formSchema`, `departmentId`).
  - La lógica de instanciación al publicar (`createInitialProcessInstance`) ahora itera sobre **todos** los nodos de tipo `ACTION` de la política.
  - Genera `TaskRecord` pre-calculados y persistidos para todo el grafo. Los iniciales (post-`START`) nacen como `AVAILABLE`; el resto nace como `PENDING`.
  - Esto garantiza trazabilidad completa y asignación departamental correcta desde el momento cero, resolviendo el problema de la tarea "genérica" de la política.
- **Validación Estricta (Backend)**
  - Si una acción carece de un `departmentId` válido (no pertenece a un swimlane), la publicación de la política se aborta lanzando un `IllegalArgumentException` ("Error de Integridad"). No se generan nodos huérfanos.
- **Evolución del EndPoint /complete**
  - El endpoint y su lógica interna en la máquina de estados evolucionaron para procesar payloads diferentes según su `actionType` de la UI Móvil.
- **Sinergia Frontend - Mobile**
  - GoJS inyecta dinámicamente el `departmentId` en el snapshot de exportación buscando la jerarquía de `parentId`, sin obligar al usuario a duplicar input en la UI.
  - Flutter utiliza el estado `actionType` no sólo para construir la UI con null-safety, sino para construir el payload específico esperado en `formData` y lograr transiciones exitosas y robustas en el flujo BPM.

---

## 12. Fase 5.9 Completada - Estabilidad Móvil y UX Kanban

Resumen transversal:

- **Optimización de Carga Diferida (Backend)**
  - Se implementó un DTO ligero `TaskSummaryResponse` (Lazy Loading) que excluye `formSchema` y minimiza la huella de memoria para los endpoints de listado (`/available`, `/assigned`, `/completed`).
  - Endpoint de detalle (`/tasks/{taskId}`) proporciona carga bajo demanda (On-Demand Loading) del DTO pesado `TaskDetailResponse` (que incluye el esquema dinámico de `actionType`).
- **UX Kanban y Navegación (Mobile)**
  - Rediseño de la arquitectura del tablero mediante `TicketBoardScreen` implementando 3 pestañas dinámicas (Por Hacer, Iniciadas, Finalizadas) respaldadas por `TabController`.
  - Peticiones HTTP extraídas del hilo principal (`build()`) empleando asincronía avanzada con Riverpod (`FutureProvider` y `AsyncNotifier`).
  - Flujo atómico auto-asignación: Al presionar "Asignar", se ejecuta reclamación en segundo plano y transiciona visualmente hacia "Iniciadas" invocando el detalle de la tarea sin bloquear la pantalla actual.
- **Vista de Detalle Condicional (Mobile)**
  - Transformación del detalle hacia una vista encapsulada completa (`TicketDetailScreen`) que elimina redundancias con los flujos modales.
  - El formulario se deshabilita condicionalmente mediante un estado pendiente hasta su validación final, deteniendo posibles cuellos de botella y bucles infinitos en transiciones en progreso o vencidas (`OVERDUE`).
- **Integridad y Contratos (Web/Mobile)**
  - Los contratos API Angular se sincronizaron armónicamente con la nueva firma `TaskSummaryResponse`, permitiendo que el Dashboard administrativo lea sin disrupciones y evalúe KPIs con mínima latencia de red.
