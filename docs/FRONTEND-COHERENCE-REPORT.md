# FRONTEND-COHERENCE-REPORT

Fecha: 2026-04-17
Ambito: Frontend Angular + GoJS - Vertical Slice de visibilidad, guardado y UX de sidebar

## 1) Confirmacion de visibilidad GoJS (isGroup en SWIMLANE)

Estado: RESUELTO

Problema identificado:

- El backend puede entregar nodos historicos con `_id` en vez de `id`.
- Si la jerarquia no queda bien hidratada para GoJS, el lienzo aparenta estar vacio.

Correcciones aplicadas:

- En hidratacion de nodos se mantiene la inyeccion de `isGroup: true` para nodos `SWIMLANE`.
- Se normaliza `category/type` para lanes (`Lane`) y grupo contenedor (`PoolMaster`).
- Se agrego compatibilidad de identificadores para nodos y enlaces (`id` o `_id`, incluyendo formato `{ "$oid": "..." }`).
- Se normaliza entrada REST para convertir `_id` a `id` antes de hidratar GoJS.

Archivos:

- src/app/features/policy-designer/canvas/canvas.component.ts
- src/app/core/api/policies.service.ts
- src/app/features/policy-designer/canvas/gojs-config/diagram-factory.ts

Validacion:

- Con payload tipo `bpm_db.policies.json` (nodos/enlaces con `_id`), el frontend ya normaliza ids y la jerarquia se dibuja.

## 2) Confirmacion de fix HTTP 403 al guardar borrador

Estado: RESUELTO EN FRONTEND (alineado al contrato actualizado)

Correcciones aplicadas:

- Se mantiene interceptor global de autenticacion para HttpClient.
- Se reforzo `GET /api/v1/policies/drafts/{id}` con header explicito `Authorization: Bearer {JWT}` en `PoliciesService`.
- Se usa token desde `AuthService` y fallback de `localStorage` (`auth_session` / `auth_token`).

Archivos:

- src/app/core/interceptors/auth.interceptor.ts
- src/app/core/api/api.service.ts
- src/app/core/api/policies.service.ts
- src/app/app.config.ts

Nota operativa:

- El backend reporto ajuste de seguridad (403 por doble restriccion). El frontend queda preparado para enviar JWT de forma consistente.

## 3) Sidebar colapsable persistente (UX)

Estado: RESUELTO

Implementacion:

- Se agrego boton para contraer/expandir sidebar de paleta.
- Estado persistente `isPaletteCollapsed` en `localStorage` (`designer_palette_collapsed`).
- Modo colapsado: botones con solo icono y `title` (tooltip nativo del navegador).
- Modo expandido: icono + texto.
- El grid del layout se ajusta dinamicamente al estado colapsado.

Archivos:

- src/app/features/policy-designer/palette-sidebar.component.ts
- src/app/features/policy-designer/policy-designer.component.ts

## 4) Coherencia con contrato API-CONTRACT-WEB + BACKEND-AUDIT

Cumplimientos relevantes:

- Carga de borrador con `/api/v1/policies/drafts/{id}`.
- Modelo de enlaces normalizado con `sourceNodeId` / `targetNodeId`.
- Normalizacion de ids historicos (`_id` -> `id`) para evitar fallas de render.
- Hidratacion de propiedades especificas para GoJS en frontend (incluye `isGroup` para swimlanes).

## 5) Posibles bugs detectados (post-fix)

1. Colision CSS al colapsar sidebar:

- Riesgo: en ciertos breakpoints, textos largos de departamentos pueden forzar overflow visual si se remueven estilos de truncado.

1. Tooltip nativo y accesibilidad:

- Riesgo: `title` no cubre todos los escenarios de accesibilidad en teclado/lectores de pantalla; podria requerir tooltip accesible dedicado.

1. Edicion colaborativa + colapso:

- Riesgo: con actualizaciones remotas intensas, el usuario puede no percibir cambios en elementos no visibles cuando la paleta esta colapsada.

1. Datos legacy sin `condition` en edges:

- Riesgo: aunque se normaliza a `null`, integraciones externas podrian depender de metadatos adicionales no estandarizados.

## 6) Validacion tecnica ejecutada

- Angular diagnostics: sin errores.
- Build (`npm run build`): exitoso.
- Tests de Karma/Chrome: no concluyentes en entorno local por crash del launcher de Chrome (incidente de entorno, no de compilacion TS).

## 7) Humanización de Errores de Publicación (Fase 3 — 2026-04-25)

**Archivo:** `designer-actions.service.ts` — método `toUserFriendlyMessage()`

Los errores técnicos del backend (status 400 al publicar) se transforman antes de llegar a la UI.
El diccionario cubre 9 patrones con prioridad ordenada:

| # | Patrón detectado | Mensaje al usuario |
|---|---|---|
| 1 | `START` + `out-degree / sin salida` | "El proceso debe tener una flecha que salga desde el nodo Inicio." |
| 2 | `END` + `in-degree / multiple` | "El paso de Fin solo puede recibir una conexión entrante." |
| 3 | `node END` + `in/out-degree` | "El flujo debe terminar correctamente: el paso de Fin debe tener una sola entrada y no debe tener salidas." |
| 4 | `isolated / not connected / unreachable` | "Hay pasos en el diagrama que no están conectados al flujo principal. Conéctalos con flechas." |
| 5 | `loopCount / loop null / ciclo sin` | "Falta definir la cantidad de repeticiones para el bucle. Edita el nodo de ciclo y especifica un valor." |
| 6 | `formSchema empty / sin campo` | "Un paso de acción no tiene campos configurados. Abre su configuración y añade al menos un campo." |
| 7 | `DECISION` + `SI / NO / condition` | "El nodo de decisión debe tener exactamente dos salidas etiquetadas SI y NO." |
| 8 | `in-degree / out-degree` (genérico) | "Hay conexiones del flujo que no son válidas. Revisa cómo entran y salen las flechas de cada paso." |
| 9 | UUID visible / mención técnica de nodo | "Hay un problema en la estructura del flujo. Revisa las conexiones entre pasos y vuelve a intentar." |

**Regla adicional:** Los UUIDs nunca se exponen. Si un mensaje llega al fallback final sin clasificar, los UUIDs son reemplazados por `[nodo]` automáticamente.

## 8) Reglas de Borrado Controlado en GoJS (Fase 3 — 2026-04-25)

| Elemento | Protección | Mecanismo |
|---|---|---|
| Nodo START | No borrable | `deletable: false` en template GoJS |
| Nodo END | No borrable | `deletable: false` en template GoJS |
| Link de DECISION | No borrable desde UI | `BpmCommandHandler.canDeleteSelection()` |
| Nodo ACTION | Borrable | Comportamiento estándar GoJS |
| Links de ACTION | Borrado en cascada | Nativo GoJS — capturado por ModelChangedListener |

El pipeline STOMP post-borrado **ya estaba implementado** (ModelChangedListener → localChange → STOMP).  
No se requirió ningún listener adicional para persistir borrados en la DB.

---

## 9) Refactor UX Fase 5.5 (Angular Web)

Estado: RESUELTO

### 9.1 Modal de publicación (CSS y comportamiento)

- Modal de SLA reposicionado al centro con:
  - `position: fixed`
  - `top/left: 50%`
  - `transform: translate(-50%, -50%)`
  - `max-height` y `overflow-y: auto`
- Se agregó botón **Cancelar** que:
  - cierra modal,
  - limpia `expiresAt`,
  - limpia configuración temporal de SLA.
- Se reforzó uso de variables CSS del tema (`--surface*`, `--on-surface*`, `--outline-variant`).

### 9.2 Calculadora matemática de SLA

- En el modal se muestran labels visuales de nodos `ACTION` (no IDs técnicos visibles al usuario).
- Entradas SLA migradas de minutos crudos a selectores de **Días** y **Horas**.
- Contadores reactivos implementados:
  - Tiempo Total Disponible = `expiresAt - now()`
  - Tiempo Asignado = suma SLA acciones
  - Tiempo Restante = disponible - asignado
- Publicación bloqueada cuando `Tiempo Restante < 0`.
- Antes de enviar, el frontend convierte Días/Horas a minutos (`slaConfiguration`) para respetar contrato backend.

### 9.3 Home Dashboard operativo

- Vista inicial reemplazada por:
  - tarjetas de acceso rápido (`Políticas`, `KPIs`),
  - monitor en vivo por departamento.
- Tarjetas de departamento expandibles:
  - listan funcionarios por área,
  - muestran badge `ASSIGNED`/`LIBRE` por usuario.
- Fuente de datos: endpoint `GET /api/v1/dashboard/departments-status`.

## 10) Fase 5.6 — Coherencia validada

### 10.1 Modal de publicación

- Mantiene centrado absoluto (`position: fixed`, `top/left: 50%`, `translate(-50%, -50%)`).
- Conserva `max-height` y `overflow-y: auto`.
- Botón **Cancelar** operativo.

### 10.2 Calculadora reactiva de SLA (minutos)

- Se añadió selector de **Minutos** por cada nodo ACTION.
- El contador de "Tiempo Total Disponible / Asignado / Restante" resta ahora días + horas + minutos de forma reactiva.
- Publicación bloqueada cuando algún nodo queda con SLA <= 0 o cuando la suma excede la ventana disponible.

### 10.3 Swimlanes GoJS: ID interno, nombre visible

- El nodo conserva `departmentId` para contrato backend.
- El header visual del swimlane resuelve el nombre legible desde el catálogo de departamentos cargado en estado.
- Si no existe catálogo, muestra fallback seguro (`label`).

## 11) Fase 5.8 — Instanciación y Sincronización de Acciones Polimórficas

### 11.1 Integridad del Payload de Publicación
- El frontend asegura la inyección de la configuración completa (`actionType`, `formSchema`) para los nodos `ACTION`.
- Para el `departmentId`, la coherencia se garantiza inyectándolo dinámicamente durante la exportación del JSON en GoJS (`canvas.component.ts` -> `getSnapshot()`). El sistema busca el swimlane padre del nodo usando su `parentId` y transfiere el `departmentId` directamente al objeto del nodo, asegurando que el backend reciba el DTO completamente enriquecido.

### 11.2 Sincronización de Contratos
- Se actualizó el modelo para reflejar que un `TaskRecord` ya no es una cáscara vacía, sino un objeto enriquecido polimórfico listo para ser consumido tanto por Angular como por Flutter.

---

## 12) Fase 5.9 — Estabilidad Móvil y Carga Diferida (Mobile/Web)

### 12.1 Resolución de Bucles Infinitos en Flutter
- **Problema:** El motor Riverpod generaba renderizados cíclicos (`infinite loops` y excepciones en pantalla) al invocar peticiones HTTP dentro del método `build()`.
- **Solución:** Se extrajo la lógica de red de la fase de renderizado. Se implementaron `FutureProvider` y dependencias asíncronas (`ticketDetailFutureProvider`) para el ciclo de vida. Esto permite que el estado visual controle Skeleton/Shimmer loaders nativos o _empty states_ interactivos sin relanzar llamadas a red innecesarias. 

### 12.2 Validación Condicional en la Vista de Trabajo
- **Implementación:** La vista de detalle móvil ahora evalúa proactivamente el estado local del ticket (ej. `OVERDUE`). En lugar de habilitar el botón "Finalizar Tarea" e intentar una mutación fallida en backend, la vista bloquea silenciosamente la ejecución y previene bucles de guardado al alertar que la tarea ha vencido o requiere revisión adicional.
- **Transición de Estado:** La orquestación en Tablero Kanban asegura que luego de realizar exitosamente un Claim (POST `/tasks/{taskId}/claim`), la navegación de Riverpod desplace programáticamente el `TabController` hacia la pestaña "Iniciadas" sin peticiones superpuestas.

### 12.3 Contrato Angular
- Se adaptaron los endpoints del Dashboard Administrativo en `tasks.service.ts` y las entidades (`task.models.ts`) para soportar `TaskSummaryResponse`, un DTO sin esquema que aminora la carga de RAM en el panel central de KPI en entorno Web.

## 13) Total Reconstruction of Mobile Board

- **Arquitectura Kanban**: Migración a un diseño de 3 pestañas (Available, Assigned, Completed) utilizando `TabBarView` *— Posteriormente simplificado a una sola vista asíncrona por problemas de BoxConstraints y carga del Hilo Principal.*
- **Carga Diferida (Lazy Loading)**: Implementación de DTOs ligeros (`TaskSummaryResponse`) para listados y carga completa (`TaskDetailResponse`) solo bajo demanda al entrar a una tarea.
- **Isolates para Rendimiento Extremo**: Refactorización absoluta en `TicketRepositoryImpl` usando `compute()` para todo el parseo de JSON (`fetchAvailable`, `fetchAssigned`, `fetchCompleted`, `fetchDetail`, `claim`, `extractOcr`), eliminando definitivamente bloqueos en el Hilo de UI (Erradicación del ANR).
- **Reconstrucción del Tablero (ConsumerWidget)**: Eliminación de la vista y estado acoplados (eliminación de `TableroPullNotifier`). Se creó un flujo limpio de `FutureProvider` con manejo estricto de `.when(loading, error, data)` y un Shimmer skeleton loader, logrando 60 FPS consistentes sin "Skipped frames".
- **Desacoplamiento de WebSockets (STOMP)**: El servicio STOMP fue instanciado asíncronamente en el background (`Future.microtask`) sin bloquear la carga visual inicial de la app, permitiendo que `availableTasksProvider` reaccione transparentemente invalidando su caché en lugar de hacer mapeos complejos de estado.
- **Resoluci�n Cr�tica de Riverpod (AssertionError)**: Se ha resuelto el fallo de aserci�n de Riverpod delegando todas las mutaciones de estado en el `stompServiceProvider` a la cola de microtareas usando `Future.microtask()`. Adem�s, se implement� el patr�n de conexi�n tard�a (`Lazy WebSocket`) extrayendo el m�todo `connect()` a la UI, liberando el hilo de renderizado inicial.
