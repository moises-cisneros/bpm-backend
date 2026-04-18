# Frontend Audit Report - Phase 3

Fecha: 2026-04-17
Scope: Diseñador BPM Web + integración con backend Fase 3

## Resumen

La Fase 3 introduce riesgos funcionales nuevos en tres áreas: formularios dinámicos, decisiones condicional/ciclo y persistencia geométrica colaborativa. Este documento enumera fallos probables del frontend y acciones preventivas.

## Hallazgos

1. Fallo: Auto-save agresivo desde Property Panel puede saturar socket STOMP y anular el botón Aplicar cambios.

- Riesgo: ráfagas de snapshots completos por cada keypress.
- Impacto: latencia, colas de persistencia y experiencia degradada para otros editores.
- Prevención: desactivar auto-save por keypress y usar guardado manual con applyChanges=true solo al presionar "Aplicar cambios".

1. Fallo: Exponer campos técnicos del nodo (type/category/id/group/parentId) permite cambios peligrosos por usuario.

- Riesgo: corrupción de jerarquía o tipos inválidos del grafo.
- Impacto: rechazos al publicar o comportamiento inconsistente.
- Prevención: ocultar esos campos en UI (solo lectura interna), y exponer únicamente campos de negocio.

1. Fallo: El frontend puede olvidar propagar dimensiones de swimlanes tras evento PartResized de GoJS.

- Riesgo: solo se actualiza el nodo redimensionado, no los nodos empujados indirectamente.
- Impacto: al recargar, layout inconsistente y solapamientos.
- Prevención: antes de SEND, reconstruir snapshot completo con todos los nodos afectados y sus campos loc, size, width, height. Si la orientación cambia o no es clara, enviar ambos: size y width/height.

1. Fallo: En nodos DECISION condicional el frontend puede enviar conditions vacías o distintas de SI/NO.

- Riesgo: rechazo al publicar por validación de grafo.
- Impacto: bloqueo del flujo DRAFT -> PUBLISHED.
- Prevención: UI de decisiones condicionales con selector binario bloqueado a SI y NO en mayúsculas, con autocompletado de la contraparte.

1. Fallo: El frontend puede no enviar decisionType en nodos DECISION.

- Riesgo: ambigüedad de ejecución y reglas no aplicadas como se espera.
- Impacto: decisiones sin tipado explícito (CONDICIONAL/CICLO).
- Prevención: default explícito al crear nodo (CONDITIONAL) y control obligatorio en Property Panel.

1. Fallo: Para decisionType=LOOP, el frontend puede omitir loopCount o enviar 0/negativos.

- Riesgo: ciclos mal configurados y ejecución inválida.
- Impacto: comportamientos inesperados al iterar tareas.
- Prevención: validación cliente: loopCount entero positivo y visible solo cuando decisionType=LOOP.

1. Fallo: formSchema puede enviarse con shape inconsistente.

- Riesgo: campos sin fieldType, nombres duplicados o options nulas en DROPDOWN.
- Impacto: render roto del formulario en ejecución.
- Prevención: generador de schema tipado con validaciones previas al guardado.

1. Fallo: Uso incorrecto de options para tipos no DROPDOWN.

- Riesgo: backend recibe payload ambiguo.
- Impacto: ruido de datos y potenciales bugs de render.
- Prevención: forzar options=[] para TEXT/NUMBER/CHECKBOX/FILE y bloquear edición de options fuera de DROPDOWN.

1. Fallo: Cambios de geometría por colaboración pueden ser sobreescritos por un cliente con estado stale.

- Riesgo: pérdida de ajustes recientes de otros usuarios.
- Impacto: jitter visual y conflicto entre tabs.
- Prevención: reconciliar por timestamp local y aplicar snapshot entrante antes de permitir nueva edición.

1. Fallo: Publicar sin validación preventiva de reglas Phase 3.

- Riesgo: error tardío al final del flujo.
- Impacto: mala UX y re-trabajo.
- Prevención: validación previa en frontend para:
  - DECISION CONDITIONAL -> 2 salidas con SI/NO.
  - LOOP -> loopCount > 0.
  - formSchema -> estructura requerida.

1. Fallo: Envío parcial accidental (nodes/edges incompletos) durante reconexión.

- Riesgo: snapshot inconsistente.
- Impacto: backend rechaza update o persiste estado no esperado.
- Prevención: gate de sincronización: no habilitar SEND hasta completar GET inicial y montar diagrama completo.

## Checklist recomendado para frontend

- Enviar snapshot completo (nodes + edges) en cada update.
- Enviar update STOMP solo con applyChanges=true al confirmar cambios.
- Ocultar en el panel de edición los campos internos de estructura del grafo.
- Incluir siempre loc, size, width, height para nodos modificados y afectados indirectos.
- DECISION requiere decisionType explícito.
- CONDITIONAL requiere edges con condition SI y NO.
- LOOP requiere loopCount > 0.
- formSchema debe contener fieldName, description, fieldType, options.
- DROPDOWN requiere options con al menos un valor.
- Implementar debounce y control anti-stale en colaboración.
