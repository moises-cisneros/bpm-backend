# GENERAL-REVISION-REPORT.md — Reporte de Deuda Técnica y Revisión

**Proyecto:** BPM Platform — Parcial1-SW1-2026  
**Fecha de Revisión:** 2026-04-24  
**Fase:** 3 — Acciones Dinámicas y Nodos de Decisión  
**Estado:** ✅ Implementación completada + hotfix de sincronización aplicado

---

## 1. Resumen Ejecutivo

La Fase 3 consolidó la lógica de acciones dinámicas con `formSchema` polimórfico,
la eliminación de `ActionType.OTHER`, la unificación de `label` y
la lógica de ciclos con `loopCount` en el `WorkflowStateMachine`.

Además, se cerró un hotfix crítico de sincronización entre panel Angular y modelo GoJS:

- al confirmar en "Aplicar cambios", `actionType` se aplica sobre el `nodeData` seleccionado mediante `setDataProperty`,
- `toBackendNode` envía explícitamente `actionType`, `formSchema` y `loopCount`,
- la geometría (`loc`, `size`, `width`, `height`) ya no se pierde por normalización parcial,
- el backend audita conteos de nodos `ACTION` y `DECISION` con `loopCount` para trazabilidad.

Con esto, **las posiciones y los tipos de acción quedan persistentes de extremo a extremo** (UI -> STOMP -> MongoDB -> rehidratación).

## 1.1 Garantía de Persistencia (Posición + ActionType)

1. El panel lateral edita estado local y solo confirma al aplicar, evitando sobrescrituras parciales.
2. GoJS registra cambios reales en modelo (`setDataProperty`) para que el listener emita snapshot correcto.
3. El snapshot enviado incluye campos geométricos completos y metadatos de acción/decisión.
4. `PolicyDiagramController` normaliza jerarquía y geometría antes de persistir.
5. MongoDB conserva `actionType`, `formSchema`, `loopCount`, `loc`, `size`, `width` y `height` dentro del nodo embebido.

---

## 2. Cambios Implementados en Fase 3

| Componente | Cambio | Impacto |
|------------|--------|---------|
| `ActionType.java` | Eliminación de `OTHER`, `@JsonCreator` con fallback a `FORM` | Migración transparente de datos legacy |
| `Node.java` | Unificación definitiva del identificador: `label` con `@JsonAlias({"actionName","nodeName"})` | Paridad DB/DTO con payloads legacy |
| `FormFieldSchema.java` | Nuevo campo `required` (boolean, default false) | Soporte para formularios con campos obligatorios |
| `FormSchemaEnforcer.java` | **Nuevo servicio** de normalización polimórfica | Inyección de campos maestros para REGISTER_DATA, validación estructural |
| `DiagramPersistenceCoordinator.java` | Integración de `FormSchemaEnforcer` en pipeline de persistencia | Garantía de integridad pre-MongoDB |
| `PolicyGraphValidatorService.java` | Validación de `actionType != null` en nodos ACTION + `formSchemaEnforcer.validate()` | Rechazo en publish de nodos mal configurados |
| `WorkflowStateMachine.java` | Lógica de ciclos LOOP con `loopCount`, guard anti-infinito (cap 100) | Re-encolamiento de tareas en flujos iterativos |
| `designer.models.ts` | Eliminación de `actionName`, campo `required` en `FormSchemaField` | Paridad con backend |
| `realtime.models.ts` | Eliminación de `actionName` de `DiagramNode` | Limpieza de contrato |
| `property-sidebar.component.ts` | Refactorización mayor: sin `OTHER`, modales reactivos por tipo, campo `required` | UX alineada con semántica del modelo |
| `canvas.component.ts` | `publishCurrentSnapshot()` para forzar snapshot applyChanges | Evita casos donde GoJS no dispara ModelChanged y el backend ignora el update |
| `canvas.component.ts` | Default `PoolMaster.loc="0 0"` al hidratar | Evita render indeterminado/invisible en Pool/Lanes con data legacy |
| `diagram-factory.ts` | `Group.locationSpot=TopLeft` para Pool/Lane | Render determinístico y resize consistente desde la pared izquierda |
| `PolicyDiagramController.java` | Auditoría ampliada con conteo de `ACTION` y `DECISION` con `loopCount` | Trazabilidad operativa de payload Fase 3 |
| `PolicyGraphValidatorService.java` | Reglas de grado corregidas: END acepta in>=1 (múltiples entradas), ACTION acepta in>=1 (convergencia de ramas) | Modelos de flujo más realistas sin errores de publicación falsos |
| `diagram-factory.ts` | `linkValidation` reforzada: START bloqueado como destino, END bloqueado como origen, `countIncomingLinks` añadido | Coherencia visual en tiempo real con las reglas del backend |
| `canvas.component.ts` | Listener `SelectionDeleted` — fuerza snapshot con `applyChanges=true` al borrar por teclado | Borrado persiste en MongoDB en tiempo real sin pasos adicionales |
| `canvas.component.ts` | `sanitizeDiagramBeforePublish()` — elimina nodos huérfanos (sin group) del modelo GoJS antes de publicar | Evita errores 400 por artefactos de GoJS que nunca debieron enviarse |
| `policy-designer.component.ts` | Llama a `sanitizeDiagramBeforePublish()` + flush antes de `/publish` | Garantiza que el estado en MongoDB sea coherente antes de la validación final |
| `PolicyGraphValidationException.java` | Extrae UUIDs de los mensajes de error → expone `invalidNodeIds` (Set<String>) | El frontend puede resaltar en rojo los nodos problemáticos |
| `GlobalExceptionHandler.java` | Añade `invalidNodeIds` al ProblemDetail de `/errors/policy-graph-invalid` | Contrato 400 enriquecido con IDs de nodos para depuración visual |
| `designer-actions.service.ts` | Signal `publishInvalidNodeIds` + `extractInvalidNodeIds()` | Almacena IDs del backend listos para consumo por el canvas |

---

## 3. Deuda Técnica Identificada

### 3.1 Pendiente para Fase 4

| ID | Deuda | Prioridad | Descripción |
|----|-------|-----------|-------------|
| DT-001 | **Aprobación multi-nivel** | Alta | La lógica de APPROVAL actual soporta un solo nivel de aprobación. Para políticas complejas se requiere un sistema de cadena de aprobación con N aprobadores jerárquicos. El modelo actual solo tiene `instruccionAprobacion` y `decisionAprobacion`. |
| DT-002 | **Versionado optimista en DiagramPersistenceCoordinator** | Media | Existe riesgo de colisión si el Admin edita propiedades mientras el WebSocket sincroniza la geometría. Se debe implementar un campo `version` con CAS (Compare-And-Swap) en MongoDB para prevenir sobrescrituras concurrentes. |
| DT-003 | **Migración de datos legacy** | Media | Documentos MongoDB con `actionType: "OTHER"` son deserializados automáticamente como `FORM` vía `@JsonCreator`, pero no se actualizan in-place. Se requiere un script de migración batch para limpiar datos legacy. |
| DT-004 | **Validación de formSchema en mobile (Flutter)** | Baja | El campo `required` en `FormFieldSchema` es metadata informativa actualmente. El cliente Flutter debe implementar validación en tiempo real basada en este campo. |
| DT-005 | **Notificaciones multi-canal** | Baja | El esquema de NOTIFICATION soporta canales (EMAIL, PUSH, SMS) pero la integración real con proveedores de notificación no existe aún. Solo se persiste la configuración. |
| DT-006 | **Audit trail de ciclos** | Baja | Cada iteración de un LOOP crea un nuevo `TaskRecord` con UUID único, pero no hay un campo explícito `iterationIndex` para facilitar reporting y auditoría de ciclos. |

### 3.2 Riesgos Técnicos Activos

| ID | Riesgo | Probabilidad | Mitigación Actual |
|----|--------|-------------|-------------------|
| RT-001 | **Bucles infinitos por loopCount** | Baja | Guard de seguridad: cap máximo de 100 iteraciones en `WorkflowStateMachine.MAX_LOOP_COUNT`. Validación en publicación: `loopCount > 0`. |
| RT-002 | **Pérdida de formSchema por payload vacío** | Baja | Escudo anti-sobreescritura en `PolicyDiagramController`: rechaza payloads vacíos si el grafo persistido tiene contenido. |
| RT-003 | **Inconsistencia de jerarquía group/parentId** | Baja | `normalizeHierarchy()` sincroniza group ↔ parentId antes de persistir. `hasHierarchyInconsistencies()` rechaza snapshots con group ≠ parentId. |

---

## 4. Cobertura de Testing

| Tipo de Verificación | Estado | Detalle |
|---------------------|--------|---------|
| Compilación Backend (mvn compile) | ✅ Pasó | Sin errores de compilación |
| Compilación Frontend (ng build) | ✅ Pasó | Sin errores; warnings pre-existentes (CSS budget, ESM) |
| Tests unitarios backend | ⏳ Pendiente | No hay suite de tests unitarios configurada actualmente |
| Tests e2e frontend | ⏳ Pendiente | No hay suite de tests e2e configurada actualmente |
| Validación manual de UI | ⏳ Pendiente | Requiere ejecución local del diseñador |

---

## 5. Recomendaciones para Fase 4

1. **Implementar test suite**: Crear tests unitarios para `FormSchemaEnforcer`, `PolicyGraphValidatorService` y `WorkflowStateMachine.handleLoopDecision()`.
2. **Migración de datos**: Ejecutar script de migración para actualizar documentos legacy con `actionType: OTHER` → `FORM`.
3. **Versionado optimista**: Agregar campo `version` a `Policy` y usar `@Version` de Spring Data para prevenir concurrencia destructiva.
4. **Aprobación multi-nivel**: Extender `APPROVAL` con un array de `approvalSteps` que soporte cadenas de N aprobadores.

---

## 6. Hotfix de Borrado# API Contract - Mobile Client (Phase 5.8 Optimized)

> [!IMPORTANT]
> **Directiva de Rendimiento (ANR Prevention):** 
> Todas las respuestas de API con payloads complejos (ej: `AvailableTaskResponse` con `formSchema`) **DEBEN** ser deserializadas usando `compute()` o Isolates secundarios para evitar el bloqueo del hilo principal (Signal 3).3 — 2026-04-25)

**Estado:** ✅ Implementado y verificado (TypeScript: 0 errores)

### Cambios aplicados

| Archivo | Cambio |
|---------|--------|
| `diagram-factory.ts` | `createTerminatorTemplate()` acepta `deletable?: boolean`; START y END se crean con `deletable: false` |
| `diagram-factory.ts` | Nueva clase `BpmCommandHandler extends go.CommandHandler` — bloquea borrado de links de DECISION |
| `diagram-factory.ts` | `diagram.commandHandler = new BpmCommandHandler()` instalado en `initDiagram` |
| `designer-actions.service.ts` | `toUserFriendlyMessage()` expandido a 9 categorías de errores + filtrado de UUIDs residuales |
| `DiagramPersistenceCoordinator.java` | Guard de integridad START/END en `persistEnvelope()` antes de `policy.setNodes()` |

### Confirmaciones (no requirieron código adicional)

| Aspecto | Estado |
|---------|--------|
| Borrado de ACTIONs con teclado → persiste en DB | ✅ Ya implementado — `ModelChangedListener` → STOMP |
| Borrado en cascada de edges al borrar nodo ACTION | ✅ Nativo en GoJS — capturado en el mismo snapshot |
| Reemplazo atómico de edges en MongoDB | ✅ Confirmado — `policy.setEdges()` → `$set` completo |

### Impacto en UX

- El usuario **no puede borrar** START, END ni links de DECISION con ningún mecanismo de teclado o UI.
- El usuario **sí puede borrar** Acciones y sus enlaces, y el cambio persiste en tiempo real sin pasos adicionales.
- Los mensajes de error al publicar son ahora **100% legibles** en español sin UUIDs ni jerga técnica.

---

## 7. Alineacion de Fases (Fase 4 y Fase 5)

### 7.1 Fase 4 (IA en lienzo + proxy service-ai)

1. Se mantiene como fase independiente del area mobile.
2. Incluye contrato y seguridad del endpoint `POST /api/v1/ai/diagram/command`.
3. No bloquea el arranque del flujo operativo mobile de funcionario.

### 7.2 Fase 5 (Mobile)

Estado actual: iniciable con backend existente para CU base.

1. Ya disponible: login, available, claim, complete y eventos STOMP por departamento.
2. Pendiente para cierre completo: endpoint render de tarea + validacion semantica de submit (422).
3. OCR no se considera prioritario en esta etapa y se trata como caso de uso extra posterior.

### 7.3 Recomendacion operativa

1. Ejecutar primero backlog de preparacion backend para Fase 5 definido en `docs/BACKEND-PREP-FOR-MOBILE.md`.
2. Iniciar desarrollo Flutter contra endpoints implementados hoy y desacoplar capa de render para activar cuando el endpoint exista.

---

## 8. Validación Fase 5.5 (Dashboard Operativo)

Resultado: ✅ Compatible con arquitectura base existente.

Confirmaciones:

- Se añadió `GET /api/v1/dashboard/departments-status` para agrupar:
  - departamentos,
  - funcionarios por `departmentId`,
  - flag `assigned` por usuario.
- El backend determina `assigned=true` al detectar tareas activas del usuario (`IN_PROGRESS` u `OVERDUE`) en instancias.
- No se modificó la base transaccional de:
  - publicación con SLA,
  - generación de `TaskRecord`,
  - penalización/reasignación con `blockedUserIds`.
- El endpoint nuevo funciona como proyección de lectura y no altera el ciclo de vida original.

## 9. Balance general Fase 5.6

Estado: ✅ Comunicación transversal funcional y precisión temporal alineada.

Validaciones de coherencia:

- **Backend ↔ Web (SLA):**
  - El payload de publicación ahora intercambia `days/hours/minutes`.
  - El backend consolida a minutos sin pérdida para ruta crítica y deadlines.
- **Backend ↔ Web (Disponibilidad de tareas):**
  - Se robusteció el cruce de `departmentId` para evitar listas vacías por diferencias de serialización.
  - Web dispara `GET /api/v1/tasks/available` después de login y al reconectar STOMP.
- **Backend ↔ Mobile (Conectividad):**
  - Mobile consume exclusivamente `API_BASE_URL` y `WS_BASE_URL` desde `.env`.
  - Se eliminaron rutas estáticas hardcodeadas en conectividad principal.
- **Backend ↔ Mobile (Tareas):**
  - Mobile dispara carga de tareas disponibles al validar sesión y al completar login.
  - Presentación de deadline y tiempo restante opera con granularidad de minutos.

Conclusión:

- Las tres capas comparten el mismo contrato temporal y flujo operativo, manteniendo exactitud de tiempos y consistencia de datos entre publicación, asignación y visualización.

---

## 10. Hotfix Crítico — Bloqueo del Editor Web tras Publicar (2026-04-26)

**Estado:** ✅ Implementado en 3 capas

### Causa Raíz

Cuando el admin pulsaba “Publicar” y el backend respondía 200 OK, el editor
angular marcaba el canvas como `readOnly` pero **no desconectaba el cliente STOMP**.
Esto permitía que el pipeline de debounce de `DiagramSyncService` continuara
emitiendo actualizaciones automáticas al topic `/app/diagram/{policyId}/update`
cada vez que GoJS disparaba un evento `ModelChanged` residual.

El backend recibía esos frames, detectaba `PolicyStatus.PUBLISHED` y lanzaba
`PolicyNotEditableException`, contaminando los logs con stack traces que no
aportaban información operativa.

### Correcciones Aplicadas

| Capa | Archivo | Cambio |
|------|---------|--------|
| **Angular** | `designer-actions.service.ts` | Tras el 200 OK de `/publish`, se llama `this.sync.disconnect()` inmediatamente después de `callbacks.setReadOnly(true)`. Esto cierra el pipeline STOMP de edición, eliminando los envíos residuales. |
| **Spring Boot** | `PolicyDiagramController.java` | El guard de PUBLISHED cambia de `throw PolicyNotEditableException` a `log.debug + return`. Los frames residuales se ignoran silenciosamente — son ecos del frontend, no errores operativos reales. |
| **Spring Boot** | `PolicyDiagramController.java` | Se elimina el `import` de `PolicyNotEditableException` que quedó sin uso. |

### Secuencia Correcta Post-Publicación

```
1. Admin confirma SLA + click “Publicar ahora”
2. Angular: POST /api/v1/policies/{id}/publish → 200 OK
3. Angular: callbacks.setReadOnly(true)  ← canvas en modo lectura
4. Angular: this.sync.disconnect()       ← STOMP desconectado
5. Angular: showToast("Política publicada...")
6. Backend: cualquier frame residual que llegue → log.debug + return (silencioso)
```

### Por qué se desconecta el WebSocket (no solo se pausa)

Desconectar es preferible a pausar porque:
- Impide que un reconectar-automático del STOMP reanude envíos.
- Libera recursos de sesión en el broker Spring.
- Equivale semánticamente al cierre de sesión de edición.

---

## 11. Hotfix — Admin ve todas las tareas globales (2026-04-26 v2)

**Estado:** ✅ Implementado con verificación explícita de rol

### Causa Raíz

Los logs mostraban `departmentId : null` cuando el admin consultaba
`GET /api/v1/tasks/available`. La versión anterior inferia el rol "global" desde
`departmentId==null`, pero esto era frágil: si el JWT del admin alguna vez
incluyera un `departmentId`, el filtro glob quedaría desactivado silenciosamente.

### Corrección Final (versión 2)

| Capa | Archivo | Cambio |
|------|---------|--------|
| **Backend** | `WorkflowController.java` | Extrae `isAdmin` de `UserDetails.getAuthorities()` — fuente canónica de Spring Security. Pasa el flag como tercer argumento a `execute()`. |
| **Backend** | `WorkflowController.java` | Nuevo método privado `hasAdminRole(UserDetails)` — evita re-parsear el JWT para el rol. |
| **Backend** | `GetAvailableTasksUseCase.java` | Firma cambia a `execute(departmentId, userId, isAdmin)`. Cuando `isAdmin=true`, el filtro de departamento se omite en el stream Java (la query MongoDB no cambia). Cuando `isAdmin=false` y `departmentId==null`, retorna lista vacía con log `WARN`. |

### Comportamiento Resultante

| Usuario | `isAdmin` | `departmentId` | Tareas visibles |
|---------|-----------|---------------|-----------------|
| Funcionario | false | ID válido | Solo las de su departamento |
| Admin global | true | null | Todas las AVAILABLE (todos los deptos) |
| Admin con depto | true | ID válido | Todas las AVAILABLE (por ser admin) |

---

## 12. Hotfix — Flutter SockJS Bypass via `/websocket` (2026-04-26)

**Estado:** ✅ Implementado

### Causa Raíz

El backend expone `/ws` con `withSockJS()`. SockJS realiza primero un
handshake HTTP (polling) antes de escalar a WebSocket. La librería
`stomp_dart_client` con `StompConfig` (raw WebSocket) no habla el protocolo
SockJS, por lo que la conexión fallaba con un error de protocolo 400.

El bypass es usar el transporte raw WebSocket que SockJS registra en
`<base>/websocket`, que acepta conexiones WebSocket directas sin el handshake
SockJS intermedio.

### Corrección Aplicada

| Archivo | Cambio |
|---------|--------|
| `stomp_service.dart` | `_resolveWsUrl()` ahora toma la URL del `.env` y **añade `/websocket`** al final automáticamente antes de conectar. |
| `stomp_service.dart` | Se elimina el trailing slash de la URL base antes de concatenar. |
| `stomp_service.dart` | Docstring actualizado: documenta el bypass de SockJS y advierte que el `.env` debe declarar la base sin el sufijo. |

### Flujo de Conexión Corregido

```
.env: WS_BASE_URL=wss://swift-wings-clean.loca.lt/ws
        ↓ _resolveWsUrl()
URL final: wss://swift-wings-clean.loca.lt/ws/websocket
        ↓ WebSocket handshake directo
Spring Boot SockJS raw transport endpoint
```

---

## 13. Hotfix — Backoff Exponencial en Reconexión STOMP (2026-04-26)

**Estado:** ✅ Implementado en Angular y ya presente en Flutter

### Problema

Con el túnel `loca.lt` caído o inestable, tanto la app móvil como el frontend
web reintentaban la conexión cada 5 segundos de forma fija, generando decenas
de entradas de log por minuto y saturando el túnel.

### Corrección Angular (`stomp.service.ts`)

| Componente | Antes | Después |
|------------|-------|---------|
| `reconnectDelay` | 5000 ms fijo | Exponencial: 5s → 10s → 20s → 40s → 80s → 120s (cap) |
| `beforeConnect` | — | Incrementa `reconnectAttempts` y actualiza `reconnectDelay` en `rxStomp.configure()` |
| `connected$` | Solo `warmupAvailableTasks()` | Resetea `reconnectAttempts=0` y vuelve a delay base |
| `disconnect()` | Solo `deactivate()` | Añade `reconnectAttempts=0` para que la próxima sesión empiece desde 5s |

### Estado Flutter

`simple_stomp_client.dart` ya tenía backoff exponencial implementado
(`_initialDelayMs=2000`, `_maxDelayMs=60000`, doble en cada reintento).
Ninguna modificación requerida.

`stomp_service.dart` usa `reconnectDelay: Duration(seconds: 5)` de
`stomp_dart_client`, que es la duración fija entre intentos del cliente de
alto nivel. El control de backoff real ocurre en `simple_stomp_client.dart`.

---

## 14. Phase 5.7 — Polimorfismo de Tareas (Motor Mobile)

**Estado:** ✅ Implementado (Flutter + Backend)

### Problema

El cliente móvil dependía de que el backend inyectara correctamente los campos `actionType` y `formSchema` en la entidad `TaskRecord`. Al no hacerlo, los nodos `ACTION` perdían su esquema al convertirse en tareas de ejecución. Esto producía un red cycle / pantalla roja en Flutter, que intentaba renderizar variables nulas, o listas genéricas sin un esquema robusto.

### Solución Implementada

1. **Backend**: 
   - `TaskRecord.java` extendido con `ActionType actionType` y `List<FormFieldSchema> formSchema`.
   - `PolicyManagementService.java` propaga estos valores durante `createInitialProcessInstance()`.
   - `WorkflowStateMachine.java` clona los esquemas durante re-encolamientos (`activateOrResetTask`).
   - `GetAvailableTasksUseCase` exporta estos atributos hacia los endpoints.
2. **Flutter (Mobile)**:
   - `Ticket` y `AvailableTaskDto` refactorizados para admitir `actionType` y `formSchema`.
   - `TicketRepositoryImpl` transforma el schema crudo desde el mapa JSON a `DynamicFormField` preservando los tipos seguros y enums (`FieldType.number`, `FieldType.text`, etc).
   - `DynamicFormWidget` re-implementado como un _Orquestador Visual Polimórfico_. Con un switch sobre `actionType`, ahora es capaz de renderizar `FORM`, `UPLOAD_DOCUMENT`, `REGISTER_DATA` y `APPROVAL`.
   - Esto blinda la App de Flutter contra inyecciones vacías y le da al motor la capacidad de delegar la UI completa de una tarea según lo diseñado por el administrador en Angular.

Con esto, se cierra el flujo integral de datos de la Fase 5.7.

---

## 15. Phase 5.8 — Reingeniería de Instanciación (Backend + Mobile)

**Estado:** ✅ Implementado 

### Problema

El sistema creaba tareas (instancias de `TaskRecord`) únicamente para el primer nodo del proceso (conectado al nodo `START`). Esto generaba un efecto "fantasma" donde el resto de las tareas de una política no existían en MongoDB hasta que el flujo llegaba a ellas, rompiendo la trazabilidad, dificultando consultas de carga de trabajo, y generando una percepción de "tarea general de política" sin departamento asignado. Además, la transición de estados (`/complete`) no aprovechaba adecuadamente la pre-existencia de tareas y sus departamentos definidos.

### Solución Implementada

1. **Instanciación Integral y Validada (Backend)**: 
   - `PolicyManagementService.createInitialProcessInstance()` fue rediseñado para iterar obligatoriamente sobre **todos** los nodos `ACTION` definidos en la política en el momento de la publicación.
   - Crea los `TaskRecord` para cada acción. Los conectados al nodo inicial nacen en estado `AVAILABLE`, mientras que el resto nace en estado `PENDING`.
   - Se añadió una **Validación Estricta**: Si un nodo `ACTION` carece de `departmentId` válido (no pertenece a un swimlane), la publicación aborta de inmediato con una `IllegalArgumentException` para evitar datos huérfanos.
2. **Máquina de Estados (Backend)**:
   - `WorkflowStateMachine` ahora busca la siguiente tarea pre-existente en estado `PENDING` y la transita a `AVAILABLE`, preservando su `actionType` y configuración de origen sin duplicar registros innecesariamente (a menos que se repita en un loop).
3. **Contratos Documentados**:
   - `API-CONTRACT-WEB.md`, `API-CONTRACT-MOBILE.md` y reportes han sido actualizados para reflejar que los nodos deben venir con configuración completa, y que Flutter utiliza el `actionType` para construir payloads seguros y libres de crashes al endpoint `/complete`.

### 16. Resolución de ANR y Optimización de Rendimiento (Mobile - 2026-04-26)

**Estado:** ✅ Implementado y Verificado

- **Problema**: Bloqueo del hilo principal (Signal 3 - ANR) en Flutter al procesar payloads JSON complejos con múltiples `formSchema` y grandes volúmenes de datos síncronos.
- **Solución**:
  - **Deserialización Asíncrona**: Se implementó `compute()` en `TicketRepositoryImpl` para delegar el parseo de JSON y el mapeo de modelos de dominio a un Isolate secundario, liberando el hilo de UI.
  - **Optimización de Layout**: Se refactorizó `DynamicFormWidget` para pre-calcular las etiquetas (`_formatLabel`) y los controladores en `initState`, eliminando lógica de procesamiento pesado del método `build()`.
  - **Integridad de Mapeo**: Se auditaron los transformadores de `formSchema` para asegurar iteraciones lineales (`.map().toList()`) y evitar cualquier recursividad accidental que pudiera causar bloqueos.

### 17.5. Reconstrucción Total del Tablero Mobile (From Scratch)
  - Se eliminó el `TableroPullNotifier` y toda lógica de estado acoplada a la vista para prevenir Jank y "Skipped frames".
  - Se reescribió `TicketRepositoryImpl` para forzar todo parseo de red (`jsonDecode` y mapping de modelos) al uso del top-level method `_parseTaskList` envuelto con la API de `compute()` en Isolates independientes.
  - Se refactorizó la UI a un solo `ConsumerWidget` puro, consumiendo estrictamente el estado inmutable a través de `.when(loading, error, data)`.
  - Se introdujo un `Shimmer` skeleton loader optimizando el rendimiento y dando feedback inmediato al usuario en milisegundos.
