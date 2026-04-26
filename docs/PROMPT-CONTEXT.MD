# Documento de Contexto y Resolución Crítica: Fase 5.9 - Estabilidad Móvil, UI/UX y Flujo de Tableros

Este documento detalla la corrección de errores críticos (crashes y bucles infinitos) en la aplicación móvil del Funcionario, junto con la reestructuración obligatoria de la experiencia de usuario (UX) en la pantalla de inicio y el tablero de tareas.

## 1. Resolución de Crashes y Bucles Infinitos (Prioridad Máxima)
La aplicación móvil se está colgando al acceder al tablero debido a peticiones en bucle. Se deben aplicar las siguientes correcciones de arquitectura:
* **Detener mutaciones en el método `build`:** Revisar todos los `Providers` o `Notifiers` (Riverpod) para asegurar que no se estén disparando peticiones HTTP (como `GET /tasks`) dentro de los métodos de construcción de la UI. El consumo de la API debe hacerse en el `onInit`, mediante un `FutureProvider`, o como respuesta a un evento explícito (Pull-to-refresh).
* **Manejo de Errores Silencioso (Home):** Eliminar la pantalla de error invasiva ("No se pudo cargar el resumen inicial"). Si falla la petición o no hay datos, el estado debe manejarlo gracefully:
    * **Cargando:** Mostrar un esqueleto o efecto *shimmer* (*Skeleton loading*).
    * **Vacío:** Mostrar una ilustración de "Estado Vacío" indicando que el funcionario no tiene tareas asignadas, en lugar de lanzar una excepción visual.

## 2. Reestructuración del Tablero de Tareas (Kanban UX)
El tablero actual está sobrecargado y no refleja el ciclo de vida de la tarea. Debe rediseñarse  con un sistema de pestañas (Tabs) o columnas:

* **Tab 1: Por Hacer (Disponibles):** Tareas del departamento que aún nadie ha tomado.
* **Tab 2: Iniciadas (Mis Tareas):** Tareas que el usuario actual ya se autoasignó (`ASSIGNED`).
* **Tab 3: Finalizadas:** Historial de tareas completadas por el usuario.

**Optimización de Carga (Lazy Loading):**
* En las vistas de tablero, **NO** se debe descargar la configuración completa de la tarea (como el `formSchema` o configuraciones de acciones).
* Las tarjetas (`TaskCard`) deben consumir un DTO ligero que solo contenga: `taskId`, `policyName`, `actionDescription` (descripción corta) y `deadline`.

## 3. Flujo de Autoasignación e Inicio de Tarea
* **Asignación Segura:** En la pestaña "Por Hacer", cada tarjeta debe tener un botón **"Asignar"**. Al presionarlo, se debe invocar el `ConfirmBottomSheet` (Doble confirmación).
* **Transición Automática:** Una vez confirmada y ejecutada la llamada a `POST /tasks/{id}/claim`, la aplicación debe mover automáticamente al usuario a la pestaña "Iniciadas" y abrir la vista de detalle de esa tarea para que comience a trabajar.

## 4. Navegación y Validación Interna de la Tarea
La vista de detalle de la tarea (donde el usuario llena el formulario, sube documentos, etc.) debe tener una navegación clara y un control estricto de finalización:

* **AppBar de Navegación:** Incluir siempre una flecha de retroceso (Back button) en la parte superior izquierda para permitir al usuario volver al tablero sin perder su estado de asignación.
* **Botón de Finalizar Condicional:** El botón principal para completar la tarea (ej. "Enviar" o "Finalizar") **debe estar oculto o deshabilitado** hasta que el funcionario cumpla con todos los requisitos de la acción (ej. todos los campos obligatorios del `FORM` estén llenos, o el `UPLOAD_DOCUMENT` tenga el archivo cargado). Una vez validado localmente, el botón se habilita para consumir el endpoint de completado.
