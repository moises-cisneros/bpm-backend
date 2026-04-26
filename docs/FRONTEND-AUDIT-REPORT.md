# FRONTEND-AUDIT-REPORT

Fecha: 2026-04-24
Scope: Diseñador BPM Web (Angular + GoJS) - Fase 3

## 1) Auditoria UX/UI solicitada

1. ¿El redimensionamiento del Swimlane desplaza correctamente a sus vecinos en el modelo?

- Estado: Resuelto.
- Evidencia:
  - `LaneResizingTool` aplica redimensionamiento bidireccional.
  - En resize horizontal, se alinea ancho de todos los lanes del pool.
  - Listener `PartResized` persiste `size`, `width`, `height`, `loc` para todos los lanes afectados.
- Riesgo residual:
  - Si llega data legacy sin PoolMaster valido, el render puede degradarse. Se agrego normalizacion defensiva en hidratacion para Pool/Lane legacy.

1. ¿El modal de REGISTER_DATA bloquea edición manual de campos?

- Estado: Resuelto.
- Evidencia:
  - En `PropertySidebar`, el bloque REGISTER_DATA muestra preview inmutable y no habilita builder de campos.
  - El schema se precarga con campos maestros y se mantiene controlado por contrato.

1. ¿El estado global de Angular se sincroniza tras cerrar modal o hay fugas de memoria?

- Estado: Aceptable con riesgo bajo.
- Evidencia:
  - El modal usa señales locales (`signal`) y cierre explicito (`actionModalOpen=false`).
  - `policy-designer` usa `takeUntilDestroyed` para suscripciones principales.
- Riesgo residual:
  - Concurrencia colaborativa mantiene estrategia last-write-wins (sin reconciliacion temporal avanzada).

## 2) Hallazgos actuales y mitigacion

1. Riesgo visual de invisibilidad en Pool/Swimlanes

- Causa probable:
  - Estilos demasiado sutiles y/o data legacy de categorías (`Lane`/`Pool`) no normalizada.
- Mitigacion aplicada:
  - Refuerzo visual de `diagram-factory.ts` (fill/stroke explicitos de Pool/Lane).
  - Normalizacion defensiva de categorías legacy y PoolMaster en `canvas.component.ts`.
  - Default de `loc` para PoolMaster (`"0 0"`) + `locationSpot=TopLeft` en templates de Group para evitar render en NaN/posición indeterminada.

1. Riesgo de `actionType` no propagado en Apply

- Mitigacion aplicada:
  - `setDataProperty` sobre nodo seleccionado para garantizar que GoJS emita snapshot con cambio real.
  - `flushPendingChanges(policyId)` tras aplicar cambios desde el panel para publicar inmediatamente por STOMP.
  - El panel ahora exige validaciones mínimas y muestra estado "Cambios sin aplicar".
  - Alertas unificadas con SweetAlert2 via `AlertsService` (toasts + confirmaciones) para evitar lógica duplicada por componente.

1. Riesgo de schema ambiguo en NOTIFICATION

- Mitigacion aplicada:
  - Modal incluye `templateId` y lo serializa en `formSchema`.

## 3) Coherencia con backend

1. DECISION CONDITIONAL

- Front: SI/NO automatizado y edición manual bloqueada en labels.
- Back: publish valida exactamente SI y NO.

1. ActionType y schema

- Front: serializacion explicita de `actionType`, `formSchema`, `loopCount`.
- Back: enforcer normaliza schema por tipo y valida en publish.

## 4) Checklist operativo

1. Enviar snapshot completo (`nodes + edges`) en cada update confirmado.
2. Emitir STOMP solo con `applyChanges=true` al confirmar.
2.1 En "Aplicar cambios" del panel, publicar inmediatamente (flush) para evitar la percepción de que el cambio "no impacta".
3. Mantener `group` y `parentId` coherentes para nodos en lanes.
4. Incluir `loc`, `size`, `width`, `height` en nodos afectados por resize.
5. Exigir `decisionType` explicito y `loopCount > 0` para LOOP.
6. En NOTIFICATION, enviar `templateId` entero positivo en `formSchema`.

## 5) Control de Borrado Controlado (Fase 3 — 2026-04-25)

### 5.1 Nodos START y END — `deletable: false`

**Estado: IMPLEMENTADO**

- Archivo: `diagram-factory.ts` — `createTerminatorTemplate()`
- Los templates de START y END tienen `deletable: false` en la configuración del `go.Node`.
- GoJS rechaza cualquier intento de borrado (teclado Delete/Supr, menú contextual, Edit→Delete) sin necesidad de interceptar el CommandHandler.

### 5.2 Links de DECISION — BpmCommandHandler

**Estado: IMPLEMENTADO**

- Archivo: `diagram-factory.ts` — clase `BpmCommandHandler extends go.CommandHandler`
- `canDeleteSelection()` retorna `false` si algún link seleccionado tiene `fromNode.data.type === 'DECISION'`.
- Esto bloquea borrado de links de decisión en **cualquier mecanismo** de borrado del usuario (teclado, menú, shortcut).
- Los links de DECISION solo pueden modificarse desde el panel de propiedades del nodo.

### 5.3 Sincronización STOMP post-borrado

**Estado: YA IMPLEMENTADO (confirmado)**

- `canvas.component.ts` tiene un `ModelChangedListener` que detecta **cualquier** transacción GoJS (incluidas las de borrado).
- Al completar la transacción, emite `localChange` → `DiagramSyncService.publishLocalChange()` → STOMP → backend.
- No se necesita listener adicional: el pipeline ya cubre borrado por teclado.

### 5.4 Borrado en cascada de edges

**Estado: NATIVO EN GoJS**

- GoJS elimina automáticamente los links conectados cuando se borra un nodo.
- El `ModelChangedListener` captura toda la transacción (nodo + links) y la incluye en el snapshot.
- No se necesita lógica adicional de cascada en el frontend.
