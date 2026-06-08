# context.md — bpm-backend

**Proyecto:** FlowGov — Motor de Políticas de Negocio con IA  
**Repositorio:** `bpm-backend`  
**Rol en el ecosistema:** Núcleo transaccional · Validador JWT · Expositor de MCPs

---

## ¿Qué hace este repositorio?

`bpm-backend` es el servidor Spring Boot que actúa como **corazón transaccional del sistema FlowGov**. Es el único servicio con acceso de escritura a MongoDB y a AWS S3. Todos los demás servicios (Angular, Flutter, AI Service) se comunican con él a través de su API REST o mediante WebSocket STOMP.

## Contexto del Dominio

FlowGov es un sistema de **gestión de políticas de negocio** orientado a procesos gubernamentales y empresariales. Permite:

1. **Diseñar** flujos de trabajo visuales (diagramas de actividades en calles / swimlanes).
2. **Ejecutar** trámites instanciados desde esas políticas, con motor de workflow que maneja flujos secuenciales, condicionales, paralelos e iterativos.
3. **Gestión Documental Colaborativa** (Etherpad + AWS S3) e Historial inmutable de auditoría.
4. **Integrar IA** para transcripción de voz, llenado automático de formularios, asignación de políticas, generación de reportes y análisis predictivo.
5. **Gestión Organizacional Avanzada**, garantizando integridad histórica mediante *Soft-Deletes*, múltiples roles y reasignación masiva de tareas.
6. **Visión 360 del Cliente (Master View)**, proporcionando lectura analítica ultra-rápida de clientes y el estado en vivo de sus trámites y SLAs mediante proyecciones optimizadas.

## Actores del Sistema

| Actor | Rol | Acceso principal |
|---|---|---|
| **Administrador** | Diseña políticas, gestiona departamentos, accede a reportes y dashboard | API de Políticas, Dashboard, MCPs (interno) |
| **Funcionario** | Atiende trámites asignados, llena formularios, sube documentos | API de Tareas, WebSocket (notificaciones) |
| **Cliente** | Inicia trámites, hace seguimiento | API de Trámites (solo lectura), App Mobile |

## Tecnologías Clave

| Tecnología | Versión | Uso |
|---|---|---|
| Spring Boot | 3.x | Framework base |
| Spring Security | 6.x | JWT + autorización por roles |
| Spring WebSocket + STOMP | - | Tiempo real (diagrama colaborativo, notificaciones) |
| Spring Data MongoDB | - | Persistencia de datos |
| AWS SDK for Java v2 | - | Integración con S3 |
| Etherpad API Client | - | Consumo HTTP para gestión de sesiones colaborativas |
| Lombok | - | Reducción de boilerplate |
| MapStruct | - | Mapping DTO ↔ Domain |
| JUnit 5 + Mockito | - | Testing |

## Fronteras del Servicio

### ✅ Este servicio ES responsable de

- Validar y emitir tokens JWT.
- Persistir todos los datos en MongoDB.
- Subir/descargar documentos en S3.
- Ejecutar la lógica del motor de workflow.
- Exponer MCPs (Tools HTTP) para el AI Service.
- Emitir eventos WebSocket STOMP.

### ❌ Este servicio NO es responsable de

- Procesar audio o texto con LLMs → eso lo hace `bpm-ai-service`.
- Renderizar UI → eso lo hace `bpm-web` o `bpm_mobile_flutter`.
- Entrenar modelos de Machine Learning → eso lo hace el `ml-service` (microservicio externo).

## Dependencias Externas

```
bpm-backend
├── MongoDB Atlas (o instancia local)
├── AWS S3 (almacenamiento documental)
├── [INTERNO] bpm-ai-service consume MCPs de este servicio
└── [CLIENTE] bpm-web y bpm_mobile_flutter consumen la API REST y WebSocket
```

## Variables de Entorno Requeridas

```properties
# application.properties
# Spring Data MongoDB
spring.data.mongodb.uri=${MONGODB_URI}

# FlowGov JWT Configuration
flowgov.jwt.secret=${JWT_SECRET}
flowgov.jwt.access-token-ttl=900
flowgov.jwt.refresh-token-ttl=604800

# FlowGov AWS Configuration
flowgov.aws.region=${AWS_REGION}
flowgov.aws.s3-bucket=${S3_BUCKET_NAME}
flowgov.aws.access-key=${AWS_ACCESS_KEY_ID}
flowgov.aws.secret-key=${AWS_SECRET_ACCESS_KEY}

# FlowGov MCP Configuration
flowgov.mcp.api-key=${MCP_INTERNAL_API_KEY}

# FlowGov Harness Configuration
flowgov.harness.sdk-key=${HARNESS_SDK_KEY}
```
