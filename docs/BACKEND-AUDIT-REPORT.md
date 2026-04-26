# BACKEND-AUDIT-REPORT

Fecha: 2026-04-24
Dirigido a: Equipo Fullstack (Backend + Frontend)
Ambito: Fase 3 - Acciones Dinamicas y Nodos de Decision

## 1) Auditoria solicitada (revisión cruzada)

1. ¿El formSchema valida tipos de datos antes de guardar?

- Estado: Parcialmente resuelto con enforcement estructural.
- Evidencia:
  - `FormSchemaEnforcer` valida presencia/coherencia por `ActionType`.
  - `REGISTER_DATA` fuerza campos maestros.
  - `NOTIFICATION` ahora fuerza y normaliza `templateId` como entero positivo.
  - `PolicyGraphValidatorService` ejecuta `formSchemaEnforcer.validate()` al publicar.
- Riesgo residual:
  - En modo DRAFT, el backend normaliza estructura pero no ejecuta validacion estricta de tipado de valor por campo para todos los casos antes de persistir cada update STOMP.

1. ¿La logica SI/NO esta protegida en capa de servicio o solo en Front?

- Estado: Resuelto en ambas capas.
- Evidencia:
  - Frontend: `diagram-factory.ts` etiqueta automatico SI/NO y bloquea tercer enlace en condicionale.
  - Backend: `PolicyGraphValidatorService.validateConditionalDecisionEdges` exige exactamente dos salidas con SI y NO para publicar.
- Conclusion:
  - El frontend mejora UX, pero la regla critica esta blindada por backend en publish.

1. ¿Se elimino toda referencia a OTHER?

- Estado: Resuelto funcionalmente.
- Evidencia:
  - Enum `ActionType` no contiene `OTHER`.
  - Fallback de deserializacion mapea valores legacy/desconocidos a `FORM`.
  - Contrato web actualizado sin `OTHER`.
- Deuda:
  - Falta migracion batch en MongoDB para documentos legacy con `actionType: "OTHER"`.

## 1.1) Nota de paridad (label unificado)

- Estado: Resuelto.
- Evidencia:
  - `Node.label` acepta alias legacy `actionName` y `nodeName` vía `@JsonAlias`, unificando el identificador visual a nivel DB/DTO.
  - El frontend y el contrato móvil trabajan únicamente con `label`.

## 2) Discrepancias con contrato y cambios recomendados

1. Contrato de tipado de formSchema en runtime DRAFT

- Hallazgo:
  - El contrato documenta tipado fuerte, pero el canal colaborativo en DRAFT prioriza no romper edición y normaliza en caliente.
- Recomendacion:
  - Agregar validacion incremental opcional en STOMP para reportar errores de tipado sin bloquear edición colaborativa.

1. Seguridad de payload de funcionario

- Hallazgo:
  - La validacion de `formSchema` pertenece al diseño de politica (admin), pero se debe impedir que `ROLE_FUNCIONARIO` altere definicion de esquema en endpoints de tareas.
- Recomendacion:
  - En endpoints mobile de submit, validar solo `data/files` contra snapshot de politica activa y rechazar payload que intente inyectar estructura de schema.

## 3) Estado actual de backend Fase 3

1. Persistencia de nodos

- Se persisten: `label`, `actionType`, `formSchema`, `decisionType`, `loopCount`, `loc`, `size`, `width`, `height`, `group`, `parentId`.

1. Ciclos LOOP

- `WorkflowStateMachine` aplica `loopCount` con guard de seguridad para evitar iteraciones infinitas.

1. Auditoria de entrada STOMP

- `PolicyDiagramController` registra conteos de ACTION y DECISION con loopCount para trazabilidad.

## 4) QA preventivo backend

1. Logica

- Riesgo: bucle infinito si `loopCount` llega inconsistente.
- Mitigacion actual: validacion `loopCount > 0` + cap de seguridad en state machine.

1. Seguridad

- Riesgo: actor no admin intentando inyectar schema por canal no autorizado.
- Mitigacion actual: rutas de diseñador protegidas con `ROLE_ADMIN`; falta reforzar validacion de submit mobile contra schema activo.

1. Carrera

- Riesgo: colision entre edicion de propiedades y sincronizacion geometrica concurrente.
- Mitigacion actual: debounce/throttle/dirty-checking; recomendado versionado optimista en Fase 4.

## 5) Auditoría de Integridad Estructural (Fase 3 — 2026-04-25)

### 5.1 Verificación de nodos obligatorios (START / END)

**Estado: IMPLEMENTADO**

- Archivo: `DiagramPersistenceCoordinator.java` — método `persistEnvelope()`
- Lógica: antes de sobrescribir nodos/edges en MongoDB, se verifica que el payload contenga al menos un nodo con `type=START` y uno con `type=END`.
- Si alguno falta → log `[DIAGRAM INTEGRITY]` y retorno sin persistir (no se lanza excepción para no interrumpir el canal WebSocket).
- Esta verificación actúa como **última línea de defensa** complementaria a la protección `deletable: false` en el frontend.

```
[DIAGRAM INTEGRITY] Payload rechazado por integridad estructural:
falta nodo START en el diagrama. policyId='...', actor='...', incomingNodes=4, incomingEdges=3
```

### 5.2 Reemplazo atómico de edges (confirmación)

**Estado: YA IMPLEMENTADO (confirmado)**

- `policy.setEdges(envelope.edges())` reemplaza la lista completa.
- Spring Data MongoDB emite un `$set` sobre el documento completo → no existen "edges fantasma".
- Edges borrados en el frontend dejan de existir en la siguiente persistencia exitosa.

### 5.3 Protección de sesión post-cierre

**Estado: IMPLEMENTADO (previo)**

- `DiagramPersistenceCoordinator.clearSession(sessionId)` cancela debounces pendientes al desconectar un cliente (via `WebSocketSessionEventsListener`).
- Garantiza que snapshots incompletos de sesiones cerradas no se persistan tarde.

### 5.4 Persistencia inmediata de borrados (hotfix — 2026-04-25)

**Estado: IMPLEMENTADO**

**Problema:** Al borrar un nodo/link con teclado (Delete/Suprimir), el `ModelChangedListener` solo enviaba el snapshot con `applyChanges=false` a menos que el usuario hiciera otra acción manual. El borrado llegaba al backend pero no se persistía en MongoDB.

**Solución — Frontend (`canvas.component.ts`):**
- Añadido listener `SelectionDeleted` que fuerza `applyChanges=true` en cada borrado confirmado por GoJS.
- El pipeline es: Delete → GoJS confirma transacción → `SelectionDeleted` → `getSnapshot()` → `applyChanges=true` → STOMP → `DiagramPersistenceCoordinator` → MongoDB.

### 5.5 Enriquecimiento del ProblemDetail de publicación con IDs de nodos (hotfix — 2026-04-25)

**Estado: IMPLEMENTADO**

- `PolicyGraphValidationException` ahora extrae con regex UUID todos los IDs de nodos mencionados en los mensajes de error → `invalidNodeIds: Set<String>`.
- `GlobalExceptionHandler` expone `invalidNodeIds` en el ProblemDetail del status 400.
- El frontend recibe los IDs en `designerActions.publishInvalidNodeIds` (signal) para futura integración visual (resaltar nodos en rojo en GoJS).

**Ejemplo de ProblemDetail enriquecido:**
```json
{
  "type": "/errors/policy-graph-invalid",
  "status": 400,
  "errors": ["El nodo ACTION 'abc-123...' debe tener al menos una entrada..."],
  "invalidNodeIds": ["abc-123-..."]
}
```

### 5.6 Limpieza de nodos huérfanos antes de publicar (hotfix — 2026-04-25)

**Estado: IMPLEMENTADO — Frontend**

- `canvas.component.ts → sanitizeDiagramBeforePublish()`: elimina del modelo GoJS nodos sin `group`/`parentId` que no sean Pool/Swimlane estructurales.
- `policy-designer.component.ts`: llama a sanitize + flush + 800ms de espera antes de `/publish`.
- Esto previene errores 400 causados por artefactos de GoJS (nodos temporales que GoJS crea internamente y que nunca debieron persistirse).

## 6) Preparacion Backend para Fase 5 Mobile

### 6.1 Estado confirmado para iniciar mobile

1. Implementado: `POST /api/v1/auth/login`.
2. Implementado: `GET /api/v1/tasks/available`.
3. Implementado: `POST /api/v1/tasks/{taskId}/claim`.
4. Implementado: `PATCH /api/v1/tasks/{taskId}/complete`.
5. Implementado: STOMP `/topic/tickets/{departmentName}` con validacion de JWT y restriccion por departamento.

### 6.2 Brechas backend a cerrar para evitar errores de contrato mobile

1. Exponer endpoint de render de tarea por `taskId` para entregar `actionType + formSchema`.
2. Definir contrato canonico de submit (mantener PATCH /complete o agregar alias POST /submit sin duplicar logica).
3. Incorporar validacion semantica de submit contra schema activo para respuesta 422 consistente.

### 6.3 Alcance excluido en esta etapa

1. OCR no es prioritario para el inicio de Fase 5 y no se considera bloqueante.

### 6.4 Dependencia de fases

1. La Fase 4 (IA en lienzo + proxy) se mantiene independiente del flujo base mobile.
2. El backlog de preparacion backend mobile se documenta en `docs/BACKEND-PREP-FOR-MOBILE.md`.

## 7) Fase 5.6 — Bug "Tareas Invisibles" (departmentId Token vs Mongo)

### Causa raíz

- El filtro de `getAvailableTasks` asumía comparación directa string-to-string de `departmentId`.
- En escenarios mixtos (claims JWT serializados distinto o valores legacy tipo objeto serializado), la comparación exacta devolvía lista vacía aun con tareas `AVAILABLE`.

### Solución aplicada

- Normalización defensiva del `departmentId` antes de filtrar tareas:
  - extracción robusta desde JWT (soporta `String` y shape tipo `{"$oid":"..."}`),
  - normalización del `departmentId` almacenado en `TaskRecord` antes de comparar.
- El query base en Mongo ahora busca por `status=AVAILABLE`, y el cruce definitivo por departamento se realiza con IDs normalizados en memoria.

### Resultado esperado

- `GET /api/v1/tasks/available` vuelve a listar tareas correctas para el funcionario autenticado cuando el `departmentId` coincide semánticamente aunque su serialización difiera.

## 8) Incidente de deserialización SLA (post refinamiento 5.6)

### Síntoma

- Publicación de políticas fallaba por incompatibilidad entre payload frontend y DTO backend del SLA.
- El backend esperaba estructura anidada de SLA y el cliente enviaba/consumía minutos como valor plano.

### Causa

- Desalineación de contrato entre `PolicyPublishRequest` y el payload generado por el modal de publicación.
- La deserialización de Jackson no podía mapear consistentemente cuando el campo se enviaba en formato distinto al esperado.

### Corrección aplicada

- Se normalizó el contrato a payload plano: `slaConfiguration: { "<nodeId>": <minutes:int> }`.
- `PolicyPublishRequest` usa `Map<String, Integer>` para recepción numérica explícita.
- Se mantuvo `SlaConfiguration` con campos `Integer` y `@JsonFormat(shape = NUMBER_INT)` para compatibilidad controlada de tipado numérico.

### Resultado

- El endpoint `POST /api/v1/policies/{id}/publish` procesa SLA numérico sin errores de parseo.
- La validación de ruta crítica y creación de `TaskRecord` inicial se ejecutan con valores enteros consistentes.

## 9) Fase 5.7 — Polimorfismo de Tareas (Bug Crítico de Instanciación)

### Síntoma

- Las instancias de procesos carecían de los esquemas y tipos de acciones necesarias, provocando crashes (`null exceptions`) o bucles en el cliente móvil al intentar renderizar tareas.

### Causa

- Los `TaskRecord` se creaban con IDs y dependencias de grafos, pero no clonaban el `actionType` ni el `formSchema` del nodo `ACTION` original definido en el diagrama.

### Corrección aplicada

- Se agregó `actionType` y `formSchema` al modelo de dominio `TaskRecord`.
- `PolicyManagementService` extrae ambos datos y el `departmentId` del nodo padre y los inyecta al crear tareas iniciales.
- `WorkflowStateMachine` realiza lo mismo al encolar/iterar tareas en ciclos de `DECISION`.
- El DTO `AvailableTaskResponse` ahora emite estos valores hacia los clientes, permitiendo el renderizado polimórfico en el móvil.

## 10) Fase 5.8 — Reingeniería de Instanciación y Validación Estricta

### Síntoma
- El backend estaba creando tareas sólo para el primer nodo del proceso (vinculado a `START`), lo que impedía que se tuviera trazabilidad y mapeo de todo el workflow (las acciones restantes no se instanciaban). Esto dificultaba la asignación departamental y generaba inconsistencias de estado.

### Causa
- El motor (`PolicyManagementService.createInitialProcessInstance`) iteraba únicamente sobre los "edges" salientes del `START` node.
- No se validaba rígidamente si un nodo `ACTION` quedaba "huérfano" (sin departamento / fuera de un swimlane) antes de intentar instanciarlo, lo cual derivaba en silent fails o data incompleta.

### Corrección aplicada
- **Instanciación Polimórfica Completa**: `createInitialProcessInstance` ahora itera sobre **todos** los nodos `ACTION` de la política. Crea el `TaskRecord` mapeando estrictamente `actionType`, `formSchema` y el `departmentId`.
- **Pre-cálculo de Estados**: Las tareas vinculadas a `START` se instancian en estado `AVAILABLE`. El resto se instancian como `PENDING`. Así, toda la cadena está trazada en DB, y la `WorkflowStateMachine` simplemente activa (`AVAILABLE`) la tarea cuando el flujo lo requiere.
- **Validación Estricta**: Si un nodo `ACTION` carece de un `departmentId` válido o resoluble, la publicación aborta de inmediato con una `IllegalArgumentException` ("Error de Integridad"). No se permiten nodos huérfanos.
- **Sin fugas de memoria**: Esta instanciación anticipada no duplica entidades, ya que se anida dentro de los `taskRecords` del `ProcessInstance` único, manteniendo la integridad referencial y permitiendo validación en tiempo de diseño.
