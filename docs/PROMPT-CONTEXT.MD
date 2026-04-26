# Documento de Contexto Técnico: Fase 5.7 - Refactorización de Persistencia de Tareas y Consumo Polimórfico

Este documento describe la resolución de un error crítico en el motor de flujo: la falta de vinculación entre las
Acciones de la Política y las Tareas de la Instancia, lo que provoca la pérdida de integridad en la base de datos y
fallos catastróficos en la aplicación móvil.

## 1. Diagnóstico del Error Fatal (Persistencia e Integridad)

Se ha detectado que al ejecutar el endpoint `POST /api/v1/policies/{id}/publish`, el sistema crea una entrada en
`process_instances` pero falla en el mapeo de los nodos de acción:

* **Problema de Mapeo:** Las tareas se están generando como registros genéricos de la política. No se están capturando
  las propiedades específicas de cada nodo (tipo de acción, configuración del formulario, departamento asignado).
* **Consecuencia en DB:** La colección `process_instances` carece de los `TaskRecords` vinculados a sus respectivos
  `departmentId` y `ActionType`.
* **Impacto en Mobile:** Al no existir una estructura de tarea válida, el cliente Flutter entra en un bucle infinito de
  peticiones intentando parsear un objeto nulo o incompleto, derivando en un *crash* por excepción de estructura
  esperada.

## 2. Refactorización del Proceso de Publicación (Backend)

Es imperativo que el `WorkflowService` y el `ProcessInstanceFactory` aseguren que cada tarea activada sea una instancia
fiel de la acción diseñada en la política:

* **Creación de Tareas por Acción:** Al publicar, el sistema debe iterar sobre los nodos de tipo `ACTION` definidos en
  el JSON de la política y transformarlos en objetos `TaskRecord`.
* **Vinculación de Departamento:** Cada tarea debe heredar el `departmentId` del *swimlane* (contenedor) al que
  pertenece para que el filtro por funcionario sea efectivo.
* **Persistencia de Configuración:** El campo `formSchema` o `actionConfig` debe persistirse íntegramente en la tarea.
  Si una acción es un `FORM`, la tarea debe contener los campos definidos; si es `UPLOAD_DOCUMENT`, debe contener las
  restricciones de archivos.

## 3. Consumo y Renderizado Polimórfico (Mobile - Flutter)

La aplicación móvil debe dejar de consumir "tareas genéricas" para pasar a un modelo de consumo por tipo de acción. El
`DynamicFormWidget` debe actuar como el orquestador principal:

* **Mapeo de UI según ActionType:** La lógica de visualización debe disparar el componente correcto basado en el
  enumerado:
    * `FORM`: Renderiza inputs dinámicos.
    * `UPLOAD_DOCUMENT`: Activa los selectores de archivos/cámara.
    * `REGISTER_DATA`: Muestra formularios maestros inmutables.
    * `APPROVAL`: Presenta botones de decisión (Aprobar/Rechazar).
    * `NOTIFICATION`: Muestra aviso de confirmación de lectura.
* **Validación de Carga:** Se debe implementar un *guard* que verifique la existencia del esquema de la acción antes de
  intentar el renderizado, evitando el bucle infinito y mostrando un estado de carga o error controlado.

## 4. Lógica de Avance de Flujo (Cumplimiento de Acción)

La política solo avanzará al siguiente nodo si se cumplen los requisitos de la acción actual:

1. **Captura de Datos:** El funcionario completa la acción (ej. llena el formulario o sube el PDF).
2. **Submit de Tarea:** Se envía el payload a `POST /api/v1/tasks/{taskId}/complete`.
3. **Evaluación de Estado:** El motor de Spring Boot valida los datos recibidos contra el `formSchema` original de la
   tarea.
4. **Transición:** Una vez validado, la tarea cambia a `COMPLETED` y el motor activa el siguiente nodo en el grafo de la
   política.

---

## 5. Instrucciones Directas para el Desarrollo

### Backend (Spring Boot)

> "Refactoriza el flujo de creación de instancias en `WorkflowController`. Asegúrate de que los `TaskRecord` creados en
> MongoDB contengan el `ActionType` y la configuración específica del nodo de la política. Valida que el `departmentId`
> sea el correcto para que aparezca en el tablero del funcionario."

### Mobile (Flutter)

> "Actualiza el `TicketRepository` para manejar de forma segura los tipos de acciones polimórficas. Implementa un manejo
> de excepciones en el `DynamicFormWidget` para evitar ciclos infinitos si la data de la acción está incompleta. El envío
> de la tarea debe incluir el payload configurado en el modal de publicación."

### Base de Datos (MongoDB)

> "Verificar que cada documento en `process_instances` tenga un arreglo de `taskRecords` donde cada elemento posea su
`departmentId`, `status`, `actionType` y `deadline`."

---
**Nota:** Esta refactorización es el puente crítico para que los funcionarios puedan realmente interactuar con las
políticas y hacer que el flujo avance. Sin esto, el sistema es solo un visualizador estático.