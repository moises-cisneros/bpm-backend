# ARCHITECTURE.md — Diseño del Sistema (flow-backend)

Fuente de verdad para decisiones de arquitectura. Las convenciones de código están en `CLAUDE.md`. Las reglas de comportamiento del agente están en `AGENTS.md`.

---

## 1. Modelo de Documentos en MongoDB

### 1.1 Estrategia: Embeber vs. Referenciar

| Relación                         | Estrategia                             | Motivo                                                                                 |
| -------------------------------- | -------------------------------------- | -------------------------------------------------------------------------------------- |
| `Policy` → `Node` / `Edge`       | **Embeber**                            | El grafo completo se lee y escribe junto siempre. Separarlo generaría N+1.             |
| `ProcessInstance` → `TaskRecord` | **Embeber**                            | El historial de tareas de un ticket es exclusivo de esa instancia.                     |
| `TaskRecord` → `Policy`          | **Referenciar** (`policyId: String`)   | La política puede cambiar de versión; la instancia solo necesita el ID para auditoría. |
| `TaskRecord` → `SystemUser`      | **Referenciar** (`assigneeId: String`) | Los usuarios son un agregado independiente.                                            |

### 1.2 Documento `Policy`

El grafo (nodos y aristas) se embebe completamente. Un nodo de tipo Swimlane usa `parentId` auto-referencial para representar la Calle de departamento (ver estructura en `CLAUDE.md §3` para la ubicación de la clase).

```json
{
  "_id": "ObjectId",
  "name": "Instalar Medidor",
  "status": "DRAFT | PUBLISHED",
  "hostAdminId": "userId",
  "version": 1,
  "nodes": [
    {
      "id": "uuid",
      "type": "SWIMLANE | START | END | ACTION | DECISION",
      "departmentName": "Medición",
      "parentId": "uuid-swimlane | null",
      "label": "Inspección en campo",
      "formSchema": [],
      "prerequisites": {
        "mode": "ALL | ANY",
        "nodeIds": ["uuid-A", "uuid-B"]
      }
    }
  ],
  "edges": [
    {
      "id": "uuid",
      "sourceNodeId": "uuid",
      "targetNodeId": "uuid",
      "condition": "approved:eq:true | null"
    }
  ]
}
```

**Regla**: Solo el `hostAdminId` puede cambiar `status` de `DRAFT` a `PUBLISHED`. En `DRAFT`, cualquier admin con acceso puede editar el grafo. Un documento `PUBLISHED` es inmutable; los cambios crean una nueva versión.

### 1.3 Documento `ProcessInstance`

```json
{
  "_id": "ObjectId",
  "policyId": "String",
  "policyVersion": 1,
  "clientName": "String",
  "status": "ACTIVE | COMPLETED | CANCELLED",
  "createdAt": "ISODate",
  "taskRecords": [
    {
      "id": "uuid",
      "nodeId": "uuid",
      "departmentName": "Medición",
      "status": "PENDING | AVAILABLE | IN_PROGRESS | COMPLETED | SKIPPED",
      "assigneeId": "String | null",
      "formData": {},
      "startedAt": "ISODate | null",
      "completedAt": "ISODate | null"
    }
  ]
}
```

`departmentName` en `TaskRecord` se copia desde el nodo Swimlane padre al crear la instancia. Esto desacopla el tablero del funcionario del grafo de la política y permite queries directas sin join.

---

## 2. WebSockets (STOMP) — Canales y Estrategia

### 2.1 Configuración de Endpoints

```java
// shared/config/WebSocketConfig.java
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns("*").withSockJS()
    }
}
```

### 2.2 Canal 1: Colaboración en el Diagrama `/topic/diagram/{policyId}`

Permite que múltiples admins editen el grafo de una política `DRAFT` simultáneamente y vean los cambios en tiempo real.

- **Emisor**: `PolicyDiagramController` (`@MessageMapping("/diagram/{policyId}/update")`).
- **Receptor**: Todos los admins suscritos al canal de esa política.
- **Payload emitido**: el documento `nodes` + `edges` completo (snapshot del grafo).
- **Restricción**: El servidor valida que el emisor tenga acceso a la política antes de hacer broadcast. Si `status == PUBLISHED`, rechazar con error STOMP.

```
Cliente Admin A  →  /app/diagram/{id}/update  →  Server
Server           →  /topic/diagram/{id}        →  Todos los admins suscritos
```

### 2.3 Canal 2: Tablero de Funcionarios `/topic/tickets/{departmentName}`

Notifica a los funcionarios de un departamento cuando una nueva tarea queda disponible para adopción (modelo Pull).

- **Emisor**: `WorkflowStateMachine` al liberar una tarea (ver §3).
- **Receptor**: Todos los funcionarios suscritos al canal de su departamento.
- **Payload emitido**: `{ instanceId, taskId, clientName, policyName, availableAt }`.
- **El funcionario NO recibe la tarea automáticamente**: solo recibe la notificación. La autoasignación es una acción REST posterior (`POST /api/v1/tasks/{taskId}/claim`).

```
WorkflowStateMachine  →  SimpMessagingTemplate  →  /topic/tickets/{deptName}
```

### 2.4 Autenticación del Handshake

El token JWT se valida en el `HandshakeInterceptor`. Si el token es inválido, la conexión se rechaza antes de que el cliente pueda suscribirse a cualquier canal.

---

## 3. Máquina de Estados — Evaluación de Prerrequisitos y Liberación de Tareas

### 3.1 Flujo al Completar una Tarea

Cuando un funcionario completa una `TaskRecord`, la Máquina de Estados ejecuta este algoritmo:

```
completeTask(instanceId, taskId, formData)
  1. Marcar TaskRecord como COMPLETED (completedAt = now, formData = input)
  2. Encontrar todos los Edge cuyo sourceNodeId == taskId
  3. Para cada Edge:
     a. Evaluar su condición contra el formData (ver §3.2)
     b. Si la condición pasa, obtener el nodo destino (targetNode)
  4. Para cada targetNode elegible:
     a. Verificar si todos sus prerrequisitos están COMPLETED
        - Si mode == "ALL": todos los nodeIds deben estar COMPLETED
        - Si mode == "ANY": al menos uno debe estar COMPLETED
     b. Si la verificación pasa → cambiar TaskRecord del targetNode a AVAILABLE
     c. Emitir evento WebSocket al canal del departamento del targetNode
  5. Verificar si todos los TaskRecord están COMPLETED o SKIPPED
     → Si sí: marcar ProcessInstance.status = COMPLETED
```

### 3.2 Evaluación de Condiciones en Edges

El campo `condition` de un Edge es un string con el formato `fieldId:operator:value`. El evaluador vive en `workflow/domain/statemachine/ConditionEvaluator.java`.

**PROHIBIDO** usar `eval()` o reflexión dinámica. El evaluador es un `switch` explícito:

```java
public boolean evaluate(String condition, Map<String, Object> formData) {
    if (condition == null || condition.isBlank()) return true;
    String[] parts = condition.split(":");
    String field = parts[0], operator = parts[1], expected = parts[2];
    Object actual = formData.get(field);
    return switch (operator) {
        case "eq"  -> String.valueOf(actual).equals(expected);
        case "neq" -> !String.valueOf(actual).equals(expected);
        case "gt"  -> Double.parseDouble(String.valueOf(actual)) > Double.parseDouble(expected);
        case "lt"  -> Double.parseDouble(String.valueOf(actual)) < Double.parseDouble(expected);
        default    -> false;
    };
}
```

### 3.3 Manejo de Ciclos Iterativos

Un nodo puede tener un Edge que apunte a un nodo anterior (ciclo). El estado `TaskRecord` de ese nodo anterior debe resetear a `AVAILABLE` al activarse de nuevo. El `instanceId` del `ProcessInstance` no cambia; se crea un nuevo `TaskRecord` con un nuevo `id` para preservar el historial de la iteración anterior.

### 3.4 Modelo Pull para Autoasignación

Una tarea en estado `AVAILABLE` es visible para todos los funcionarios del departamento. La asignación se hace con:

```
POST /api/v1/tasks/{taskId}/claim
```

El servidor valida atómicamente (con operación `findAndModify` de MongoDB) que:

1. La tarea sigue en `AVAILABLE` (no fue tomada por otro funcionario en paralelo).
2. El `departmentName` del reclamante coincide con el de la tarea.

Si la validación falla, retornar `409 Conflict`.

---

## 5. Proxy de Inteligencia Artificial (CU-06)

### 5.1 Responsabilidad del `AiProxyController`

`AiProxyController` es el único punto de entrada del frontend para interactuar con el microservicio IA. Angular nunca conoce la URL de FastAPI. El controller intercepta la petición, ejecuta las tres capas de seguridad del §2, e inyecta el `X-Internal-Token` antes de reenviar.

```
POST /api/v1/ai/diagram/command          ← Angular llama aquí
  → JwtAuthenticationFilter              (Capa 1: JWT válido)
  → @PreAuthorize("hasRole('ADMIN')")    (Capa 2: rol)
  → AiProxyService.validateHostAdmin()   (Capa 3: hostAdminId de la política)
  → WebClient → POST http://ai-service:8000/diagram/command
       Header: X-Internal-Token: ${ai.internal-secret}
  ← DiagramCommandResponse
  → AiProxyController retorna al frontend
  → (Opcional) Publica en /topic/diagram/{policyId} vía STOMP
     para que todos los admins conectados vean el cambio en tiempo real
```

### 5.2 Estructura de Clases

```
ai/
├── AiProxyController.java     # @RestController — recibe del frontend, delega al service
├── AiProxyService.java        # Validación hostAdminId + llamada WebClient a FastAPI
├── dto/
│   ├── DiagramCommandRequest.java   # prompt, policyId, currentDiagramJson, availableDepartments
│   └── DiagramCommandResponse.java  # commands[], explanation
└── config/
    └── WebClientConfig.java         # Bean WebClient con base-url del ai-service
```

### 5.3 `WebClientConfig`

```java
// ai/config/WebClientConfig.java
@Configuration
public class WebClientConfig {
    @Value("${ai.service.base-url}")   // http://ai-service:8000 en producción
    private String aiBaseUrl;

    @Bean
    public WebClient aiWebClient() {
        return WebClient.builder()
            .baseUrl(aiBaseUrl)
            .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
            .build();
    }
}
```

### 5.4 Inyección de `available_departments`

Spring Boot no delega en FastAPI la resolución de departamentos válidos. Antes de reenviar el prompt, `AiProxyService` consulta MongoDB y construye la lista de departamentos reales de la política, inyectándola en el body de la petición hacia FastAPI. Esto garantiza que el LLM solo genere nodos con `department_id` verídicos.

```java
public Mono<DiagramCommandResponse> generateDiagramCommand(
        String policyId, String prompt, Authentication auth) {

    Policy policy = policyRepo.findById(policyId)
        .orElseThrow(() -> new NotFoundException("Policy " + policyId));

    if (!policy.getHostAdminId().equals(auth.getName()))
        throw new AccessDeniedException("Solo el host admin puede enviar prompts");

    // Extraer departamentos reales de los nodos Swimlane de la política
    List<DepartmentDto> departments = policy.getNodes().stream()
        .filter(n -> n.getType() == NodeType.SWIMLANE)
        .map(n -> new DepartmentDto(n.getId(), n.getDepartmentName()))
        .toList();

    DiagramCommandRequest request = DiagramCommandRequest.builder()
        .prompt(prompt)
        .policyId(policyId)
        .currentDiagramJson(policy.toGraphJson())
        .availableDepartments(departments)   // ← inyectado por Spring, no por el frontend
        .build();

    return aiWebClient.post()
        .uri("/diagram/command")
        .header("X-Internal-Token", internalSecret)
        .bodyValue(request)
        .retrieve()
        .bodyToMono(DiagramCommandResponse.class);
}
```

---

## 6. Módulo Analítico y KPIs (CU-08 / CU-09)

### 6.1 Fuente de Datos

Toda la analítica se calcula sobre la colección `process_instances` de MongoDB. Cada documento contiene un array embebido `task_records` con `started_at`, `completed_at`, `node_id` y `department_name`. No se requieren joins entre colecciones.

### 6.2 Endpoints REST

| Endpoint                                 | Descripción                                      |
| ---------------------------------------- | ------------------------------------------------ |
| `GET /api/v1/kpi/bottlenecks?policyId=`  | Duración promedio por nodo, ordenado descendente |
| `GET /api/v1/kpi/duration?policyId=`     | Duración total promedio del trámite completo     |
| `GET /api/v1/kpi/distribution?policyId=` | Conteo de instancias por estado                  |

Todos requieren rol `ADMINISTRADOR` via `@PreAuthorize`.

### 6.3 Agregaciones MongoDB con `MongoTemplate`

Las queries analíticas usan el pipeline de agregación de MongoDB. Viven en `kpi/infrastructure/persistence/KpiAggregationRepository.java`.

```java
// kpi/infrastructure/persistence/KpiAggregationRepository.java
@Repository
@RequiredArgsConstructor
public class KpiAggregationRepository {
    private final MongoTemplate mongo;

    public List<NodeDurationKpi> getAverageDurationByNode(String policyId) {
        return mongo.aggregate(
            Aggregation.newAggregation(
                // 1. Filtrar instancias de la política
                Aggregation.match(Criteria.where("policyId").is(policyId)),
                // 2. Descomponer el array de task_records en documentos individuales
                Aggregation.unwind("taskRecords"),
                // 3. Excluir tareas aún no completadas
                Aggregation.match(Criteria.where("taskRecords.completedAt").exists(true)),
                // 4. Agrupar por nodo y calcular duración promedio en minutos
                Aggregation.group("taskRecords.nodeId")
                    .first("taskRecords.departmentName").as("departmentName")
                    .avg(
                        ArithmeticOperators.Divide.valueOf(
                            DateOperators.DateDiff.diffValueOf("taskRecords.completedAt", "taskRecords.startedAt")
                        ).divideBy(60000)   // ms → minutos
                    ).as("avgDurationMinutes")
                    .count().as("totalTasks"),
                // 5. Cuellos de botella primero
                Aggregation.sort(Sort.by(Sort.Direction.DESC, "avgDurationMinutes"))
            ),
            ProcessInstance.class,
            NodeDurationKpi.class
        ).getMappedResults();
    }
}
```

### 6.4 Estructura de Clases del Módulo KPI

```
kpi/
├── domain/
│   └── model/
│       ├── NodeDurationKpi.java
│       ├── ProcessDurationKpi.java
│       └── StatusDistributionKpi.java
├── application/
│   └── usecase/
│       └── GetKpiUseCase.java
└── infrastructure/
    ├── persistence/
    │   └── KpiAggregationRepository.java
    └── web/
        └── KpiController.java
```

---

## 4. Diagrama de Secuencia — Completar Tarea y Liberar la Siguiente

```
Funcionario           WorkflowController       WorkflowStateMachine      WorkflowGateway
    |                        |                         |                       |
    |-- POST /tasks/{id}/complete (formData) -->        |                       |
    |                  [JWT válido]                     |                       |
    |                  [dept coincide]                  |                       |
    |                        |-- completeTask() ------->|                       |
    |                        |              [Marcar COMPLETED]                  |
    |                        |              [Evaluar condiciones de Edges]      |
    |                        |              [Verificar prerrequisitos]          |
    |                        |              [Liberar siguiente TaskRecord]      |
    |                        |                         |-- emitAvailable() ---->|
    |                        |                         |        [/topic/tickets/{dept}]
    |<-- 200 OK -------------                          |                       |
    |                                   Funcionarios del depto siguiente       |
    |                                                  |<--- task:available ----|
```
