# CLAUDE.md — Convenciones del Proyecto (flow-backend)

Para reglas de comportamiento del agente ver `AGENTS.md`. Para el diseño del sistema ver `ARCHITECTURE.md`.

---

## 1. Estructura de Paquetes (DDD)

Cada módulo funcional (`policy`, `workflow`, `kpi`) replica esta estructura de tres capas. Las dependencias solo fluyen hacia adentro: `infrastructure` → `application` → `domain`.

```
com.flowbackend/
├── policy/
│   ├── domain/
│   │   ├── model/          # Documentos MongoDB (@Document)
│   │   ├── exception/      # Excepciones de negocio (PolicyNotFoundException, etc.)
│   │   └── service/        # Interfaces de servicios de dominio (ports)
│   ├── application/
│   │   ├── usecase/        # Casos de uso (un archivo por acción: PublishPolicyUseCase)
│   │   └── dto/            # Request/Response DTOs
│   └── infrastructure/
│       ├── persistence/    # Repositorios (MongoRepository)
│       ├── web/            # @RestController y @RestControllerAdvice
│       └── messaging/      # Emisión de eventos WebSocket
├── workflow/
│   ├── domain/
│   │   ├── model/
│   │   ├── exception/
│   │   └── statemachine/   # Lógica de la Máquina de Estados (ver ARCHITECTURE.md §3)
│   ├── application/
│   │   └── usecase/
│   └── infrastructure/
│       ├── persistence/
│       └── web/
├── kpi/
│   ├── application/
│   │   └── usecase/
│   └── infrastructure/
│       └── web/
└── shared/
    ├── config/             # WebSocketConfig, MongoConfig, SecurityConfig
    └── web/
        └── advice/         # GlobalExceptionHandler (@RestControllerAdvice)
```

**Regla de dependencias entre módulos**: `workflow` puede referenciar modelos de `policy` (para leer el grafo). `policy` no conoce `workflow`. `kpi` solo lee, no escribe.

---

## 2. Convenciones de Nombrado

| Elemento | Convención | Ejemplo |
|---|---|---|
| Clases | PascalCase | `PublishPolicyUseCase` |
| Métodos y variables | camelCase | `findAvailableTasks()` |
| Constantes | SCREAMING_SNAKE_CASE | `MAX_RETRY_COUNT` |
| Colecciones MongoDB | snake_case plural | `process_instances` |
| Endpoints REST | kebab-case plural | `/api/v1/process-instances` |
| Topics STOMP | kebab-case | `/topic/tickets/{deptId}` |

---

## 3. Regla de Capas — Qué Puede Importar Qué

| Capa | Puede importar | PROHIBIDO importar |
|---|---|---|
| `domain` | Solo JDK, Lombok | `application`, `infrastructure`, Spring |
| `application` | `domain` | `infrastructure` directamente |
| `infrastructure` | `application`, `domain` | Nada fuera del módulo propio sin pasar por `application` |

---

## 4. DTOs y Validación

- Todo DTO de entrada usa `jakarta.validation` (`@NotBlank`, `@NotNull`, `@Valid`).
- Los controllers anotan el body con `@Valid @RequestBody`.
- Los DTOs de respuesta son clases separadas de los `@Document`. Nunca exponer el documento de MongoDB directamente en la respuesta HTTP.

```java
// application/dto/CreatePolicyRequest.java
@Data
public class CreatePolicyRequest {
    @NotBlank
    private String name;
    @NotNull
    private String hostAdminId;
}
```

---

## 5. Checklist Pre-commit

- [ ] ¿Alguna clase usa `@Autowired` en campo? → Reemplazar con `@RequiredArgsConstructor`.
- [ ] ¿Algún `@Document` tiene `@Data`? → Reemplazar con `@Getter` + `@Builder`.
- [ ] ¿Algún servicio retorna `null`? → Envolver en `Optional<T>`.
- [ ] ¿Algún controller expone un `@Document` directamente? → Crear DTO de respuesta.
- [ ] ¿Alguna query vive dentro de un `@Service`? → Mover al repositorio o `MongoTemplate`.
- [ ] ¿Algún módulo de dominio importa una clase de Spring Web? → Corregir dependencia.
