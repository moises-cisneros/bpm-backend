# Documento de Contexto y Correcciones: UI/UX, Lógica de SLA y Dashboard (Fase 5.5)

Este documento detalla las correcciones inmediatas requeridas en la Interfaz de Usuario (Angular y Flutter) y el ajuste en la lógica de cálculo de tiempos (SLA) para la publicación de políticas. No se debe alterar la arquitectura base del backend que ya fue aprobada, sino refinar la experiencia y las reglas de presentación.

## 1. Correcciones Críticas de UI/UX y Estilos

El sistema de diseño no se está aplicando correctamente. Se deben ejecutar las siguientes correcciones:

* **Aplicación Global de Tema:** Forzar la aplicación de las variables de CSS (Angular) y el `ThemeData` (Flutter) definidos en la arquitectura original. Los componentes deben respetar la paleta de colores y tipografía del proyecto.
* **Posicionamiento del Modal de Publicación:** El modal de Angular (desplegado al publicar en el `policy-designer`) aparece cortado en la parte inferior central. Se debe refactorizar su CSS para que tenga un posicionamiento centrado en pantalla (`position: fixed; top: 50%; left: 50%; transform: translate(-50%, -50%);`), con un `max-height` y `overflow-y: auto` si el contenido es muy largo.
* **Controles del Modal:** Es obligatorio agregar un botón de **"Cancelar"** en el modal de publicación que cierre la vista sin emitir ninguna acción y limpie el estado temporal.

## 2. Refactor de la Lógica de Tiempos (SLA) en Publicación

La configuración de tiempos por acción en el modal de publicación debe ser rediseñada para ser intuitiva y matemática:

* **Nombres, no IDs:** El listado de acciones a configurar debe mostrar el `label` o nombre visual del nodo, **nunca** el ID técnico crudo.
* **Unidad de Tiempo (Días y Horas):** Se elimina el uso de "minutos" genéricos. Los selectores deben permitir configurar explícitamente "Días" y "Horas".
* **Calculadora de Tiempo Disponible:** 1.  Al abrir el modal, el usuario define la Fecha y Hora global de vencimiento (`expiresAt`).
  2.  El sistema calcula inmediatamente el **Tiempo Total Disponible** restando la Fecha/Hora Actual a la Fecha/Hora de Vencimiento.
  3.  A medida que el administrador asigna Días/Horas a cada acción, este Tiempo Total Disponible debe disminuir visualmente en pantalla hasta llegar a 0.
  4.  **Validación estricta:** El sistema no debe permitir que la suma del tiempo de las acciones supere el Tiempo Total Disponible (no se puede publicar si el contador llega a números negativos).

## 3. Nuevo Dashboard de Inicio (Home Page - Angular)

La pantalla principal del administrador debe dejar de ser un lienzo vacío y convertirse en un centro de control operativo.

* **Paneles de Navegación Rápida:** Implementar tarjetas interactivas (Widgets) que redirijan a los módulos principales:
  * Gestión de Políticas (Diseñador).
  * Métricas y KPIs.
* **Monitor de Departamentos en Vivo:** * Renderizar tarjetas por cada Departamento existente en el sistema.
  * **Interactividad:** Al hacer clic en un departamento, se debe expandir (o abrir un panel lateral/modal) mostrando la lista de funcionarios activos pertenecientes a esa área.
  * **Estado de Tareas:** Junto al nombre de cada funcionario, se debe indicar visualmente si tienen alguna tarea activa (`ASSIGNED`) en este momento o si están inactivos/libres.

## 4. Base Estable (No Modificar)

Los agentes de IA deben construir sobre lo que ya funciona. **No se debe alterar lo siguiente:**

* **Modelo de Datos Backend:** Los campos `publishedAt`, `expiresAt`, `slaConfiguration` en MongoDB ya están correctos.
* **Seguridad y Penalizaciones:** El bloqueo atómico de `claim` para usuarios en `blockedUserIds` y el endpoint `POST /tasks/{taskId}/reassign` funcionan según el contrato.
* **Cronómetro Mobile:** La validación en Flutter que bloquea la UI si `now > deadline` o el status es `OVERDUE` debe mantenerse. Solo asegúrense de que reciba correctamente la data tras arreglar el modal de Angular.
