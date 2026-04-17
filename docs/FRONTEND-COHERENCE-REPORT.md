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
