# FlowGov — Documento Formal de Requerimientos

**Proyecto:** FlowGov — Motor de Políticas de Negocio con IA  
**Versión:** 2.0 (Ciclo 1 + Ciclo 2)  
**Metodología:** Proceso Unificado de Desarrollo de Software (PUDS)  
**Feature Flags:** Harness Engineering  
**Fecha:** Junio 2026

---

## 👥 ACTORES DEL SISTEMA

- **Administrador / Diseñador de Políticas**: Usuario con capacidad de crear, diseñar, modificar y publicar políticas de negocio. Gestiona departamentos, funcionarios, define flujos de trabajo, permisos documentales y accede al dashboard analítico. Puede ser uno o varios por organización. No es el admin técnico de la aplicación.

- **Funcionario / Empleado**: Usuario operativo que atiende trámites activos según las actividades que le fueron asignadas por la política de negocio. Llena formularios, sube documentos y avanza el flujo. No diseña políticas; solo las ejecuta.

- **Cliente**: Usuario externo (ciudadano, solicitante) que inicia un trámite desde la aplicación móvil. Puede describir su necesidad por voz para que el sistema asigne la política de negocio automáticamente. Hace seguimiento del estado de su propio trámite.

---

## 🏢 ÉPICA 1: Diseño Visual de Políticas de Negocio

### 🚀 FEATURE 1.1: Gestión Avanzada del Ciclo de Vida del Funcionario

- **Harness Feature Flag ID:** `ff_user_lifecycle`
- **Equivalencia PUDS:** CU-19 — Ciclo de Vida Organizacional

#### 📖 HISTORIA DE USUARIO

*Como Administrador, quiero crear perfiles, editar roles (Funcionario o Administrador), reasignar departamentos y desactivar (soft-delete) cuentas sin eliminar físicamente sus registros, para mantener intacta la auditoría documental y el historial de trámites pasados.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Creación (Create):** El usuario se crea con nombre, apellido, correo, teléfono, contraseña, rol ("Funcionario" o "Administrador") y estado por defecto en Activo. Validación mediante RegEx para el formato del correo. Un usuario no puede crearse sin rol.
- [ ] **Lectura (Read):** Se muestra lista con id, nombre, apellido, correo, teléfono, departamento (id y nombre), rol y estado.
- [ ] **Actualización (Update y UpdateRole):** Se permite modificar todos los datos personales y el rol. Al reasignar el departamento (`departamento(id)`), se valida estrictamente que el funcionario **no tenga ningún trámite en proceso o pendiente**.
- [ ] **Baja y Soft-Delete (Delete y UpdateState):** La eliminación o cambio a Inactivo es un soft-delete. Es **obligatorio** ingresar una razón de la baja. Se valida que **no tenga trámites asignados o pendientes**; si los tiene, se rechaza la desactivación.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Backend:** Refactor del CRUD de usuarios soportando validaciones de asignación de trámites activos y razón de baja obligatoria.
- [ ] **Frontend:** Panel de administración de usuarios avanzado. Visualización de estado (Activo/Inactivo). Modal de desactivación con campo de justificación.

---

### 🚀 FEATURE 1.2: Colaboración en Tiempo Real en el Diseño del Diagrama

- **Harness Feature Flag ID:** `ff_collaborative_diagram_editing`
- **Equivalencia PUDS:** CU-02 — Diseño Colaborativo de Política

#### 📖 HISTORIA DE USUARIO

*Como Administrador, quiero que múltiples personas puedan diseñar el mismo diagrama de política de negocio simultáneamente desde diferentes dispositivos, para trabajar de forma colaborativa.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)


- [x] **Flujo de Publicación:** Solo el rol "Administrador" puede crear, editar o eliminar diagramas en estado `DRAFT`.
- [ ] **Versionado de Políticas:** Al publicar, la política es inmutable (`PUBLISHED`). Se puede clonar a una nueva versión (`DRAFT`), y al publicarla la anterior pasa a `ARCHIVED`.
- [x] **Almacenamiento:** El diseño del diagrama se serializa y guarda en la colección `policies` de MongoDB.
- [x] **Concurrencia en Tiempo Real:** Las ediciones en el diagrama (mover nodos, cambiar propiedades) se sincronizan en vivo entre los administradores conectados utilizando **WebSockets (STOMP)**.
- [ ] **Seguridad de Colaboración:** Solo administradores explícitamente invitados (`allowed_editors`) pueden conectarse al WebSocket.
- [x] **Prevención de Conflictos:** El modelo en MongoDB se actualiza en bloque al presionar "Guardar" o periódicamente según el último estado en memoria.
- [ ] **Presencia Visual:** Los administradores ven "burbujas de avatar" de los demás usuarios conectados a la política.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Infraestructura:** WebSocket (STOMP sobre SockJS) o canal de tiempo real (e.g. Yjs, ShareDB) para sincronización del estado del diagrama.
- [ ] **Backend:** Endpoint WebSocket para broadcasting de eventos del diagrama (mover nodo, agregar actividad, cambiar condición). Room por `política_id`.
- [ ] **Frontend:** Suscripción al canal de la política activa; aplicar delta de cambios al estado local del diagrama.

---

## 🏢 ÉPICA 2: Gestión de Departamentos, Actividades y Políticas

### 🚀 FEATURE 2.1: Administración de Departamentos y Funcionarios

- **Harness Feature Flag ID:** `ff_dept_management`
- **Equivalencia PUDS:** CU-04 — Configuración Organizacional

#### 📖 HISTORIA DE USUARIO

*Como Administrador, quiero gestionar los departamentos de la organización (con nombre y descripción) y actualizar los funcionarios asignados a cada uno, para poder usarlos dentro del diseño de políticas de negocio.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Creación (Create) y Lectura (Read):** Se puede crear un departamento con Nombre y Descripción. Al consultar, retorna id, nombre, descripción y un array de `funcionarios_asignados`. Si no tiene funcionarios, retorna un array vacío `[]`.
- [ ] **Actualización (Update):** Modificación del Nombre y la Descripción.
- [ ] **Baja y Soft-Delete (Delete):** La eliminación cambia el estado a Inactivo (soft-delete). **Restricción:** Solo se puede eliminar un departamento si **no tiene funcionarios asignados**.
- [ ] **Gestión de Funcionarios (UpdateFunctionaries):** Permite actualizar/reasignar funcionarios asignados. La lista muestra id, nombre, apellido y correo. Para reasignar, se elige un funcionario de los **disponibles** (no debe listar a los que ya están asignados a un departamento, solo funcionarios sin asignar).

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Backend:** CRUD para entidades `Departamento`. Endpoints específicos para reasignación de funcionarios. Validación de `funcionarios_asignados` al eliminar.
- [ ] **Frontend:** Pantalla de administración organizacional con ABM de departamentos y tabla de asignación de funcionarios disponibles.

---

### 🚀 FEATURE 2.2: Definición de Formularios por Nodo de Política

- **Harness Feature Flag ID:** `ff_node_form_builder`
- **Equivalencia PUDS:** CU-05 — Construcción de Formulario por Punto de Atención

#### 📖 HISTORIA DE USUARIO

*Como Administrador, quiero definir un formulario personalizado para cada punto/nodo de atención dentro de una política de negocio, para que el funcionario responsable pueda registrar la información de su trabajo al completar esa etapa.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Flujo Principal:** Al diseñar una política, el administrador puede acceder a cada nodo/actividad y construir un formulario con campos de distintos tipos (texto, número, fecha, selección, imagen adjunta, firma, etc.).
- [ ] **Flujo Alternativo:** Si un nodo no tiene formulario definido, el funcionario igual puede marcar la actividad como completada con un comentario libre.
- [ ] **Restricción No Funcional:** El formulario debe ser suficientemente flexible para soportar cualquier combinación de tipos de campo sin requerir cambios de código.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Backend:** Modelo dinámico de formularios (esquema de campos como documentos embebidos en la política). API para CRUD de definición de formulario por nodo.
- [ ] **Frontend:** Constructor de formularios drag-and-drop o similar. Renderer dinámico de formularios para el funcionario.

---

### 🚀 FEATURE 2.3: Corrección de Semántica de Tiempos (Políticas vs. Tareas)

- **Harness Feature Flag ID:** `ff_sla_semantics`
- **Equivalencia PUDS:** CU-22 — Configuración de SLAs

#### 📖 HISTORIA DE USUARIO

*Como Administrador, quiero establecer tiempos esperados de finalización (SLA) a nivel del trámite y a nivel de cada actividad, para que el modelo predictivo de TensorFlow pueda predecir demoras basadas en instancias vivas, entendiendo que las políticas son inmutables y no caducan.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Flujo Principal:** Las políticas utilizan un "Document Versioning Pattern" y son inmutables una vez publicadas (no caducan con campos como \`valid_until\`).
- [ ] **SLA de Trámite:** El sistema calcula y asigna un \`expected_end_date\` a nivel de \`process_instances\` al iniciar un trámite.
- [ ] **SLA de Actividad:** Cada objeto en \`task_records\` tiene un \`due_date\` que sirve de SLA para alimentar TensorFlow.

---

## 🏢 ÉPICA 3: Ejecución de Trámites (Motor de Workflow)

### 🚀 FEATURE 3.1: Inicio y Asignación Manual de Trámite

- **Harness Feature Flag ID:** `ff_manual_tramite_assignment`
- **Equivalencia PUDS:** CU-06 — Iniciar Trámite

#### 📖 HISTORIA DE USUARIO

*Como Funcionario de atención al cliente, quiero iniciar un nuevo trámite para un cliente y asignarle manualmente la política de negocio correspondiente, para dar inicio al flujo de atención.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Flujo Principal:** El funcionario selecciona o busca una política de negocio, registra los datos del cliente y confirma el inicio. El sistema instancia el trámite y lo posiciona en el primer nodo del flujo.
- [ ] **Flujo Alternativo:** Si la política seleccionada no tiene ningún nodo activo o está en borrador, el sistema informa que no puede iniciarse.
- [ ] **Restricción No Funcional:** El sistema debe soportar múltiples políticas de negocio simultáneas; no asume un número fijo de ellas.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Backend:** Motor de workflow (WorkflowEngine): instanciar trámite desde una política, propaga el `policy_group_id` para analíticas combinadas, calcular nodo actual, ejecutar transiciones. Servicio `TramiteService`.
- [ ] **Frontend:** Componente `nuevo-proceso` para selección de política y registro de cliente.

---

### 🚀 FEATURE 3.2: Panel del Funcionario (Monitor de Actividades)

- **Harness Feature Flag ID:** `ff_funcionario_dashboard`
- **Equivalencia PUDS:** CU-07 — Atender Actividad Asignada

#### 📖 HISTORIA DE USUARIO

*Como Funcionario, quiero ver un panel con todas mis actividades pendientes, en curso y completadas, para gestionar mis tareas de atención al cliente de forma ordenada.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Flujo Principal:** Al iniciar sesión, el funcionario ve su panel con actividades codificadas por estado (pendiente, en curso, completado). Puede buscar si el cliente tiene un trámite pendiente en su departamento. Si lo tiene, abre la actividad, llena los datos del cliente y el formulario del trámite, y la marca como completada. Al completar, el sistema le indica si el trámite finalizó o si el cliente debe dirigirse a otro departamento. Adicionalmente, el funcionario puede liberar una tarea en progreso (UNCLAIM) devolviéndola a la bandeja general del departamento.
- [ ] **Flujo Alternativo:** El funcionario recibe una notificación en tiempo real cuando llega una nueva actividad a su cola (sin necesidad de recargar la página).
- [ ] **Restricción No Funcional:** El funcionario nunca ve el diagrama de actividades completo; solo ve sus tareas asignadas y el formulario de su nodo.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Backend:** API de consulta de actividades por funcionario. WebSocket/STOMP para notificaciones push de nuevas asignaciones.
- [ ] **Frontend (Angular):** Pestaña "Realizar Trámites" (Dashboard presencial) con búsqueda por Cédula/ID, lista de tareas, estados visuales, formulario dinámico por nodo, y respuesta con SweetAlert2 para emitir la resolución y derivación a otra calle/departamento. (Exclusivo web).

---

### 🚀 FEATURE 3.3: Seguimiento de Trámite para el Cliente

- **Harness Feature Flag ID:** `ff_client_tramite_tracking`
- **Equivalencia PUDS:** CU-08 — Consulta de Estado de Trámite

#### 📖 HISTORIA DE USUARIO

*Como Cliente, quiero poder consultar el estado actual de mi trámite desde la aplicación móvil, para saber en qué etapa se encuentra, qué ya fue completado y cuánto falta.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Flujo Principal:** El cliente accede a su trámite y ve una línea de tiempo o progreso visual con los pasos completados, el paso actual y los pasos pendientes, incluyendo estimación de tiempo restante si está disponible.
- [ ] **Flujo Alternativo:** Si el trámite está detenido por falta de información, el sistema indica claramente qué está bloqueando el avance.
- [ ] **Restricción No Funcional:** El cliente solo ve información de su propio trámite, nunca datos de otros clientes.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Backend:** Endpoint de consulta de estado de trámite por cliente con historial de nodos recorridos.
- [ ] **Frontend (Flutter):** Pantalla de seguimiento de trámite con visualización de progreso.

---

## 🏢 ÉPICA 4: Gestión Documental por Trámite

### 🚀 FEATURE 4.1: Repositorio de Documentos por Trámite (AWS S3)

- **Harness Feature Flag ID:** `ff_document_repository_s3`
- **Equivalencia PUDS:** CU-09 — Gestión Documental del Trámite

#### 📖 HISTORIA DE USUARIO

*Como Funcionario, quiero subir, visualizar y gestionar documentos (PDF, Word, imágenes, etc.) asociados a un trámite específico, para que toda la documentación del proceso quede centralizada y accesible a lo largo del flujo.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Flujo Principal:** El funcionario, desde su actividad en el trámite, puede subir uno o más documentos. El sistema los almacena en AWS S3 y los asocia al trámite. Cualquier nodo con permisos puede visualizarlos.
- [ ] **Flujo Alternativo:** Si el nodo actual no tiene permisos para ver documentos (configurado en la política), el sistema no muestra la sección documental a ese funcionario.
- [ ] **Restricción No Funcional:** Cada trámite tiene su propio repositorio aislado en S3. En el momento de inicio del trámite (t=0), el sistema aplica **Eager Provisioning**, clonando automáticamente a S3 cualquier documento base (`template_reference`) definido en los nodos de la política, para garantizar Fail-Fast.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Infraestructura:** Bucket S3 configurado con políticas de acceso (IAM roles). Migración de GridFS existente a S3 si aplica.
- [ ] **Backend:** Servicio de gestión documental: upload a S3, generación de URLs firmadas para visualización segura, indexación de metadata en MongoDB.
- [ ] **Frontend:** Componente de repositorio documental por trámite. Visor embebido para PDFs e imágenes. La interfaz del repositorio documental debe seguir la guía de diseño `guide-design.md`, sección 4.2.

---

### 🚀 FEATURE 4.2: Control de Permisos Documentales por Nodo

- **Harness Feature Flag ID:** `ff_document_permissions_per_node`
- **Equivalencia PUDS:** CU-10 — Configuración de Acceso Documental en Política

#### 📖 HISTORIA DE USUARIO

*Como Administrador, quiero definir al momento de diseñar la política de negocio qué permisos tiene cada nodo/punto de atención sobre los documentos del trámite, para garantizar seguridad y control de la información.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Flujo Principal:** Al configurar un nodo dentro de la política, el administrador puede asignar uno de cuatro niveles de permiso documental: (a) Solo ver, (b) Ver y modificar, (c) Acceso completo (ver, subir, modificar, eliminar), (d) Sin acceso.
- [ ] **Flujo Alternativo:** Si no se configura permiso para un nodo, el sistema aplica "Solo ver" como permiso por defecto.
- [ ] **Restricción No Funcional:** Los permisos se evalúan en tiempo de ejecución del trámite, no en tiempo de diseño.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Backend:** Modelo de permisos documentales embebido en la definición del nodo de la política. Middleware de autorización documental que consulta la política activa del trámite.
- [ ] **Frontend:** Selector de nivel de permiso en el editor de nodo de la política.

---

### 🚀 FEATURE 4.3: Auditoría de Accesos y Modificaciones Documentales

- **Harness Feature Flag ID:** `ff_document_audit_log`
- **Equivalencia PUDS:** CU-11 — Trazabilidad Documental

#### 📖 HISTORIA DE USUARIO

*Como Administrador, quiero consultar en cualquier momento el registro de quién accedió, quién subió y quién modificó cada documento de un trámite, para fines de auditoría y cumplimiento.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Flujo Principal:** Cada acción sobre un documento (ver, subir, modificar, eliminar) genera un registro de auditoría con: usuario, tipo de acción, timestamp, nombre del documento y nodo desde donde se realizó la acción.
- [ ] **Flujo Alternativo:** Si el sistema falla al registrar la auditoría, la operación documental igual debe completarse, pero se genera una alerta interna para revisión.
- [ ] **Restricción No Funcional:** Los registros de auditoría son inmutables; no pueden ser eliminados por ningún rol.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Backend:** Colección `document_audit_logs` en MongoDB. Interceptor/middleware que escribe el log antes de completar cada operación documental.
- [ ] **Frontend:** Panel de auditoría documental filtrable por trámite, usuario, tipo de acción y rango de fechas.

---

### 🚀 FEATURE 4.4: Edición Colaborativa de Documentos en Tiempo Real (ONLYOFFICE Docs)

- **Harness Feature Flag ID:** `ff_collaborative_document_editing`
- **Equivalencia PUDS:** CU-12 — Edición Concurrente de Documentos

#### 📖 HISTORIA DE USUARIO

*Como Funcionario, quiero abrir y editar un documento de texto en tiempo real junto a otros colegas que se encuentren en tareas paralelas del mismo trámite, sin salir de la plataforma y sin generar conflictos de versiones.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Despliegue y Servicio:** La edición colaborativa será delegada a una instancia de **ONLYOFFICE Docs (Community Edition)**, la cual se desplegará de forma aislada en un contenedor **Docker** expuesto en el puerto estricto `9005`.
- [ ] **Integración Frontend:** La interfaz de edición de ONLYOFFICE se presentará al funcionario dentro del panel web de FlowGov (Angular) inyectando nativamente su script `api.js` e inicializando el objeto `DocsAPI.DocEditor()`, enlazando los estados `NONE`, `VIEW_ONLY`, `VIEW_EDIT` y `FULL_ACCESS`.
- [ ] **Configuración Core y JWT:** Angular solicita `GET /api/onlyoffice/config` al backend. El secreto JWT se inyecta mediante `.env` dinámico (generado con `generate_jwt_secret.py`) y se consolida en `application.properties`.
- [ ] **Sincronización por Webhooks (Fire-and-Forget):** ONLYOFFICE emitirá callbacks (status 2 / guardado) hacia `/api/documents/callback`. El backend debe implementar un patrón **Fire-and-Forget**: responde inmediatamente `{ "error": 0 }` para liberar la sesión, y en un hilo secundario asíncrono descarga el documento y sobreescribe en AWS S3 (`tramites/{pid}/{uuid}/{filename}`), generando el respectivo registro de auditoría.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Infraestructura:** Desplegar contenedor Docker de ONLYOFFICE Docs (port 9005). Configurar secreto JWT con `.env` y `generate_jwt_secret.py`.
- [ ] **Backend (`bpm-backend`):** Consolidar en `application.properties`. Exponer `/api/documents/callback` asíncrono (Fire-and-Forget) para sobrescribir en S3 y registrar auditoría.
- [ ] **Frontend (`bpm-web`):** Componente para inyectar script `api.js` e inicializar el editor colaborativo según los permisos de nodo.

---

### 🚀 FEATURE 4.5: Visión 360 del Cliente y sus Trámites Activos

- **Harness Feature Flag ID:** `ff_customer_360_view`
- **Equivalencia PUDS:** CU-23 — Visión 360 del Cliente

#### 📖 HISTORIA DE USUARIO

*Como administrador/atención al cliente, quiero una vista centralizada donde pueda buscar un cliente específico, ver sus datos (nombre, apellido, correo, teléfono) y listar todos los procesos (trámites) asignados al cliente.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Lectura de Procesos del Cliente (ReadProcessUser):** Se obtienen los datos del cliente: `id`, `nombre`, `apellido`, `correo`, `telefono`, y sus `tramites`.
- [ ] **Detalle de Trámites:** Dentro de `tramites` se listan todos los procesos (en proceso, pendientes y terminadas). Se muestra el **funcionario asignado a cada trámite**, independientemente del estado actual del proceso.
- [ ] **Restricción No Funcional:** La consulta debe ser ultra-rápida utilizando el patrón Extended Reference en \`process_instances\`.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Backend:** Endpoint que integre la información del cliente con el estado completo e historial de sus `process_instances`, incluyendo el responsable actual/histórico.
- [ ] **Frontend:** Interfaz de visión de cliente con listado estructurado de sus trámites y responsables.

## 🏢 ÉPICA 5: Asistente Inteligente Unificado (Voz y Lenguaje Natural)

### 🚀 FEATURE 5.1: Asistente IA Transversal para Todos los Módulos

- **Harness Feature Flag ID:** `ff_ai_unified_assistant`
- **Equivalencia PUDS:** CU-03, CU-13, CU-14, CU-15 (múltiples)

#### 📖 HISTORIA DE USUARIO (genérica)

*Como cualquier actor (Administrador, Funcionario, Cliente), quiero interactuar por voz o texto con un asistente IA que entienda mi intención y ejecute acciones sobre el módulo actual (diseño de política, llenado de formulario, asignación de trámite o generación de reportes), para agilizar mis tareas sin navegación compleja.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] El frontend envía audio/texto + contexto (`feature=DIAGRAM|FORM|POLICY|REPORT`).
- [ ] El microservicio IA transcribe (si audio), clasifica intención y llama al handler específico.
- [ ] Retorna JSON con operaciones a ejecutar (ej. `{action:"add_node", params:{...}}`).
- [ ] Si la confianza es baja, pide confirmación al usuario.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Infraestructura:** Endpoint `POST /api/ai/assistant` en `bpm-ai-service`.
- [ ] **Backend IA:** Pipeline STT + LLM (con prompts por contexto). Guardar log en `ai_assistant_logs`.
- [ ] **Frontend (Angular):** Componente reutilizable `ai-assistant` integrado como panel lateral en el editor de políticas (GoJS) y como widget flotante en la tabla de reportes. La interfaz debe seguir la guía de diseño `guide-design.md`.
- [ ] **Frontend (Flutter):** Componente reutilizable para la captura de audio en pantallas de creación de trámite y llenado de formulario dinámico. La interfaz debe seguir la guía de diseño `guide-design.md`.

## 🏢 ÉPICA 6: Análisis Inteligente y Dashboard (TensorFlow / ML)

### 🚀 FEATURE 6.1: Dashboard de KPIs y Análisis de Cuellos de Botella (Exclusivo Administrador)

- **Harness Feature Flag ID:** `ff_analytics_dashboard`
- **Equivalencia PUDS:** CU-16 — Panel Analítico de Políticas de Negocio

#### 📖 HISTORIA DE USUARIO

*Como Administrador (`ROLE_ADMINISTRADOR`), quiero visualizar un dashboard con KPIs de las políticas de negocio en operación, incluyendo tiempos de atención por nodo, identificación de cuellos de botella y comparación de eficiencia entre funcionarios, para optimizar los procesos.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Seguridad Estricta (RBAC):** Las vistas de dashboards, métricas y reportes (incluyendo NL) están **ABSOLUTAMENTE BLOQUEADAS** a funcionarios y clientes mediante `@PreAuthorize` en Spring Boot y Guards en Angular. Solo cargan si el JWT posee `ROLE_ADMINISTRADOR`.
- [ ] **Flujo Principal:** El administrador accede al dashboard y visualiza métricas como: tiempo promedio de atención por nodo, nodos con mayor tiempo de espera (cuellos de botella), trámites activos vs completados. La agregación de métricas generales debe realizarse agrupando por `policy_group_id` (propagado al trámite) para contabilizar trámites históricamente independientemente de su versión actual.
- [ ] **Flujo Alternativo:** Si no hay suficientes datos históricos, el dashboard muestra un estado vacío.
- [ ] **Restricción No Funcional:** Los criterios, métricas y KPIs son definidos por el equipo.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Backend:** Pipeline de agregación de datos históricos. `@PreAuthorize("hasRole('ADMINISTRADOR')")` estricto.
- [ ] **Frontend (Angular):** Componente de dashboard con gráficos (barras, líneas, heatmaps). Route Guard estricto por rol.

---

### 🚀 FEATURE 6.2: Motor Predictivo Inteligente (TensorFlow/Scikit-Learn)

- **Harness Feature Flag ID:** `ff_ml_predictive_engine`
- **Equivalencia PUDS:** CU-17 — Análisis Predictivo con Deep Learning

#### 📖 HISTORIA DE USUARIO

*Como Administrador (`ROLE_ADMINISTRADOR`), quiero que el dashboard muestre predicciones inteligentes extraídas del modelo de TensorFlow para visualizar de forma proactiva métricas críticas del sistema.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Integración Motor Analítico:** El microservicio de IA (`bpm-ai-service` en FastAPI) emplea modelos de **TensorFlow / Scikit-Learn** y Pandas para extraer de MongoDB el histórico de `process_instances` y generar asíncronamente exclusivamente estas tres (3) mediciones analíticas.
- [ ] **Flujo Principal — 1. Predicción de Riesgo de Demora:** Clasificación del nivel de riesgo (`RISK_LEVEL`: BAJO, MEDIO, ALTO) de que un trámite exceda su `expected_end_date`.
- [ ] **Flujo Principal — 2. Recomendaciones de Prioridad:** Scoring predictivo para evaluar y priorizar el orden de atención de los trámites.
- [ ] **Flujo Principal — 3. Detección de Anomalías:** Alertas automáticas de saltos de estado o desviaciones irregulares (Isolation Forest/Autoencoder).
- [ ] **Estrategia MongoDB Delta:** Las 3 salidas del modelo ML se insertan de forma limpia en la nueva colección `ml_predictions` referenciando `processId` y `timestamp` (Extended Reference) evitando recálculos pesados en cada consulta del Administrador.
- [ ] **Seguridad Estricta:** Este motor y sus resultados son para consumo exclusivo del `ROLE_ADMINISTRADOR` (UI y Backend blindados).

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Infraestructura:** Nuevo microservicio `bpm-ai-service` (Python/FastAPI/TensorFlow/Scikit-Learn).
- [ ] **Backend ML:** Modelos asíncronos para Predicción de Demora, Recomendaciones de Prioridad y Detección de Anomalías.
- [ ] **Backend Core:** Endpoint que escribe las predicciones en `ml_predictions` (o vía MCP) y retorna resultados a Angular (`@PreAuthorize`).
- [ ] **Frontend (Angular):** Dashboard predictivo con guard de rol estricto.

---

## 🏢 ÉPICA 7: Autenticación y Seguridad

### 🚀 FEATURE 7.1: Autenticación JWT y Control de Roles

- **Harness Feature Flag ID:** `ff_auth_jwt`
- **Equivalencia PUDS:** CU-18 — Autenticación y Autorización

#### 📖 HISTORIA DE USUARIO

*Como cualquier usuario del sistema, quiero autenticarme de forma segura y que el sistema me muestre únicamente las funcionalidades y datos que corresponden a mi rol, para garantizar la seguridad de la información.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Flujo Principal:** El usuario ingresa credenciales válidas y recibe un token JWT. Cada petición al backend incluye el token. El backend valida el token y verifica el rol antes de responder.
- [ ] **Flujo Alternativo:** Token expirado o inválido devuelve HTTP 401. Intento de acceso a recurso no autorizado para el rol devuelve HTTP 403.
- [ ] **Restricción No Funcional:** Los roles mínimos del sistema son: Administrador, Funcionario, Cliente. Un usuario puede tener múltiples roles.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Backend:** Implementación JWT con refresh tokens. Middleware de autorización por rol en todos los endpoints sensibles.
- [ ] **Frontend/Mobile:** Interceptor HTTP para adjuntar token. Guard de rutas por rol.

---

### 🚀 FEATURE 7.2: Delegación y Reasignación Masiva de Tareas

- **Harness Feature Flag ID:** `ff_task_reassignment`
- **Equivalencia PUDS:** CU-20 — Delegación Organizacional

#### 📖 HISTORIA DE USUARIO

*Como Administrador, quiero recibir una alerta si un funcionario desactivado o transferido tiene trámites en curso, y poder reasignar masivamente esas tareas a otros funcionarios activos, para evitar cuellos de botella.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] **Flujo Principal:** Cuando se desactiva un funcionario o se le quita un departamento, el sistema comprueba si tiene `task_records` pendientes (`PENDING` o `IN_PROGRESS`). Si es así, alerta al administrador.
- [ ] **Flujo de Reasignación:** El administrador selecciona al funcionario saliente, ve todas sus tareas pendientes, elige a uno o varios funcionarios sustitutos del mismo departamento, y el sistema reasigna (`assignee_id`) las tareas masivamente.
- [ ] **Flujo Alternativo:** El sistema debe notificar a los nuevos responsables vía WebSocket (STOMP / FCM) sobre las tareas reasignadas.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Backend:** Endpoints para consultar tareas pendientes por usuario y mutar masivamente el `assignee_id` de los `task_records`. Integración con `NotificationService` para avisar de la reasignación.
- [ ] **Frontend:** Interfaz de traspaso de tareas en el panel de administración organizacional, habilitada contextualmentente durante un soft-delete o cambio de área.

---

### 🚀 FEATURE 7.3: Autenticación y Registro Autónomo del Cliente (App Móvil)

- **Harness Feature Flag ID:** `ff_mobile_client_auth`
- **Equivalencia PUDS:** CU-01 (Registrar Cliente) + CU-24 (Autenticar Cliente Mobile)

#### 📖 HISTORIA DE USUARIO

*Como Cliente, quiero registrarme con mi CI, nombre, teléfono, correo y contraseña, e iniciar sesión para obtener un JWT, para acceder a mis trámites desde la app móvil sin intervención de un administrador.*

#### 📋 CRITERIOS DE ACEPTACIÓN (DoD)

- [ ] Registro exitoso rechazando CI duplicados.
- [ ] Login con CI/email + contraseña → devuelve JWT.
- [ ] La creación de cuentas con roles de nivel superior (Administrador, Funcionario) está estrictamente denegada desde este endpoint público.

#### 🛠️ TASKS A IMPLEMENTAR (Macro)

- [ ] **Backend:** Endpoints públicos `/api/auth/register` y `/api/auth/login` exclusivos para clientes móviles. Generación de JWT firmado por Spring Boot.
- [ ] **Frontend (Flutter):** Flujo unificado de registro e inicio de sesión en la aplicación móvil respetando los tokens de diseño de `guide-design.md`.

---

## 🛡️ REQUISITOS NO FUNCIONALES (RNF): INTEROPERABILIDAD Y CONTRATOS API-FIRST

Como el sistema emplea **MongoDB** bajo un paradigma de *Schema-on-read* (ausencia de un esquema rígido impuesto por el motor de base de datos), se establece como **Restricción Técnica Crítica (RNF)** que la única capa de validación y garantía de consistencia de los datos sea la API REST/HTTP.

Para cumplir con esto:

1. **Contratos Estrictos:** Antes de iniciar el desarrollo de cualquier cliente (Mobile, Web, AI), debe existir un contrato **OpenAPI (Swagger)** que actúe como barrera de validación.
2. **Requisito Prevío de Desarrollo:** Ningún repositorio front-end o servicio consumidor iniciará su desarrollo sin contar con la documentación oficial de la API (`api-mobile.md`, `api-web.md`, `api-ai.md` generados a partir de Swagger). Esto mitiga el riesgo de que documentos mal formados entren al sistema MongoDB.

## ⚡ REQUISITOS NO FUNCIONALES (RNF): ECOSISTEMA EN TIEMPO REAL (WEBSOCKETS)

Para manejar la alta frecuencia de actualizaciones y colaboración, el sistema debe implementar comunicación bidireccional basada en **WebSockets (STOMP)**. Se requiere explícitamente para los siguientes cuatro casos de uso críticos:

1. **Diseño Colaborativo de Diagramas (Épica 1):** Transmitir deltas de estado (movimiento de nodos, coordenadas, cursores) entre administradores en tiempo real.
2. **Notificaciones Push al Dashboard (Épica 3):** Al enrutar un trámite, el nuevo funcionario responsable debe ver aparecer la tarea en su panel instantáneamente.
3. **Indicadores de Presencia en Documentos (Épica 4):** Mostrar avatares y estado ("en línea", "escribiendo...") alrededor del iframe de ONLYOFFICE.
4. **Notificaciones de Reasignación de Tareas (Épica 7):** Alertas push inmediatas a los sustitutos tras un *Soft-Delete* de un usuario.

## 🗺️ Tabla de Trazabilidad (PUDS)

| CU ID | Nombre del Caso de Uso | Feature ID | HU (resumen) | Colecciones MongoDB |
|-------|------------------------|------------|--------------|---------------------|
| CU-01 | Registrar Cliente | 7.3 | Registro con CI y email | `mobile_clients` |
| CU-02 | Diseño Colaborativo de Política | 1.2 | Edición simultánea de diagrama | `policies`, `active_sessions` |
| CU-03 | Interacción con IA para Diseño | 5.1 | Asistente IA transversal | `policies`, `ai_assistant_logs` |
| CU-04 | Configuración Organizacional | 2.1 | CRUD departamentos y asignación | `departments`, `users` |
| CU-05 | Construcción de Formulario por Nodo | 2.2 | Formularios dinámicos | `policies.nodes.form_schema` |
| CU-06 | Iniciar Trámite | 3.1 | Inicio manual por funcionario | `process_instances` |
| CU-07 | Atender Actividad Asignada | 3.2 | Panel del funcionario | `process_instances.task_records` |
| CU-08 | Consulta de Estado de Trámite | 3.3 | Seguimiento por cliente | `process_instances` |
| CU-09 | Gestión Documental del Trámite | 4.1 | Subir/ver docs en S3 | `documents`, S3 |
| CU-10 | Configuración de Acceso Documental | 4.2 | Permisos por nodo | `policies.nodes.document_permission` |
| CU-11 | Trazabilidad Documental | 4.3 | Auditoría de accesos | `document_audit_logs` |
| CU-12 | Edición Concurrente de Documentos | 4.4 | ONLYOFFICE colaborativo | `onlyoffice_sessions` |
| CU-13 | Llenado de Formulario por Voz | 5.1 | Autocompletar formulario (voz) | `ai_assistant_logs`, `process_instances` |
| CU-14 | Inicio Automático de Trámite | 5.1 | Asignación automática por voz | `policies`, `ai_assistant_logs` |
| CU-15 | Generación Dinámica de Reportes | 5.1 | Reportes por lenguaje natural | `generated_reports` |
| CU-16 | Panel Analítico de Políticas | 6.1 | Dashboard de KPIs | `process_instances` (aggregation) |
| CU-17 | Análisis Predictivo con DL | 6.2 | Predicciones TensorFlow | `ml_predictions` |
| CU-18 | Autenticación y Autorización | 7.1 | JWT y roles | `users` |
| CU-19 | Ciclo de Vida Organizacional | 1.1 | Gestión de funcionarios (soft-delete) | `users`, `process_instances` |
| CU-20 | Delegación Organizacional | 7.2 | Reasignación masiva de tareas | `process_instances.task_records` |
| CU-22 | Configuración de SLAs | 2.3 | Tiempos esperados | `policies`, `process_instances` |
| CU-23 | Visión 360 del Cliente | 4.5 | Tabla maestro-detalle | `process_instances` (Extended Reference) |
| CU-24 | Autenticar Cliente Mobile | 7.3 | Login JWT desde app | `mobile_clients` |

*Documento generado a partir de transcripciones de clase, apuntes manuales y especificaciones del docente. Ciclo 1 (primer parcial) y Ciclo 2 (segundo parcial) del proyecto FlowGov — Materia SW1, 2026.*
