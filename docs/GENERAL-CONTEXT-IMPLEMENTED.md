# CONTEXTO-GENERAL-IMPLEMENTADO.md — Estado del Sistema BPM

**Última Actualización:** 2026-04-24 — Hotfix visual + paridad label  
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
| Exactamente 1 nodo END | `PolicyGraphValidatorService` | Publicación |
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
| POST | `/api/v1/ai/diagram-commands` | Proxy AI para comandos de diagrama | Admin |
| GET | `/api/v1/departments` | Listar departamentos | Admin/Funcionario |
