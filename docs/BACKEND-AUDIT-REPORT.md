# BACKEND-AUDIT-REPORT

Fecha: 2026-04-17
Dirigido a: Equipo Frontend (Angular + GoJS)
Ambito: Diseñador de Políticas - Fase 2 (WebSocket + REST)

## 0) Fallos detectados y corregidos

1. Error HTTP 403 en /api/v1/policies/drafts/{id}

- Causa detectada: doble restricción en seguridad para rutas de políticas (regla por rol ADMIN en filtro HTTP + anotación @PreAuthorize en controlador), generando rechazo en escenarios de JWT válido sin coincidencia de rol esperado.
- Corrección aplicada: rutas /api/v1/policies/\*\* ajustadas a autenticación HTTP (authenticated()) en SecurityConfig y retiro del bloqueo global por rol en el controlador REST de políticas.
- Mejora adicional: habilitación explícita de OPTIONS para preflight CORS.

1. Riesgo de inconsistencias id/\_id en DTO de detalle

- Causa detectada: payloads históricos o integraciones parciales podían incluir \_id en lugar de id.
- Corrección aplicada: normalización de identificadores para nodos y enlaces, priorizando id como propiedad limpia de salida para frontend.

## 1) Hallazgos sobre envío de datos anidados

1. Riesgo de pérdida de propiedades por mapeo parcial

- Si se serializa desde GoJS usando solo campos visibles en UI y no todo el nodo, se pueden perder campos de backend como group, parentId, size, width, height, actionType, conditions.
- Impacto: inconsistencias de jerarquía y rechazo de update por backend.

1. Riesgo con propiedades dinámicas no incluidas en el DTO de frontend

- El backend acepta propiedades dinámicas, pero si el frontend rehidrata en objetos tipados estrictos y luego vuelve a enviar, puede omitir propiedades no tipadas.
- Impacto: degradación progresiva del snapshot en cada guardado.

1. Riesgo en estructuras anidadas vacías/null

- formSchema, prerequisites y conditions pueden llegar como null, [], o payload mal tipado.
- Impacto: UI puede romperse si asume siempre array/object no nulo.

## 2) Advertencias sobre campos nulos en Fase 2

1. actionType y actionName

- Solo aplican a nodos ACTION.
- En otros tipos deben considerarse null sin tratarlo como error de parseo.

1. conditions

- Solo aplica a nodos DECISION.
- Puede llegar null si el usuario todavía no definió reglas de salida.

1. departmentId

- Solo aplica a SWIMLANE.
- Puede existir departmentName sin departmentId en datos históricos.

1. size, width, height

- El backend ahora soporta ambos enfoques.
- Frontend debe priorizar una estrategia consistente:
  - enviar size completo en formato "ancho alto", o
  - enviar width y height explícitos,
  - idealmente ambos para compatibilidad.

## 3) Casos límite relevantes del ciclo de vida

1. Publicar sin nodo START

- Resultado esperado: HTTP 400 con tipo /errors/policy-graph-invalid.

1. Publicar sin nodo END

- Resultado esperado: HTTP 400 con tipo /errors/policy-graph-invalid.

1. Publicar política ya publicada

- Resultado esperado: HTTP 409 con tipo /errors/policy-not-editable.

1. Intentar editar por STOMP una política PUBLISHED

- Resultado esperado: rechazo de actualización (conflicto de edición).

1. Enviar snapshot vacío sin intención de limpiar

- Si ya existe grafo persistido y isClearAll != true, el backend rechaza update.

## 4) Recomendaciones operativas para Frontend

Advertencia obligatoria:

"El backend devuelve los datos crudos. Es responsabilidad del frontend inyectar propiedades específicas de la librería gráfica (como isGroup: true para los Swimlanes) antes de dárselos al motor de GoJS".

1. Carga inicial

- Consumir primero GET /api/v1/policies/drafts/{id} para edición.
- Habilitar canal STOMP solo después de hidratar el diagrama.

1. Normalización previa al envío

- Garantizar nodes y edges como arrays válidos.
- Forzar null explícito para campos opcionales no usados.

1. Swimlanes

- Mantener sincronizados group y parentId en nodos hijos.
- Al cambiar departamento, enviar departmentId actualizado del SWIMLANE.

1. Decisiones

- Asegurar conditions coherentes con cantidad de salidas del nodo DECISION.

1. Publicación

- Mostrar lista de errores del backend al publicar (property errors en ProblemDetail) y no ocultar detalles de validación.

## 5) Acciones sugeridas de verificación rápida en Frontend

1. Redimensionar swimlane solo a lo ancho y confirmar round-trip de size/width/height.
2. Cambiar departmentId de una swimlane y validar persistencia tras recarga.
3. Crear ACTION con actionType/actionName, guardar por STOMP y recargar por REST.
4. Crear DECISION con conditions, guardar y verificar que no se pierde la lista.
5. Intentar publicar sin START o END y validar manejo visual de errores.
