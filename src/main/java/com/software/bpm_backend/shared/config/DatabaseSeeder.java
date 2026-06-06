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
 *   Departamentos: Medición, Comercial, Técnico, Administración
 *   Usuarios:
 *     - admin@bpm.com        / admin123     → ROLE_ADMIN
 *     - medicion@bpm.com     / func123      → ROLE_FUNCIONARIO (Medición)
 *     - comercial@bpm.com    / func123      → ROLE_FUNCIONARIO (Comercial)
 *     - tecnico@bpm.com      / func123      → ROLE_FUNCIONARIO (Técnico)
 *     - administracion@bpm.com / func123    → ROLE_FUNCIONARIO (Administración)
 *     - cliente@bpm.com      / cliente123   → ROLE_CLIENTE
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
        Map<String, String> deptIdByName = seedDepartments();
        seedUsers(deptIdByName);
    }

    /**
     * Crea o actualiza los departamentos base y retorna un Map nombre → id real de MongoDB.
     * Los IDs son generados por Mongo al hacer save(); nunca se hardcodean aquí.
     */
    private Map<String, String> seedDepartments() {
        // {name, description, colorCode}
        // colorCode es el color hex para la paleta Swimlane en GoJS del frontend
        List<String[]> depts = List.of(
                new String[]{"Medición",       "Departamento de medidores y lectura de consumo", "#4A90D9"},
                new String[]{"Comercial",      "Departamento comercial y atención al cliente",    "#E67E22"},
                new String[]{"Técnico",        "Departamento de soporte técnico en campo",        "#27AE60"},
                new String[]{"Administración", "Departamento administrativo y financiero",        "#8E44AD"}
        );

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
                log.info("[Seeder] Departamento creado: {} | color={} (id={})", name, colorCode, saved.getId());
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
     * Crea los usuarios usando los IDs reales generados por Mongo en seedDepartments().
     * Los IDs se resuelven dinámicamente del mapa — nunca se hardcodean.
     */
    private void seedUsers(Map<String, String> deptIdByName) {
        // Admin global (sin departamento)
        insertUser("admin@bpm.com", "admin123", "Administrador Global",
                UserRole.ROLE_ADMIN, null);

        // Funcionarios por departamento — IDs dinámicos del seeder
        insertUser("medicion@bpm.com",       "func123", "Funcionario Medición",
                UserRole.ROLE_FUNCIONARIO, deptIdByName.get("Medición"));
        insertUser("comercial@bpm.com",      "func123", "Funcionario Comercial",
                UserRole.ROLE_FUNCIONARIO, deptIdByName.get("Comercial"));
        insertUser("tecnico@bpm.com",        "func123", "Funcionario Técnico",
                UserRole.ROLE_FUNCIONARIO, deptIdByName.get("Técnico"));
        insertUser("administracion@bpm.com", "func123", "Funcionario Administración",
                UserRole.ROLE_FUNCIONARIO, deptIdByName.get("Administración"));

        // Cliente
        insertUser("cliente@bpm.com", "cliente123", "Cliente de Prueba",
                UserRole.ROLE_CLIENTE, null);
    }

    private void insertUser(String email, String rawPassword, String fullName,
                            UserRole role, String departmentId) {
        if (!userRepository.existsByEmail(email)) {
            SystemUser user = userRepository.save(
                    SystemUser.builder()
                            .email(email)
                            .password(passwordEncoder.encode(rawPassword))
                            .fullName(fullName)
                            .role(role)
                            .departmentId(departmentId)
                            .build());
            log.info("[Seeder] Usuario creado: {} | rol={} | dept={} (id={})",
                    email, role.name(), departmentId, user.getId());
        } else {
            log.debug("[Seeder] Usuario '{}' ya existe, omitiendo.", email);
        }
    }
}
