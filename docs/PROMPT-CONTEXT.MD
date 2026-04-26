# Documento de Contexto: Fase 5.6 - Refinamiento de Tiempos, UI/UX y Sincronización Operativa

Este documento establece las correcciones críticas para el cierre de la Fase 5 y el inicio de la Fase 6. El enfoque principal es la precisión en la gestión de tiempos (SLA), la integridad de la UI/UX y la resolución de la falla de visibilidad de tareas detectada en los logs.

## 1. Refactor de SLA: Inclusión de Minutos (Fullstack)

La gestión de vencimientos debe ser exacta y coincidir con el selector de fecha global.

* **Backend:** Actualizar el DTO de publicación (`PolicyPublishRequest`) y el modelo de `SlaConfiguration` para incluir el campo `minutes`. La lógica de validación de la ruta crítica ahora debe considerar `(días * 1440) + (horas * 60) + minutos`.
* **Frontend (Angular):** El modal de publicación debe incluir un tercer selector numérico para **Minutos**. Este debe restarse del "Tiempo Total Disponible" junto con los días y horas.
* **Mobile (Flutter):** El cronómetro y el cálculo del `deadline` en la tarjeta de tarea debe ser preciso hasta el minuto, reflejando el tiempo exacto configurado desde el administrador.

## 2. Mejoras de UI/UX y Visualización (Web - Angular)

* **Lienzo GoJS:** Al añadir o visualizar *Swimlanes*, el texto visual (label) debe mostrar el **Nombre del Departamento** recuperado del catálogo, no su ID. El ID permanece como dato oculto para el contrato con el backend, pero la UX debe ser amigable.
* **Home Dashboard:** Se requiere una reconstrucción estética y funcional. La página de inicio debe ser un centro de mando con:
  * Tarjetas de acceso rápido a "Políticas" y "KPIs".
  * Monitor de Departamentos: Listado de áreas que, al expandirse, muestren los funcionarios activos y un indicador de si tienen tareas asignadas (`ASSIGNED`) o están libres.

## 3. Conectividad y Variables de Entorno (Mobile - Flutter)

**Prohibición de Hardcode:** Queda estrictamente prohibido el uso de direcciones `localhost`, `127.0.0.1` o URLs de túneles insertadas directamente en el código de servicios o repositorios.

* **Enfoque:** Todas las peticiones deben consumir `API_BASE_URL` y `WS_BASE_URL` desde el archivo `.env`.
* **Corrección de Sintaxis:** Asegurar que `WS_BASE_URL` use el protocolo correcto (ej. `wss://link-del-tunel.loca.lt/ws`) eliminando duplicados de `https://`.

## 4. Auditoría de Flujo: Caso de las "Tareas Invisibles"

Tras analizar los logs de ejecución, se ha detectado que el flujo de asignación se rompe tras el login:

1. **Hecho:** La política se publica y la instancia se crea en `process_instances` con su respectivo `departmentId`.
2. **Hecho:** El funcionario (`comercial@bpm.com`) hace login exitoso.
3. **Falla:** No existe constancia en los logs de que el cliente (Web/Mobile) esté disparando `GET /api/v1/tasks/available`.
4. **Acción Requerida:** * Verificar que el servicio de tareas se ejecute inmediatamente después del apretón de manos (handshake) del socket o el éxito del login.

* Validar que el `departmentId` del usuario en la colección `users` sea idéntico al `departmentId` en el `TaskRecord` de la instancia. Si hay discrepancia, el funcionario jamás verá la tarea aunque el backend responda 200 OK (enviará una lista vacía `[]`).

---

## 5. Resumen de Tareas para Agentes de IA

### Tarea A: Backend (Spring Boot)
>
> "Actualiza el `SlaConfiguration` para soportar minutos. Ajusta `WorkflowService` para que al activar un nodo, el `deadline` sume días, horas y minutos. Verifica que el filtro de `getAvailableTasks` use estrictamente el `departmentId` del JWT contra el del `TaskRecord`."

### Tarea B: Frontend (Angular)
>
> "Corrige el modal de publicación: céntralo, añade botón 'Cancelar' y el selector de 'Minutos'. En el diseñador de GoJS, mapea el `departmentId` de los swimlanes para que el texto visual sea el nombre del departamento. Rediseña la Home con paneles de métricas y monitor de funcionarios."

### Tarea C: Mobile (Flutter)
>
> "Elimina URLs quemadas. Configura el `DioClient` y el `StompClient` para leer exclusivamente del `.env`. Asegúrate de que tras el login se dispare automáticamente la carga de tareas disponibles y que el `TicketCard` muestre el tiempo de vencimiento incluyendo los minutos."

---
**Nota para el equipo:** El objetivo de esta fase es que el sistema sea estéticamente profesional y técnicamente infalible en la gestión del tiempo. No se aceptarán soluciones que no respeten el sistema de diseño o que dependan de configuraciones manuales de red en el código.
