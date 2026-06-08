# AsyncAPI: FlowGov Real-Time Events (WebSockets)

**Versión:** 1.0.0
**Protocolo:** STOMP over WebSocket (SockJS)
**Endpoint Base:** `/ws`

Este documento describe la arquitectura orientada a eventos y en tiempo real del sistema FlowGov, especificando los canales (topics), eventos de emisión y suscripción, y los payloads de los mensajes.

## ⚡ Restricción Crítica de Base de Datos (Estado Efímero)

> **IMPORTANTE:** El estado efímero del diagrama (como los cursores de los usuarios, selecciones temporales y movimientos en tiempo real que aún no han sido confirmados) y el estado de la presencia de los usuarios (quién está en línea, escribiendo, etc.) **NUNCA** deben almacenarse en la colección principal `policies`.
>
> Este estado debe mantenerse exclusivamente en memoria (ej. Redis Pub/Sub, STOMP Broker) o en colecciones separadas de MongoDB con índices TTL (ej. `active_sessions`) para su limpieza automática. Esto evita la sobrecarga de escrituras, bloqueos documentales y degradación de rendimiento en la base transaccional principal.

---

## 📡 Canales y Topics (Subscripciones y Emisiones)

### 1. Diseño Colaborativo de Diagramas (Épica 1)

Transmisión de deltas de estado (movimiento de nodos, coordenadas, cursores) entre administradores en tiempo real.

#### **Suscripción (Subscribe):** `/topic/policy/{policyId}`

- **Descripción:** Los clientes se suscriben a este canal para recibir actualizaciones en tiempo real sobre los cambios que ocurren en un diagrama de política específico.
- **Payload Recibido (Eventos):**
  
  *Evento de Movimiento de Nodo:*

  ```json
  {
    "eventType": "NODE_MOVED",
    "nodeId": "uuid-1234",
    "x": 150,
    "y": 250,
    "timestamp": "2026-06-08T10:00:00Z"
  }
  ```
  
  *Evento de Presencia/Cursor:*

  ```json
  {
    "eventType": "CURSOR_MOVED",
    "userId": "ObjectId-user",
    "name": "María Gómez",
    "color": "#FF6C37",
    "x": 120,
    "y": 450,
    "timestamp": "2026-06-08T10:00:00Z"
  }
  ```

#### **Emisión (Send):** `/app/diagram/{policyId}`

- **Descripción:** Los clientes envían deltas de estado (cambios) al servidor a través de este endpoint STOMP para que sean validados, persistidos (si aplica) y transmitidos (broadcast) a los demás usuarios.
- **Payload a Enviar:** (Mismo formato que el Payload Recibido).

---

### 2. Notificaciones de Tareas al Funcionario (Épica 3)

Al enrutar un trámite o asignar una actividad, el funcionario responsable recibe la tarea en su panel instantáneamente.

#### **Suscripción (Subscribe):** `/topic/tasks/{userId}`

- **Descripción:** Cada funcionario se suscribe a su propio canal personal para recibir notificaciones inmediatas sobre nuevas tareas asignadas a él o a su departamento.
- **Payload Recibido:**

  ```json
  {
    "notificationType": "NEW_TASK",
    "processInstanceId": "ObjectId-process",
    "taskRecordId": "uuid-task",
    "policyName": "Instalación de Medidor",
    "nodeLabel": "Inspección en campo",
    "assignedAt": "2026-06-08T10:05:00Z",
    "priority": "HIGH"
  }
  ```

---

### 3. Reasignación Masiva de Tareas (Épica 9)

Alertas push inmediatas a los funcionarios sustitutos tras el *Soft-Delete* de un usuario o cambio masivo de responsable.

#### **Suscripción (Subscribe):** `/topic/tasks/{userId}` (Mismo canal personal)

- **Descripción:** Además de las nuevas tareas regulares, los funcionarios reciben notificaciones cuando se les han reasignado tareas masivamente.
- **Payload Recibido:**

  ```json
  {
    "notificationType": "TASKS_REASSIGNED",
    "count": 15,
    "previousAssigneeName": "Carlos Rodríguez",
    "message": "Se te han reasignado 15 tareas pendientes de Carlos Rodríguez.",
    "timestamp": "2026-06-08T10:10:00Z"
  }
  ```

---

### 4. Seguimiento de Estado de Trámite

Actualizaciones de estado para el dashboard general o para el seguimiento del cliente.

#### **Suscripción (Subscribe):** `/topic/process/{processId}`

- **Descripción:** Suscripción al estado en tiempo real de un trámite específico.
- **Payload Recibido:**

  ```json
  {
    "eventType": "PROCESS_ADVANCED",
    "processInstanceId": "ObjectId-process",
    "previousNodeId": "uuid-prev",
    "currentNodeId": "uuid-current",
    "status": "ACTIVE",
    "timestamp": "2026-06-08T10:15:00Z"
  }
  ```

---

### 5. Indicadores de Presencia en Etherpad (Épica 4)

Mostrar avatares y estado ("en línea", "escribiendo...") alrededor del iframe del editor de documentos.

#### **Suscripción (Subscribe):** `/topic/document/{documentId}/presence`

- **Descripción:** Suscripción a la actividad en tiempo real de los usuarios dentro de una sesión colaborativa de Etherpad.
- **Payload Recibido:**

  ```json
  {
    "eventType": "USER_PRESENCE",
    "documentId": "uuid-doc",
    "userId": "ObjectId-user",
    "name": "Ana López",
    "status": "TYPING",
    "timestamp": "2026-06-08T10:20:00Z"
  }
  ```
