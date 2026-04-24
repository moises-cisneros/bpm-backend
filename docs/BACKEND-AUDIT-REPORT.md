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
