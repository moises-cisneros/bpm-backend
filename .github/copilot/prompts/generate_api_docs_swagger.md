# PROMPT: Generación de Documentación API con Swagger / OpenAPI

## Contexto y Restricción Técnica

FlowGov utiliza una base de datos **MongoDB** con un diseño *Schema-on-read*. Esto significa que la base de datos no impone un esquema rígido sobre la forma de los documentos JSON almacenados. Por lo tanto, el contrato API (REST) es la **única barrera de validación** para garantizar la integridad de los datos, el tipado y la estructura de los objetos antes de su persistencia.

Es un Requisito No Funcional (RNF) crítico que ningún desarrollo de front-end, mobile, o de IA inicie sin contar con un contrato API estructurado y claro basado en la especificación OpenAPI (Swagger).

## Tarea del Agente

Actúa como un Arquitecto de APIs e Ingeniero Backend Senior. Tu objetivo es generar la documentación estandarizada de la API en formato Markdown, extrayendo las definiciones, rutas, y esquemas directamente de la implementación del backend (`bpm-backend`) o definiéndolos de cero si aún no existen, siempre alineados con la filosofía API-First.

Deberás generar (o actualizar) los siguientes tres archivos para el uso de los equipos consumidores, asegurándote de que los schemas JSON coincidan exactamente con las reglas de negocio descritas en `database.md`:

1. **`api-web.md`**: Para el consumo del equipo Frontend Web (Angular). Rutas de administración de procesos, políticas, diagramas, autenticación JWT web, dashboard y roles.
2. **`api-mobile.md`**: Para el consumo del equipo Móvil (Flutter). Rutas adaptadas al cliente, auto-registro móvil, seguimiento de trámites, subida de documentos y listado de tareas priorizadas.
3. **`api-ai.md`**: Para la comunicación entre `bpm-ai-service` y `bpm-backend` (Endpoints tipo MCP, webhooks de sincronización de IA, etc).

## Instrucciones de Ejecución (Para el Agente)

Cuando un usuario invoque este prompt, sigue estrictamente estos pasos:

1. Analiza el código fuente en `bpm-backend/src/main/java/com/flowgov/controller` y las entidades en `domain`.
2. Extrae las especificaciones exactas de cada endpoint (Mapeo HTTP, Path, Body esperado, Headers de autenticación y JSON de respuesta exitosa/error).
3. Escribe los archivos Markdown (`api-web.md`, `api-mobile.md`, `api-ai.md`) en la raíz o en una carpeta `/docs/` de los respectivos repositorios consumidores (`bpm-web`, `bpm_mobile_flutter`, `bpm-ai-service`).
4. **Estructura Requerida por Documento:**
   - **Endpoint:** `[GET|POST|PUT|PATCH|DELETE] /api/...`
   - **Propósito:** Breve descripción funcional.
   - **Seguridad:** Requiere JWT? ¿Qué roles (`@RequiresRole`)?
   - **Request Body (JSON):** Mapeo estricto que evite inyección de basura a MongoDB.
   - **Response (JSON):** Respuestas `200 OK`, `400 Bad Request`, `401/403`.
5. Si un endpoint en el backend no está claramente estructurado o le faltan validaciones (DTOs), sugiere la mejora.
6. **Inyección de Arquitectura Orientada a Eventos y Tiempo Real (WebSockets):**
   - Modifica los documentos formales de requerimientos para especificar explícitamente el uso de **WebSockets (ej. STOMP)** para cuatro casos: (1) Edición colaborativa de diagramas de políticas, (2) Notificaciones push al dashboard, (3) Notificaciones push de reasignación de tareas, (4) Indicadores de presencia en Etherpad.
   - Crea un archivo `api-async.md` documentando los eventos de WebSockets (canales/topics, payloads de emisión/suscripción) usando AsyncAPI.
   - Restricción de Base de Datos: Deja explícito que el estado efímero del diagrama (cursores, movimientos en tiempo real) va en colecciones separadas con índices TTL (`active_sessions`) o en memoria (Redis/Broker), NUNCA en la colección principal de políticas.

## Reglas Críticas

- **No inventes rutas.** Si ya existen en Spring Boot, documéntalas. Si no existen, diseña la ruta siguiendo estándares RESTful (sustantivos plurales, sin verbos en las URLs, manejo adecuado de Query Parameters).
- **Consistencia con MongoDB:** Los DTOs documentados en el request/response de la API deben cuadrar 100% con los documentos especificados en `database.md` (por ejemplo, respetar el uso de *Array of Ancestors*, *Extended Reference* o `is_active` para Soft Delete).
