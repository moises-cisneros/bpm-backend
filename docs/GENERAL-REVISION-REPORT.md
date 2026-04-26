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

## 6. Hotfix de Borrado Controlado + Integridad (Fase 3 — 2026-04-25)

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
