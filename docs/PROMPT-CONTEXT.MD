# Documento de Contexto: Fase 5.8 - Reingeniería del Motor de Persistencia y Mapeo de Acciones

Este documento detalla la refactorización obligatoria del flujo de publicación de políticas. Se ha detectado un desacoplamiento crítico: el sistema está generando tareas genéricas sin vincularlas a las acciones configuradas ni a sus respectivos departamentos, lo que provoca el colapso del área Mobile y la invisibilidad de la carga de trabajo.

## 1. Refactorización del Backend (Spring Boot + MongoDB)

El problema raíz reside en que la lógica de "Instanciación" no está heredando los atributos del nodo del diagrama. Se deben realizar los siguientes cambios:

* **Entidades y Modelos:**
    * **TaskRecord:** Debe dejar de ser una entidad genérica. Debe incluir obligatoriamente los campos: `actionType` (Enum), `departmentId` (vinculado al swimlane), y `configuration` (el objeto `formSchema` o configuración específica de la acción).
    * **Mapeo Atómico:** Al persistir una nueva `ProcessInstance`, el servicio debe iterar sobre los nodos de tipo `ACTION` del diagrama y crear un `TaskRecord` que sea un espejo fiel de la configuración definida en el Front-end.
* **Servicios de Publicación:**
    * El `WorkflowService` debe validar que cada tarea generada tenga un `departmentId` válido. Si una acción no tiene departamento asignado, la publicación debe fallar.
    * **Corrección de Flujo:** Asegurar que el paso de un nodo a otro transfiera la configuración del `ActionType` correspondiente para que el funcionario sepa exactamente qué debe completar (ej. si es un `FORM`, debe recibir el esquema de campos).

## 2. Ajustes en el Frontend (Angular + GoJS)

El origen de los datos debe ser íntegro para que el backend pueda procesarlos correctamente.

* **Payload de Publicación:** El servicio que consume `POST /api/v1/policies/{id}/publish` debe enviar un JSON estructurado donde cada acción esté explícitamente vinculada a su `departmentId` y su configuración de `ActionType` (`FORM`, `UPLOAD_DOCUMENT`, etc.).
* **Sincronización de Endpoints:** Actualizar los servicios de Angular para que coincidan con los nuevos DTOs del backend. Es crítico que el Front-end no envíe solo el "dibujo" del diagrama, sino el objeto de negocio completo de cada acción.

## 3. Estabilización de la App Móvil (Flutter)

El área Mobile está sufriendo ciclos infinitos y *crashes* debido a que espera una estructura (`ActionType`) que el backend no está enviando.

* **Consumo de Tareas:** El `TicketRepository` debe ser refactorizado para manejar el nuevo DTO de tareas. La app debe ser capaz de identificar el tipo de acción y renderizar el `DynamicFormWidget` adecuado inmediatamente.
* **Manejo de Nulos y Fallbacks:** Implementar validaciones de seguridad para que, si una tarea llega con una estructura inesperada, la app muestre un error controlado en lugar de intentar mapear campos inexistentes, evitando así el cierre forzado de la aplicación.
* **Lógica de Cumplimiento:** Cada tipo de acción (`FORM`, `UPLOAD_DOCUMENT`, `REGISTER_DATA`, `APPROVAL`, `NOTIFICATION`) debe activar su respectiva lógica de envío (`submit`) para que el backend reconozca la tarea como completada y dispare el siguiente nodo del flujo.

## 4. Matriz de Mapeo de Acciones

Para que el sistema sea funcional, cada tarea en la base de datos debe cumplir con este esquema de configuración:

| ActionType | Configuración Requerida (formSchema) | Acción del Funcionario |
| :--- | :--- | :--- |
| **FORM** | Arreglo de campos (nombre, tipo, requerido). | Llenar campos dinámicos. |
| **UPLOAD_DOCUMENT** | Formatos permitidos y cantidad de archivos. | Subir archivos/fotos. |
| **REGISTER_DATA** | Entidad maestra seleccionada (Cliente/User). | Llenar formulario estándar. |
| **APPROVAL** | Comentario obligatorio y firma (S/N). | ✅ Aprobar / ❌ Rechazar. |
| **NOTIFICATION** | Plantilla de mensaje y destinatario. | Tarea de sistema (Auto-ejecutable). |

---

**Sugerencia de ejecución inmediata:**

1.  **Backend:** Modificar el `PolicyPublishRequest` para que reciba la lista detallada de acciones y sus departamentos.
2.  **Backend:** Ajustar la lógica de creación de la `ProcessInstance` para que los `TaskRecords` iniciales (los que siguen al nodo START) nazcan con su `departmentId` y `ActionType` poblados.
3.  **Mobile:** Actualizar los modelos de datos para que el selector de widgets (`switch cases`) funcione sobre datos reales de la base de datos y no sobre estructuras vacías.