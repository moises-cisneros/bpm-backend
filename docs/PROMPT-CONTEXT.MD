# Documento de Contexto: Gestión de Tiempos, SLAs y Ciclo de Vida de Tareas

Este documento define la lógica de negocio para la publicación de políticas con tiempos de expiración, la autoasignación de tareas por funcionarios y los mecanismos de control/KPI para el administrador.

## 1. Extensiones al Modelo de Datos (Backend - MongoDB)

Para soportar el control de tiempos, se deben extender las colecciones de `policies` e `instances`:

* **Policy / ProcessInstance:**
  * `publishedAt` (DateTime): Fecha y hora exacta de la publicación.
  * `expiresAt` (DateTime): Fecha límite global para que todo el flujo de la política se complete.
  * `slaConfiguration`: Un mapa o lista que asocie cada `nodeId` con una `estimatedDuration` (en horas/minutos).
* **TaskRecord (Estado de Tarea):**
  * `assignedAt` (DateTime): Momento en que el funcionario hizo el *claim*.
  * `deadline` (DateTime): Fecha límite calculada para esa tarea específica basada en el SLA definido al publicar.
  * `status`: Se añaden los estados virtuales `OVERDUE` (Vencida) y `BLOCKED` (Funcionario penalizado).
* **SystemUser:**
  * `penalizedTaskIds` (List<String>): Lista de IDs de tareas donde el usuario ha sido bloqueado por incumplimiento.

## 2. Flujo de Publicación y Configuración de SLA (Web - Angular)

El administrador ahora tiene una responsabilidad crítica al activar una política:

* **Modal de Publicación:** Al hacer clic en "Publicar", se debe desplegar un modal que exija:
    1. Definir la fecha/hora de vencimiento global (`expiresAt`).
    2. Asignar duraciones a cada nodo de acción. El sistema debe validar que la suma de los tiempos de las tareas (en la ruta crítica) no exceda el tiempo total de la política.
* **Gestor de Reasignación:** En el apartado de KPIs, el admin podrá:
  * Visualizar tareas vencidas.
  * **Reasignar:** Al reasignar, el admin puede extender el `expiresAt` global o "apretar" el calendario de las tareas sucesoras (nodos que aún no se han activado) para mantener la fecha original.

## 3. Experiencia del Funcionario y Autoasignación (Mobile - Flutter)

La aplicación móvil debe reflejar la urgencia de las tareas:

* **Autoasignación Manual:** El funcionario ve las tareas `AVAILABLE` de su departamento. Al hacer *claim*, el cronómetro de su `deadline` personal comienza a correr.
* **Restricción de Bloqueo:** El `GetAvailableTasksUseCase` debe filtrar las tareas si el `userId` se encuentra en la lista de bloqueados de esa instancia específica.
* **Visualización de Tiempo:** Cada ticket en el "Tablero Pull" debe mostrar el tiempo restante. Si la tarea vence, el ticket debe cambiar visualmente y quedar inhabilitado para el funcionario (pasando a gestión del Admin).

## 4. Lógica de Negocio y Reglas de Estado (Spring Boot)

* **Cálculo de Deadlines:** Cuando una tarea pasa de `PENDING` a `AVAILABLE` (porque la anterior terminó), el sistema debe calcular su `deadline` sumando la duración configurada a la hora actual.
* **Validador de Penalización:** Si `now() > task.deadline` y la tarea no está `COMPLETED`, el sistema debe marcarla como vencida y registrar el bloqueo del funcionario asignado en esa instancia.
* **Visibilidad Segmentada:** Se mantiene la regla estricta: los funcionarios **solo** ven tareas de su departamento que estén en estado `AVAILABLE` o que ellos mismos tengan `ASSIGNED`.

---

### Simulación de Ruta Crítica y Gestión de Tiempos (SLA)

Para entender cómo la modificación de la fecha de una tarea afecta al resto del flujo (especialmente en la reasignación), he preparado este simulador interactivo. Puedes ajustar la duración de las tareas y ver cómo impacta en la fecha final de la política.

```json?chameleon
{"component":"LlmGeneratedComponent","props":{"height":"600px","prompt":"Genera un simulador de línea de tiempo para una política de BPM en español. El usuario debe poder definir una fecha de inicio y una fecha de vencimiento global. Debe haber 3 tareas secuenciales (Tarea A, Tarea B, Tarea C). El usuario puede ajustar la duración (en horas) de cada tarea mediante sliders. El widget debe calcular automáticamente si la suma de las tareas excede la fecha de vencimiento global y mostrar una alerta visual (color de advertencia) si el tiempo es insuficiente. Incluye una sección de 'Reasignación' donde, si se aumenta el tiempo de la Tarea A, se vea cómo se 'empujan' o se deben 'acortar' las Tarea B y C para no mover la fecha de vencimiento final. Estilo limpio y profesional.","id":"im_60a6fc7f8b0c7721"}}
```
