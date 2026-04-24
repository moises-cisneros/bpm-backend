# Documento de Contexto: Correcciones y Especificaciones del Sistema BPM

Este documento detalla los puntos críticos a corregir y la definición funcional de los componentes del sistema, abarcando desde la gestión visual en el panel administrativo hasta la lógica de ejecución en el backend y la aplicación móvil.

---

## 1. Correcciones Prioritarias (Gestión de Nodos y UI)

* **Error de Persistencia en ActionType:** Existe un bug en la edición de acciones; al intentar cambiar la configuración, el sistema siempre revierte el valor a `OTHER`.
* **Depuración del Modelo:** Se debe **eliminar por completo** la referencia al tipo de acción `OTHER`. Todas las acciones deben pertenecer estrictamente a los tipos definidos en el enum para evitar estados inconsistentes.
* **Eliminación de Redundancia:** Actualmente se solicita el "Nombre del Nodo" y el "Nombre de la Acción" por separado. Dado que representan la misma entidad, se debe **unificar en un solo campo** para simplificar la asignación.
* **Comportamiento de Swimlanes y Pool:** El redimensionamiento lateral de los *swimlanes* no funciona correctamente. Se requiere:
  * Permitir el estiramiento tanto a lo ancho como a lo alto para acomodar elementos internos.
  * Mantener el alineamiento fijo en un extremo del *Pool* (una "pared" límite) y permitir que el crecimiento se extienda exclusivamente hacia el lado opuesto.

---

## 2. Configuración Dinámica de Acciones (`ActionType`)

Se debe implementar un panel o modal en Angular que configure el `formSchema` (JSONB en Spring Boot) según el tipo de acción seleccionado. La visualización en Flutter dependerá de esta configuración.

### `FORM` (Formulario Dinámico)

* **Admin (Angular):** Permite "armar" el formulario añadiendo N campos con: `nombre_campo`, `tipo` (Numérico, Texto, Desplegable, Checklist), `requerido` y `opciones`.
* **App (Flutter):** El `DynamicFormWidget` interpreta el JSON y renderiza los inputs correspondientes.

### `UPLOAD_DOCUMENT` (Recolección de Evidencia)

* **Admin (Angular):** Configura instrucciones (ej. "Suba foto de CI"), formatos permitidos (JPG, PDF) y si permite carga múltiple.
* **App (Flutter):** Interfaz directa con botones de cámara o selector de archivos.

### `REGISTER_DATA` (Formularios Maestros)

* **Admin (Angular):** Selección de entidad fija (Cliente, Empleado, etc.). No es personalizable campo por campo.
* **App (Flutter):** Formulario rígido con campos estándar (Nombre, Apellido, CI, Dirección, etc.).
* **Backend:** Al procesarse, Spring Boot dispara eventos para persistir los datos en las tablas oficiales, no solo en el historial del trámite.

### `APPROVAL` (Control de Calidad)

* **Admin (Angular):** Define si requiere "Firma Digital" o "Comentario Obligatorio" para rechazos.
* **App (Flutter):** El supervisor ve un resumen de solo-lectura de los pasos previos y decide entre los botones **Aprobar** o **Rechazar**.

### `NOTIFICATION` (Tarea de Sistema)

* **Admin (Angular):** Configura el destinatario (Cliente/Funcionario), el canal (Email/Push) y la plantilla del mensaje.
* **App (Flutter):** No requiere intervención. Es una "Service Task" que el backend ejecuta automáticamente antes de avanzar al siguiente nodo.

---

## 3. Lógica de Nodos de Decisión y Flujos

Los nodos de decisión deben manejar dos comportamientos excluyentes:

### A. Condicional Simple (SI/NO)

* **Restricción de Enlaces:** Las etiquetas de los enlaces de salida están limitadas estrictamente a "SI" y "NO".
* **Automatización:** Si el usuario define un camino como "SI", el sistema debe asignar automáticamente el "NO" al camino opuesto, impidiendo ediciones manuales que rompan la lógica binaria.

### B. Ciclos (Bucles de Flujo)

* **Definición de Repetición:** Permite configurar cuántas veces ($N$) se deben repetir las acciones previas del flujo.
* **Manejo de Puertos:** Si un nodo tiene una entrada y dos salidas, se debe poder establecer el retorno hacia una acción anterior o un flujo paralelo, indicando la cantidad de iteraciones necesarias para romper el ciclo y continuar.

---

## 4. Resumen de Arquitectura de Datos

Para mantener la flexibilidad, el campo `formSchema` en la base de datos actuará de forma polimórfica:

* **FORM:** Guarda un array de objetos de campos.
* **UPLOAD_DOCUMENT:** Guarda restricciones de archivos: `{"maxFiles": 3, "allowed": ["pdf"]}`.
* **APPROVAL:** Guarda requisitos de validación: `{"requireComment": true}`.
* **NOTIFICATION:** Guarda metadatos de envío: `{"templateId": 12, "sendTo": "CLIENT"}`.
