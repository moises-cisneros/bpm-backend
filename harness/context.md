# context.md — bpm-backend

**Proyecto:** FlowGov — Motor de Políticas de Negocio con IA  
**Repositorio:** `bpm-backend`  
**Rol en el ecosistema:** Núcleo transaccional · Validador JWT · Expositor de MCPs · Orquestador OnlyOffice

---

## ¿Qué hace este repositorio?

`bpm-backend` es el servidor Spring Boot que actúa como **corazón transaccional del sistema FlowGov**. Es el único servicio con acceso de escritura a MongoDB y a AWS S3. Todos los demás servicios (Angular, Flutter, AI Service, OnlyOffice Document Server) se comunican con él a través de su API REST o mediante WebSocket STOMP.

## Contexto del Dominio

FlowGov es un sistema de **gestión de políticas de negocio** orientado a procesos gubernamentales y empresariales. Permite:

1. **Diseñar** flujos de trabajo visuales (diagramas de actividades en calles / swimlanes) con colaboración en tiempo real vía STOMP.
2. **Ejecutar** trámites instanciados desde esas políticas, con motor de workflow que maneja flujos secuenciales, condicionales, paralelos e iterativos.
3. **Gestión Documental con OnlyOffice y AWS S3:** Los documentos (`.docx`, `.pdf`) se almacenan en S3. La edición colaborativa en tiempo real se delega a **OnlyOffice Docs (Community Edition)**. El backend actúa como Token Builder (firma JWT para OO) y como receptor del Webhook de cierre de sesión, guardando el archivo modificado en S3 mediante overwrite.
4. **Historial inmutable de auditoría** sobre toda operación documental (incluyendo guardados automáticos de OnlyOffice con la acción `ONLYOFFICE_SAVE`).
5. **Integrar IA** para transcripción de voz, llenado automático de formularios, asignación de políticas, generación de reportes y análisis predictivo (vía MCPs expuestos al `bpm-ai-service`).
6. **Gestión Organizacional Avanzada**, garantizando integridad histórica mediante *Soft-Deletes*, múltiples roles y reasignación masiva de tareas.
7. **Visión 360 del Cliente (Master View)**, proporcionando lectura analítica ultra-rápida de clientes y el estado en vivo de sus trámites y SLAs mediante proyecciones optimizadas (Extended Reference Pattern).

## Actores del Sistema

| Actor | Rol | Acceso principal |
|---|---|---|
| **Administrador** | Diseña políticas, gestiona departamentos, accede a reportes y dashboard | API de Políticas, Dashboard, MCPs (interno) |
| **Funcionario** | Atiende trámites asignados, llena formularios, sube/edita documentos | API de Tareas, WebSocket (notificaciones), OnlyOffice Config API |
| **Cliente** | Inicia trámites, hace seguimiento | API de Trámites (solo lectura), App Mobile |
| **OnlyOffice Document Server** | Editor colaborativo externo | Webhook POST `/api/webhooks/onlyoffice` (firmado JWT) |

## Tecnologías Clave

| Tecnología | Versión | Uso |
|---|---|---|
| Spring Boot | 3.x | Framework base |
| Spring Security | 6.x | JWT + autorización por roles |
| Spring WebSocket + STOMP | - | Tiempo real (diagrama colaborativo, notificaciones, presencia) |
| Spring Data MongoDB | - | Persistencia de datos |
| AWS SDK for Java v2 | - | Integración con S3 (upload, download, presigned URLs, overwrite) |
| OnlyOffice JWT Integration | - | Token Builder (firma payload para Document Server) |
| OnlyOffice Webhook Handler | - | Recibir Callback y persistir documento modificado en S3 |
| Lombok | - | Reducción de boilerplate |
| MapStruct | - | Mapping DTO ↔ Domain |
| JUnit 5 + Mockito | - | Testing |

## Fronteras del Servicio

### ✅ Este servicio ES responsable de

- Validar y emitir tokens JWT de usuario.
- Persistir todos los datos en MongoDB.
- Subir/descargar/sobreescribir documentos en S3.
- Ejecutar la lógica del motor de workflow.
- Exponer MCPs (Tools HTTP) para el AI Service.
- Emitir eventos WebSocket STOMP.
- Generar el config JWT para OnlyOffice (Token Builder).
- Recibir y procesar el Webhook de OnlyOffice para persistir el archivo modificado en S3.

### ❌ Este servicio NO es responsable de

- Procesar audio o texto con LLMs → eso lo hace `bpm-ai-service`.
- Renderizar UI → eso lo hace `bpm-web` o `bpm_mobile_flutter`.
- Entrenar modelos de Machine Learning → eso lo hace el `ml-service` (microservicio externo).
- Gestionar la sesión colaborativa de edición en tiempo real → eso lo gestiona **OnlyOffice Document Server** internamente.
- Almacenar los archivos de trabajo temporales durante la edición → OnlyOffice los mantiene en memoria hasta el cierre de sesión.

## Dependencias Externas

```
bpm-backend
├── MongoDB Atlas (o instancia local)
├── AWS S3 (almacenamiento documental permanente + overwrite por OnlyOffice Webhook)
├── OnlyOffice Document Server (Community Edition) [solo consume MCPs/Webhooks del backend]
├── [INTERNO] bpm-ai-service consume MCPs de este servicio
└── [CLIENTE] bpm-web y bpm_mobile_flutter consumen la API REST y WebSocket
```

## Variables de Entorno Requeridas

```yaml
# application.properties
spring.data.mongodb.uri=${MONGODB_URI}

flowgov.jwt.secret=${JWT_SECRET}
flowgov.jwt.access-token-ttl=900
flowgov.jwt.refresh-token-ttl=604800

flowgov.aws.region=${AWS_REGION}
flowgov.aws.s3-bucket=${S3_BUCKET_NAME}
flowgov.aws.access-key=${AWS_ACCESS_KEY_ID}
flowgov.aws.secret-key=${AWS_SECRET_ACCESS_KEY}

flowgov.onlyoffice.document-server-url=${ONLYOFFICE_SERVER_URL}
flowgov.onlyoffice.jwt-secret=${ONLYOFFICE_JWT_SECRET}
flowgov.onlyoffice.callback-url=${ONLYOFFICE_CALLBACK_BASE_URL}

flowgov.mcp.api-key=${MCP_INTERNAL_API_KEY}
flowgov.harness.sdk-key=${HARNESS_SDK_KEY}
```

## Seguridad y Decisiones de Acceso

- Todos los endpoints REST y WebSockets deben estar asegurados con Spring Security y JWT.
- Los endpoints MCP (`/api/mcp/tools/*`) validan el header `X-MCP-Api-Key` garantizando comunicación segura inter-servicio.

## Feature Flags que afectan a este servicio

- Todos los flags documentados en `tasks.yaml` (ej. `ff_policy_diagram_editor`, `ff_ai_unified_assistant`, etc.) se consumen mediante Harness SDK para activar lógica condicional de negocio.

## Documentación API

- Existe una skill llamada `generate-api-docs` (ubicada en `.github/copilot/skills/generate-api-docs/SKILL.md`) que debe invocarse cada vez que se modifique, agregue o elimine un endpoint REST o sus DTOs. Esta skill se encarga de regenerar `api-web.md`, `api-mobile.md` y `api-ai.md` para garantizar el contrato con los consumidores.
