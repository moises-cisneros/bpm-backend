# AGENTS.md — Reglas de Comportamiento para Agentes de IA (flow-backend)

Lectura obligatoria antes de generar o modificar cualquier archivo. Para convenciones de código ver `CLAUDE.md`. Para el diseño del sistema ver `ARCHITECTURE.md`.

---

## 1. Stack Canónico

```
Java 17+         Spring Boot 3.x
MongoDB          Spring Data MongoDB
WebSockets       Spring WebSocket (STOMP)
Lombok           Reducción de boilerplate
Maven            Gestor de dependencias
```

No agregar dependencias fuera de este stack sin aprobación explícita.

---

## 2. Reglas Críticas de Spring Boot

### 2.1 Inyección de Dependencias — Constructor Obligatorio

**PROHIBIDO** `@Autowired` en campos. Toda inyección debe ser por constructor. Con Lombok, usar `@RequiredArgsConstructor` sobre la clase y declarar dependencias como `private final`.

```java
// ✅ CORRECTO
@Service
@RequiredArgsConstructor
public class WorkflowService {
    private final ProcessInstanceRepository instanceRepo;
    private final WorkflowGateway gateway;
}

// ❌ INCORRECTO
@Service
public class WorkflowService {
    @Autowired
    private ProcessInstanceRepository instanceRepo;
}
```

### 2.2 Lombok — Uso Estándar

| Anotación | Uso |
|---|---|
| `@RequiredArgsConstructor` | Inyección por constructor en `@Service`, `@Component` |
| `@Data` | DTOs y clases de valor simples |
| `@Value` | Clases inmutables (records de dominio) |
| `@Builder` | Construcción de documentos y DTOs complejos |
| `@Slf4j` | Logger en cualquier clase que necesite logging |

**PROHIBIDO** `@Data` en documentos de MongoDB (`@Document`). Usar `@Getter` + `@Setter` + `@Builder` explícitos para evitar problemas con `equals/hashCode` en entidades persistidas.

### 2.3 Documentos MongoDB — Anotaciones Obligatorias

```java
// ✅ CORRECTO
@Document(collection = "policies")
@Getter
@Builder
public class Policy {
    @Id
    private String id;           // String — MongoDB ObjectId como String
    // ...
}

// ❌ INCORRECTO — @Data en documentos
@Document(collection = "policies")
@Data
public class Policy { ... }
```

### 2.4 Manejo de Excepciones

- Usar `@RestControllerAdvice` en `infrastructure.web.advice` para manejo global.
- Nunca retornar `500` con un mensaje genérico. Toda excepción de negocio tiene su clase en `domain.exception`.
- **PROHIBIDO** capturar excepciones y relanzar `RuntimeException` genérico.

### 2.5 Repositorios

- Extender `MongoRepository<T, String>` o `ReactiveMongoRepository` si se requiere reactividad.
- Queries complejas con `@Query` o `MongoTemplate` — nunca lógica de query dentro de un `@Service`.
- Los repositorios viven en `infrastructure.persistence`.

---

## 3. Reglas Generales de Actuación

1. **Proponer estructura antes de generar**: para features nuevas, listar los archivos a crear y esperar confirmación.
2. **No modificar `specs/`** sin instrucción explícita.
3. **No usar `var`** en Java. Tipos explícitos siempre.
4. **No usar `null` como valor de retorno** en servicios. Usar `Optional<T>`.
5. **No mezclar capas**: un `@Document` nunca importa una clase de `application` o `infrastructure`. Ver DDD en `CLAUDE.md §3`.
6. **Respetar nombrado de colecciones** definido en `ARCHITECTURE.md §1`.
