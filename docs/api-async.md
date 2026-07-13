# API Async (WebSockets)

### STOMP Endpoint: `/ws`

## Message Mappings (Client -> Server)

### `SEND /app/diagram/{policyId}/update`

- **Controller:** PolicyDiagramController
- **Roles:** `hasRole('ADMIN')`
- **Payload:** `DiagramUpdateRequest`

  ```typescript
  {
    nodes: Node[];
    edges: Edge[];
    applyChanges?: boolean;
    isClearAll?: boolean;
  }
  ```

## Subscriptions (Server -> Client)

### `SUBSCRIBE /topic/diagram/{policyId}`

- **Descripción:** Recibe actualizaciones colaborativas del diagrama (cambios de nodos y aristas).
- **Payload Recibido:** `DiagramUpdateRequest` (mismo formato que el envío).

### `SUBSCRIBE /topic/presence/{policyId}`

- **Descripción:** Recibe la lista de usuarios (administradores) actualmente conectados al diagrama.
- **Payload Recibido:** Lista de objetos `ActiveUser` con coordenadas y avatares.

### `SUBSCRIBE /topic/process/{processId}`

- **Descripción:** Recibe notificaciones sobre eventos del proceso/trámite, por ejemplo cuando una tarea se completa y se avanza en el flujo.
- **Payload Recibido:** Eventos del motor de Workflow.

### `SUBSCRIBE /topic/tasks/{userId}`

- **Descripción:** Notificaciones en tiempo real para un funcionario de que se le ha asignado/reasignado nuevas tareas (usado durante reasignaciones masivas o transiciones del motor).
