# GENERAL-REVISION-REPORT

Fecha: 2026-04-17
Ámbito: Integración final Backend + Frontend (Fase 2)

## Resumen Ejecutivo

1. Bug crítico resuelto: 403 Forbidden en guardado/edición

- Se verificó y reforzó la configuración CORS en backend para métodos PUT, POST y OPTIONS.
- Se dejó explícito soporte de cabeceras de autenticación y contenido usadas por Angular.
- Se agregaron logs de auditoría en errores 403 para identificar método, path y causa exacta.

1. Bug crítico resuelto: visibilidad de swimlanes/nodos en el lienzo

- Frontend mantiene la hidratación defensiva de nodos (category/type, size/width/height, fallback de departmentName).
- Se confirma que la inyección de isGroup en frontend sigue siendo funcional para GoJS.
- Backend ahora normaliza también la bandera isGroup para swimlanes, reduciendo riesgo de deriva entre capas.

1. Bug crítico resuelto: modelo de datos y trazabilidad de recuperación

- Se añadió isGroup como campo explícito en el modelo Node para coherencia entre DTO persistido y cliente.
- Se normaliza isGroup en lectura y en updates STOMP (swimlane=true, no-swimlane=false).
- Se incorporó logging explícito cuando una policy no puede recuperarse en MongoDB (incluye policyId).

## Decisiones de Arquitectura

1. Persistencia de estado del Sidebar principal en localStorage

- Decisión: persistir solo el estado expandido/contraído del menú principal de navegación.
- Justificación:
  - Evita recalcular intención del usuario en cada navegación.
  - Mejora ergonomía del área de trabajo (especialmente en diseñador) al colapsar el menú principal.
  - No introduce dependencia de backend para preferencia puramente visual.

1. Sanitización de GroupKeys y jerarquía

- Decisión: normalizar group/parentId/isGroup en backend y frontend.
- Justificación:
  - Evita snapshots inconsistentes que rompan el render o la persistencia.
  - Asegura que swimlanes se comporten como grupos lógicos incluso con datos históricos parciales.
  - Reduce riesgo de pérdida jerárquica en round-trip REST/STOMP.

## Checklist de Estabilidad

Estado actual:

- [x] CORS backend habilitado para GET/POST/PUT/PATCH/DELETE/OPTIONS.
- [x] Headers de autenticación permitidos para Angular.
- [x] Guardado de borrador con JWT en frontend alineado con contrato.
- [x] Normalización de ids legacy (_id -> id) en frontend para carga de diagrama.
- [x] isGroup normalizado para swimlanes en backend (lectura y persistencia STOMP).
- [x] Sidebar colapsable ubicado únicamente en menú principal (Inicio/Políticas/KPI/Cerrar sesión).
- [x] Sidebar del diseñador revertido a estado no colapsable.

Sincronización WebSocket:

- Se mantiene debounce y control de payload vacío en frontend.
- Se mantiene coalescing/throttle/dirty-checking en DiagramPersistenceCoordinator.
- Se mantiene rechazo de sobreescritura accidental con snapshot vacío en backend.

Recomendaciones de despliegue:

1. Validar app.cors.allowed-origins por ambiente (dev/stage/prod) sin comodines innecesarios.
2. Monitorear logs de [HTTP 403] y [POLICY READ] durante pruebas de humo para detectar JWT inválido o policyId inexistente.
3. Ejecutar smoke test funcional con política real (incluyendo el id 69e28b38b141f5d629e83509):
   - Cargar draft
   - Editar propiedades rápidas
   - Guardar borrador
   - Recargar editor
   - Publicar
4. Mantener trazas STOMP en nivel INFO/DEBUG durante la primera ventana de estabilización post-despliegue.
