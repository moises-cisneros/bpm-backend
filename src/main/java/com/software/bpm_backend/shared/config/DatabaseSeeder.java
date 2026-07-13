package com.software.bpm_backend.shared.config;

import com.software.bpm_backend.policy.domain.model.Department;
import com.software.bpm_backend.policy.infrastructure.persistence.DepartmentRepository;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.domain.model.UserRole;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Seeder de base de datos (Tarea 2).
 *
 * Se ejecuta al arrancar el servidor (ApplicationRunner).
 * Verifica si los datos ya existen antes de insertar (idempotente).
 * Encripta contraseñas con BCrypt via PasswordEncoder.
 *
 * Datos insertados:
 * Departamentos: Medición, Comercial, Técnico, Administración
 * Usuarios:
 * - admin@bpm.com / admin123 → ROLE_ADMIN
 * - medicion@bpm.com / func123 → ROLE_FUNCIONARIO (Medición)
 * - comercial@bpm.com / func123 → ROLE_FUNCIONARIO (Comercial)
 * - tecnico@bpm.com / func123 → ROLE_FUNCIONARIO (Técnico)
 * - administracion@bpm.com / func123 → ROLE_FUNCIONARIO (Administración)
 * - cliente@bpm.com / cliente123 → ROLE_CLIENTE
 *
 * NOTA: La carga inicial garantiza la existencia de los 3 roles principales
 * (ADMINISTRADOR, FUNCIONARIO, CLIENTE) exigidos por el modelo de negocio
 * unificado.
 *
 * AGENTS.md §2.1: inyección por constructor con @RequiredArgsConstructor.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DatabaseSeeder implements ApplicationRunner {

        private final DepartmentRepository departmentRepository;
        private final UserRepository userRepository;
        private final PasswordEncoder passwordEncoder;
        private final com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository policyRepository;

        @Override
        public void run(ApplicationArguments args) {
                log.info("[Seeder] Verificando estado de la BD...");

                Map<String, String> deptIdByName = seedDepartments();
                seedUsers(deptIdByName);
                seedPolicies(deptIdByName);
        }

        /**
         * Crea o actualiza los departamentos base y retorna un Map nombre → id real de
         * MongoDB.
         * Los IDs son generados por Mongo al hacer save(); nunca se hardcodean aquí.
         */
        private Map<String, String> seedDepartments() {
                // {name, description, colorCode}
                // colorCode es el color hex para la paleta Swimlane en GoJS del frontend
                List<String[]> depts = List.of(
                                new String[] { "Medición", "Departamento de medidores y lectura de consumo",
                                                "#4A90D9" },
                                new String[] { "Comercial", "Departamento comercial y atención al cliente", "#E67E22" },
                                new String[] { "Técnico", "Departamento de soporte técnico en campo", "#27AE60" },
                                new String[] { "Administración", "Departamento administrativo y financiero",
                                                "#8E44AD" });

                Map<String, String> deptIdByName = new HashMap<>();

                for (String[] dept : depts) {
                        String name = dept[0];
                        String description = dept[1];
                        String colorCode = dept[2];
                        if (!departmentRepository.existsByName(name)) {
                                Department saved = departmentRepository.save(
                                                Department.builder()
                                                                .name(name)
                                                                .description(description)
                                                                .colorCode(colorCode)
                                                                .build());
                                deptIdByName.put(name, saved.getId());
                                log.info("[Seeder] Departamento creado: {} | color={} (id={})", name, colorCode,
                                                saved.getId());
                        } else {
                                departmentRepository.findByName(name).ifPresent(existing -> {
                                        boolean mustUpdate = existing.getColorCode() == null
                                                        || !colorCode.equals(existing.getColorCode())
                                                        || !description.equals(existing.getDescription());

                                        if (mustUpdate) {
                                                existing.setDescription(description);
                                                existing.setColorCode(colorCode);
                                                departmentRepository.save(existing);
                                                log.info("[Seeder] Departamento actualizado: {} | color={} (id={})",
                                                                name, colorCode, existing.getId());
                                        } else {
                                                log.debug("[Seeder] Departamento '{}' ya existe, omitiendo.", name);
                                        }
                                        // Registrar id real (nuevo o existente)
                                        deptIdByName.put(name, existing.getId());
                                });
                        }
                }

                return deptIdByName;
        }

        /**
         * Crea los usuarios usando los IDs reales generados por Mongo en
         * seedDepartments().
         * Los IDs se resuelven dinámicamente del mapa — nunca se hardcodean.
         */
        private void seedUsers(Map<String, String> deptIdByName) {
        // 3 Administradores
        insertUser("admin@bpm.com", "admin123", "Administrador", "Principal",
                UserRole.ROLE_ADMIN, null, null);
        insertUser("admin2@bpm.com", "admin123", "Administrador", "Secundario",
                UserRole.ROLE_ADMIN, null, null);
        insertUser("admin3@bpm.com", "admin123", "Administrador", "Terciario",
                UserRole.ROLE_ADMIN, null, null);

        // 6 Funcionarios
        insertUser("medicion@bpm.com", "func123", "Funcionario", "Medición 1",
                UserRole.ROLE_FUNCIONARIO, "Medición", deptIdByName);
        insertUser("medicion2@bpm.com", "func123", "Funcionario", "Medición 2",
                UserRole.ROLE_FUNCIONARIO, "Medición", deptIdByName);
        insertUser("comercial@bpm.com", "func123", "Funcionario", "Comercial 1",
                UserRole.ROLE_FUNCIONARIO, "Comercial", deptIdByName);
        insertUser("comercial2@bpm.com", "func123", "Funcionario", "Comercial 2",
                UserRole.ROLE_FUNCIONARIO, "Comercial", deptIdByName);
        insertUser("tecnico@bpm.com", "func123", "Funcionario", "Técnico",
                UserRole.ROLE_FUNCIONARIO, "Técnico", deptIdByName);
        insertUser("administracion@bpm.com", "func123", "Funcionario", "Administración",
                UserRole.ROLE_FUNCIONARIO, "Administración", deptIdByName);

        // 3 Clientes
        insertUser("cliente@bpm.com", "cliente123", "Cliente", "Principal",
                UserRole.ROLE_CLIENTE, null, null);
        insertUser("cliente2@bpm.com", "cliente123", "Cliente", "Secundario",
                UserRole.ROLE_CLIENTE, null, null);
        insertUser("cliente3@bpm.com", "cliente123", "Cliente", "Terciario",
                UserRole.ROLE_CLIENTE, null, null);
        }

    private void insertUser(String email, String rawPassword, String firstName, String lastName,
                            UserRole role, String departmentName, Map<String, String> deptIdByName) {
        if (!userRepository.existsByEmail(email)) {
            SystemUser.DepartmentRef deptRef = null;
            if (departmentName != null && deptIdByName != null) {
                String departmentId = deptIdByName.get(departmentName);
                if (departmentId != null) {
                    deptRef = SystemUser.DepartmentRef.builder().deptId(departmentId).name(departmentName).build();
                }
            }

            SystemUser user = userRepository.save(
                    SystemUser.builder()
                            .email(email)
                            .password(passwordEncoder.encode(rawPassword))
                            .firstName(firstName)
                            .lastName(lastName)
                            .phone("+59171234567")
                            .role(role)
                            .department(deptRef)
                            .build());
            log.info("[Seeder] Usuario creado: {} | role={} | dept={} (id={})",
                    email, role, deptRef != null ? deptRef.getDeptId() : "N/A", user.getId());
        } else {
            SystemUser existing = userRepository.findByEmail(email).get();
            boolean mustUpdate = existing.getRole() == null || existing.getDepartment() == null && departmentName != null;
            if (mustUpdate) {
                existing.setRole(role);
                SystemUser.DepartmentRef deptRef = null;
                if (departmentName != null && deptIdByName != null) {
                    String departmentId = deptIdByName.get(departmentName);
                    if (departmentId != null) {
                        deptRef = SystemUser.DepartmentRef.builder().deptId(departmentId).name(departmentName).build();
                    }
                }
                existing.setDepartment(deptRef);
                userRepository.save(existing);
                log.info("[Seeder] Usuario '{}' actualizado con rol y departamento.", email);
            } else {
                log.debug("[Seeder] Usuario '{}' ya existe, omitiendo.", email);
            }
        }
    }

        private void seedPolicies(Map<String, String> deptIdByName) {
                if (policyRepository.count() > 0) {
                        log.debug("[Seeder] Políticas ya existen, omitiendo.");
                        return;
                }

                String adminId = userRepository.findByEmail("admin@bpm.com").map(SystemUser::getId).orElse("admin@bpm.com");

                com.software.bpm_backend.policy.domain.model.Policy policy = com.software.bpm_backend.policy.domain.model.Policy.builder()
                        .policyGroupId(java.util.UUID.randomUUID().toString())
                        .name("Política de Inspección Técnica")
                        .description("Flujo estándar de inspección de campo y medición")
                        .version(1)
                        .status(com.software.bpm_backend.policy.domain.model.PolicyStatus.PUBLISHED)
                        .createdBy(adminId)
                        .createdAt(java.time.Instant.now())
                        .collaborationMetadata(
                                com.software.bpm_backend.policy.domain.model.CollaborationMetadata.builder()
                                        .originalAuthor(com.software.bpm_backend.policy.domain.model.CollaborationMetadata.AuthorInfo.builder()
                                                .userId(adminId)
                                                .name("Administrador Global")
                                                .build())
                                        .allowedEditors(java.util.List.of(adminId))
                                        .publishedBy(adminId)
                                        .publishedAt(java.time.Instant.now())
                                        .build()
                        )
                        .nodes(java.util.List.of(
                                com.software.bpm_backend.policy.domain.model.Node.builder()
                                        .id("lane-medicion")
                                        .type(com.software.bpm_backend.policy.domain.model.NodeType.SWIMLANE)
                                        .label("Medición")
                                        .departmentId(deptIdByName.get("Medición"))
                                        .build(),
                                com.software.bpm_backend.policy.domain.model.Node.builder()
                                        .id("lane-tecnico")
                                        .type(com.software.bpm_backend.policy.domain.model.NodeType.SWIMLANE)
                                        .label("Técnico")
                                        .departmentId(deptIdByName.get("Técnico"))
                                        .build(),
                                com.software.bpm_backend.policy.domain.model.Node.builder()
                                        .id("node-start")
                                        .type(com.software.bpm_backend.policy.domain.model.NodeType.START)
                                        .departmentId(deptIdByName.get("Medición"))
                                        .group("lane-medicion")
                                        .build(),
                                com.software.bpm_backend.policy.domain.model.Node.builder()
                                        .id("node-1")
                                        .type(com.software.bpm_backend.policy.domain.model.NodeType.ACTION)
                                        .label("Inspección en campo")
                                        .departmentId(deptIdByName.get("Técnico"))
                                        .departmentName("Técnico")
                                        .actionType(com.software.bpm_backend.policy.domain.model.ActionType.FORM)
                                        .documentPermission(com.software.bpm_backend.policy.domain.model.DocumentPermission.VIEW_EDIT)
                                        .group("lane-tecnico")
                                        .build(),
                                com.software.bpm_backend.policy.domain.model.Node.builder()
                                        .id("node-end")
                                        .type(com.software.bpm_backend.policy.domain.model.NodeType.END)
                                        .departmentId(deptIdByName.get("Medición"))
                                        .group("lane-medicion")
                                        .build()
                        ))
                        .edges(java.util.List.of(
                                com.software.bpm_backend.policy.domain.model.Edge.builder()
                                        .id("edge-1")
                                        .sourceNodeId("node-start")
                                        .targetNodeId("node-1")
                                        .build(),
                                com.software.bpm_backend.policy.domain.model.Edge.builder()
                                        .id("edge-2")
                                        .sourceNodeId("node-1")
                                        .targetNodeId("node-end")
                                        .build()
                        ))
                        .build();

                policyRepository.save(policy);
                log.info("[Seeder] Política de prueba insertada (DRAFT)");
        }
}
