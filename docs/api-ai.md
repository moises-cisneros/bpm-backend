# Contrato API: Inteligencia Artificial (bpm-ai-service ↔ bpm-backend)

Este documento especifica el contrato de la API utilizada para la comunicación entre el servicio backend de AI (`bpm-ai-service`) y el servicio core (`bpm-backend`). Cumple con la restricción **Schema-on-read** al garantizar el mapeo estructurado entre ambos microservicios.

---

## 1. Gateway Principal (Frontend a IA)

### `POST /api/v1/ai/diagram/command`

**Propósito:** Punto de entrada único para el diseño de diagramas colaborativos usando comandos de voz o texto. El backend enriquece la petición y la envía a FastAPI.

- **Seguridad:** Requiere JWT. Roles permitidos: `ADMIN`.
- **Request Body (JSON):**

  ```json
  {
    "prompt": "Crea una actividad de Revisión Legal en el departamento Jurídico",
    "policyId": "uuid-politica"
  }
  ```

- **Response (200 OK):**

  ```json
  {
    "commands": [
      {
        "type": "add_node",
        "payload": {
          "label": "Revisión Legal",
          "department": "Jurídico"
        }
      }
    ],
    "explanation": "He añadido la actividad de Revisión Legal."
  }
  ```

---

## 2. Herramientas MCP (Model Context Protocol)

El AI Service puede invocar herramientas estructuradas de MCP en el backend para consultar estado o inyectar operaciones, garantizando aislamiento y seguridad.

**Endpoint Base:** `POST /api/mcp/tools/{toolName}`

- **Seguridad:** Uso exclusivo por red interna. Requiere header `X-MCP-Api-Key`.

### Herramientas Disponibles

#### A. `apply_diagram_operation`

- **Propósito:** Inyectar una mutación estructural al diagrama de política.
- **Payload (`params`):**

  ```json
  {
    "policy_id": "ObjectId",
    "operation_type": "add_node | connect_nodes | set_condition",
    "data": { ... }
  }
  ```

#### B. `get_form_schema`

- **Propósito:** Obtener el schema JSON de campos requeridos para llenar el formulario de un nodo (para Auto-Fill por voz).
- **Payload (`params`):**

  ```json
  {
    "policy_id": "ObjectId",
    "node_id": "uuid-nodo"
  }
  ```

#### C. `get_policies_catalog`

- **Propósito:** Listar políticas activas como contexto para que el LLM auto-asigne políticas.
- **Payload (`params`):** Vacío `{}`.
- **Response (200 OK):**

  ```json
  [
    {
      "id": "ObjectId",
      "name": "Instalación de Medidor",
      "description": "Flujo para la solicitud e instalación..."
    }
  ]
  ```

#### D. `execute_mongo_query`

- **Propósito:** Ejecutar reportes basados en lenguaje natural traducidos a Aggregation Pipelines (Solo lectura). Registra la ejecución en `generated_reports`.
- **Payload (`params`):**

  ```json
  {
    "collection": "process_instances",
    "pipeline": [ { "$match": { "status": "ACTIVE" } } ]
  }
  ```

---

## 3. Predicciones ML y Caché

### `POST /api/internal/ml/predictions`

**Propósito:** Endpoint asíncrono para que `ml-service` (TensorFlow) escriba las predicciones computadas al caché de la DB Core.

- **Seguridad:** Requiere JWT Interno. Roles permitidos: `ADMIN`.
- **Request Body (JSON):**

  ```json
  {
    "processInstanceId": "ObjectId(ProcessInstance)",
    "type": "DELAY_RISK",
    "value": {
      "score": 0.87,
      "level": "HIGH",
      "description": "Estancado 48h más de la media"
    },
    "validUntil": "2026-06-15T12:00:00Z"
  }
  ```

- **Response (201 Created):** Retorna el documento insertado en MongoDB `ml_predictions`.
