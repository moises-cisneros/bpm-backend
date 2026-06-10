## 0. Core del Sistema

````mermaid
sequenceDiagram
    autonumber
    actor Admin as Diseñador (Admin)
    actor Cliente as Cliente (App Flutter)
    participant IA as Microservicio IA (Python)
    participant Core as Motor Workflow (Backend)
    actor Funcionario as Funcionario (Panel)
    participant S3 as AWS S3 (Docs)

    Note over Admin, S3: 1. FASE DE DISEÑO (Creación de Plantillas)
    Admin->>Core: Diseña Diagrama en Calles (Asigna Deptos)
    Admin->>Core: Configura formularios y permisos de S3 por nodo
    Admin->>Core: Publica la "Política de Negocio" (Inmutable)

    Note over Cliente, S3: 2. INICIACIÓN (El Trámite del Cliente)
    Cliente->>IA: Envía audio de su necesidad (Ej. "Quiero un medidor")
    IA->>Core: NLP detecta y asigna la Política de Negocio correcta
    Core->>Core: Crea el "Trámite" (Instancia) y su carpeta en S3

    Note over Core, S3: 3. EJECUCIÓN DEL WORKFLOW
    Core->>Funcionario: Enruta la Actividad 1 al panel del Depto. responsable
    Funcionario->>Core: Abre la actividad pendiente
    Funcionario->>S3: Visualiza/Sube documentos a la carpeta del trámite
    Funcionario->>IA: Dicta su informe por voz
    IA->>Core: NLP rellena el formulario dinámico automáticamente
    Funcionario->>Core: Marca la tarea como "Terminada"
    
    Core->>Core: Motor evalúa el flujo (Secuencial, Condicional, Paralelo)
    Core->>Funcionario: Enruta automáticamente al SIGUIENTE Depto.
    
    Note over Core, Funcionario: (El ciclo de ejecución se repite nodo por nodo)
    Core->>Cliente: El flujo llega al nodo final (Trámite Terminado)
````
