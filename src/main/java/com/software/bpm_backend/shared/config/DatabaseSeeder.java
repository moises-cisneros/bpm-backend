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

import java.util.List;

/**
 * Seeder de base de datos (Tarea 2).
 *
 * Se ejecuta al arrancar el servidor (ApplicationRunner).
 * Verifica si los datos ya existen antes de insertar (idempotente).
 * Encripta contraseñas con BCrypt via PasswordEncoder.
 *
 * Datos insertados:
 *   Departamentos: Medición, Comercial, Técnico, Administración
 *   Usuarios:
 *     - admin@bpm.com        / admin123     → ROLE_ADMIN
 *     - medicion@bpm.com     / func123      → ROLE_FUNCIONARIO (Medición)
 *     - comercial@bpm.com    / func123      → ROLE_FUNCIONARIO (Comercial)
 *     - tecnico@bpm.com      / func123      → ROLE_FUNCIONARIO (Técnico)
 *     - administracion@bpm.com / func123    → ROLE_FUNCIONARIO (Administración)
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

    @Override
    public void run(ApplicationArguments args) {
        seedDepartments();
        seedUsers();
    }

    private void seedDepartments() {
        List<String[]> depts = List.of(
                new String[]{"Medición",       "Departamento de medidores y lectura de consumo"},
                new String[]{"Comercial",      "Departamento comercial y atención al cliente"},
                new String[]{"Técnico",        "Departamento de soporte técnico en campo"},
                new String[]{"Administración", "Departamento administrativo y financiero"}
        );

        for (String[] dept : depts) {
            String name = dept[0];
            String description = dept[1];
            if (!departmentRepository.existsByName(name)) {
                Department saved = departmentRepository.save(
                        Department.builder()
                                .name(name)
                                .description(description)
                                .build());
                log.info("[Seeder] Departamento creado: {} (id={})", name, saved.getId());
            } else {
                log.debug("[Seeder] Departamento '{}' ya existe, omitiendo.", name);
            }
        }
    }

    private void seedUsers() {
        // Admin global
        insertUser("admin@bpm.com", "admin123", "Administrador Global",
                UserRole.ROLE_ADMIN, null);

        // Funcionarios por departamento
        insertUser("medicion@bpm.com",       "func123", "Funcionario Medición",
                UserRole.ROLE_FUNCIONARIO, "Medición");
        insertUser("comercial@bpm.com",      "func123", "Funcionario Comercial",
                UserRole.ROLE_FUNCIONARIO, "Comercial");
        insertUser("tecnico@bpm.com",        "func123", "Funcionario Técnico",
                UserRole.ROLE_FUNCIONARIO, "Técnico");
        insertUser("administracion@bpm.com", "func123", "Funcionario Administración",
                UserRole.ROLE_FUNCIONARIO, "Administración");
    }

    private void insertUser(String email, String rawPassword, String fullName,
                            UserRole role, String departmentName) {
        if (!userRepository.existsByEmail(email)) {
            SystemUser user = userRepository.save(
                    SystemUser.builder()
                            .email(email)
                            .password(passwordEncoder.encode(rawPassword))
                            .fullName(fullName)
                            .role(role)
                            .departmentName(departmentName)
                            .build());
            log.info("[Seeder] Usuario creado: {} | rol={} | dept={} (id={})",
                    email, role.name(), departmentName, user.getId());
        } else {
            log.debug("[Seeder] Usuario '{}' ya existe, omitiendo.", email);
        }
    }
}
