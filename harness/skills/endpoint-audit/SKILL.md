# SKILL.md — endpoint-audit (bpm-backend)

## ¿Qué hace esta Skill?

`endpoint-audit` es una skill de validación que analiza los controllers REST del backend y verifica que cumplan con los estándares de seguridad, naming y arquitectura definidos para FlowGov.

## Cuándo Iterar

Ejecutar esta skill cuando:

- Se agrega un nuevo endpoint REST al proyecto.
- Se modifica un controller existente.
- Se hace una revisión de seguridad (PR review).
- Se realiza un audit de compliance de API.

---

## Checklist de Auditoría por Endpoint

Para cada endpoint en `/controller/**`, verificar:

### ✅ Seguridad

- [ ] El endpoint tiene `@PreAuthorize` con el rol correcto (ADMINISTRADOR / FUNCIONARIO / CLIENTE).
- [ ] Los endpoints `/api/mcp/**` validan `X-MCP-Api-Key` y **no** usan JWT público.
- [ ] No se retorna `passwordHash` ni datos sensibles en ningún DTO de respuesta.
- [ ] Los endpoints que modifican datos validan que el usuario autenticado es el propietario del recurso.

### ✅ Feature Flags

- [ ] Cada endpoint verifica el feature flag correspondiente con Harness SDK.
- [ ] Si el flag está desactivado, retorna HTTP 501 (Not Implemented) con mensaje descriptivo.

### ✅ Naming y Estructura REST

- [ ] El path sigue el patrón kebab-case: `/api/process-instances/{id}/task-records`.
- [ ] GET para lecturas, POST para creación, PATCH para actualizaciones parciales, DELETE para eliminación.
- [ ] Los IDs de ruta son siempre `String` (ObjectId de MongoDB).

### ✅ Validación de Inputs

- [ ] Los Request Bodies usan `@Valid` y los DTOs tienen anotaciones `@NotNull`, `@NotBlank`, `@Size`.
- [ ] Los parámetros de query tienen valores por defecto definidos.

### ✅ Manejo de Errores

- [ ] Los métodos del service lanzan excepciones tipadas (`PolicyNotFoundException`, `UnauthorizedAccessException`).
- [ ] El `@ControllerAdvice` global captura estas excepciones y retorna el formato estándar `ErrorResponse`.

---

## Cómo Usar la Skill con Copilot

Escribe el siguiente prompt en Copilot Chat apuntando al controller a auditar:

```
@endpoint-audit Audita el archivo PolicyController.java. 
Verifica seguridad por rol, feature flags, naming REST y manejo de errores.
Genera un reporte de hallazgos con la severidad de cada problema.
```

## Scripts de Validación

Ver `/scripts/` para:

- `audit-endpoints.sh`: Ejecuta grep sobre todos los controllers para verificar presencia de `@PreAuthorize`.
- `check-mcp-security.sh`: Verifica que los endpoints MCP no sean accesibles sin API Key.
