package com.software.bpm_backend.workflow.infrastructure.web;

import com.software.bpm_backend.shared.security.JwtService;
import com.software.bpm_backend.workflow.application.dto.AvailableTaskResponse;
import com.software.bpm_backend.workflow.application.dto.BulkReassignRequest;
import com.software.bpm_backend.workflow.application.dto.ClaimTaskResponse;
import com.software.bpm_backend.workflow.application.dto.CompleteTaskRequest;
import com.software.bpm_backend.workflow.application.dto.CompleteTaskResponse;
import com.software.bpm_backend.workflow.application.dto.AdminTaskKpiResponse;
import com.software.bpm_backend.workflow.application.dto.ReassignTaskRequest;
import com.software.bpm_backend.workflow.application.dto.ReassignTaskResponse;
import com.software.bpm_backend.workflow.application.dto.TaskDetailResponse;
import com.software.bpm_backend.workflow.application.dto.TaskSummaryResponse;
import com.software.bpm_backend.workflow.application.dto.UnclaimTaskResponse;
import com.software.bpm_backend.workflow.application.usecase.BulkReassignTasksUseCase;
import com.software.bpm_backend.workflow.application.usecase.ClaimTaskUseCase;
import com.software.bpm_backend.workflow.application.usecase.CompleteTaskUseCase;
import com.software.bpm_backend.workflow.application.usecase.GetAdminTasksKpiUseCase;
import com.software.bpm_backend.workflow.application.usecase.GetAvailableTasksUseCase;
import com.software.bpm_backend.workflow.application.usecase.GetAssignedTasksUseCase;
import com.software.bpm_backend.workflow.application.usecase.GetCompletedTasksUseCase;
import com.software.bpm_backend.workflow.application.usecase.GetTaskDetailUseCase;
import com.software.bpm_backend.workflow.application.usecase.ReassignTaskUseCase;
import com.software.bpm_backend.workflow.application.usecase.UnclaimTaskUseCase;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Controller de operaciones de tareas/workflow.
 *
 * GET   /api/v1/tasks/available         — Tablero Pull del funcionario (ARCHITECTURE §2.3).
 * POST  /api/v1/tasks/{taskId}/claim    — Auto-asignación atómica (ARCHITECTURE §3.4).
 * PATCH /api/v1/tasks/{taskId}/complete — Completar tarea y avanzar el flujo (ARCHITECTURE §3.1).
 * GET   /api/v1/tasks/pending           — Tareas pendientes de un usuario (BE-52).
 * POST  /api/v1/tasks/bulk-reassign     — Reasignación masiva (BE-53).
 *
 * Todos requieren rol ROLE_FUNCIONARIO o ROLE_ADMIN.
 *
 * AGENTS.md §2.1: inyección por constructor con @RequiredArgsConstructor.
 * CLAUDE.md §4: retorna DTO, no el documento @Document.
 */
@RestController
@RequestMapping("/api/v1/tasks")
@RequiredArgsConstructor
public class WorkflowController {

    private final ClaimTaskUseCase claimTaskUseCase;
    private final UnclaimTaskUseCase unclaimTaskUseCase;
    private final GetAvailableTasksUseCase getAvailableTasksUseCase;
    private final GetAssignedTasksUseCase getAssignedTasksUseCase;
    private final GetCompletedTasksUseCase getCompletedTasksUseCase;
    private final GetTaskDetailUseCase getTaskDetailUseCase;
    private final CompleteTaskUseCase completeTaskUseCase;
    private final ReassignTaskUseCase reassignTaskUseCase;
    private final GetAdminTasksKpiUseCase getAdminTasksKpiUseCase;
    private final BulkReassignTasksUseCase bulkReassignTasksUseCase;
    private final JwtService jwtService;

    /**
     * Obtiene las tareas AVAILABLE para el departamento del funcionario autenticado.
     *
     * El departmentId se extrae del JWT — el cliente NO envía departmentId.
     * Esto garantiza que un funcionario solo vea tareas de su departamento.
     *
     * @param authHeader  Header Authorization para extraer el claim departmentId del JWT
     * @return lista de AvailableTaskResponse — vacía (200 con []) si no hay tareas
     */
    @GetMapping("/available")
    @PreAuthorize("hasAnyRole('FUNCIONARIO', 'ADMIN')")
    public ResponseEntity<List<TaskSummaryResponse>> getAvailableTasks(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestHeader("Authorization") String authHeader) {

        String token = authHeader.substring(7);

        String departmentId = extractDepartmentId(token);

        String userId = userDetails.getUsername();
        boolean isAdmin = hasAdminRole(userDetails);
        List<TaskSummaryResponse> tasks = getAvailableTasksUseCase.execute(departmentId, userId, isAdmin);

        return ResponseEntity.ok(tasks);
    }

    @GetMapping("/assigned")
    @PreAuthorize("hasAnyRole('FUNCIONARIO', 'ADMIN')")
    public ResponseEntity<List<TaskSummaryResponse>> getAssignedTasks(
            @AuthenticationPrincipal UserDetails userDetails) {
        String userId = userDetails.getUsername();
        List<TaskSummaryResponse> tasks = getAssignedTasksUseCase.execute(userId);
        return ResponseEntity.ok(tasks);
    }

    @GetMapping("/completed")
    @PreAuthorize("hasAnyRole('FUNCIONARIO', 'ADMIN')")
    public ResponseEntity<List<TaskSummaryResponse>> getCompletedTasks(
            @AuthenticationPrincipal UserDetails userDetails) {
        String userId = userDetails.getUsername();
        List<TaskSummaryResponse> tasks = getCompletedTasksUseCase.execute(userId);
        return ResponseEntity.ok(tasks);
    }

    @GetMapping("/{taskId}")
    @PreAuthorize("hasAnyRole('FUNCIONARIO', 'ADMIN')")
    public ResponseEntity<TaskDetailResponse> getTaskDetail(
            @PathVariable String taskId) {
        TaskDetailResponse response = getTaskDetailUseCase.execute(taskId);
        return ResponseEntity.ok(response);
    }

    /**
     * Reclama atómicamente una tarea disponible para el funcionario autenticado.
     *
     * El departmentId del funcionario se extrae del JWT (claim embebido en el login).
     * Esto evita que el cliente manipule el departamento en la petición.
     *
     * @param taskId      ID del TaskRecord embebido en ProcessInstance
     * @param userDetails Principal extraído del SecurityContext por Spring Security
     * @param authHeader  Header Authorization para extraer el claim departmentId del JWT
     */
    @PostMapping("/{taskId}/claim")
    @PreAuthorize("hasAnyRole('FUNCIONARIO', 'ADMIN')")
    public ResponseEntity<ClaimTaskResponse> claimTask(
            @PathVariable String taskId,
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestHeader("Authorization") String authHeader) {

        String token = authHeader.substring(7);

        // Extraer departmentId del JWT — el cliente no puede manipularlo
        String departmentId = extractDepartmentId(token);

        String assigneeId = userDetails.getUsername();

        ClaimTaskResponse response = claimTaskUseCase.execute(taskId, assigneeId, departmentId);

        return ResponseEntity.ok(response);
    }

    /**
     * Libera una tarea IN_PROGRESS devolviéndola a AVAILABLE.
     */
    @PostMapping("/{taskId}/unclaim")
    @PreAuthorize("hasAnyRole('FUNCIONARIO', 'ADMIN')")
    public ResponseEntity<UnclaimTaskResponse> unclaimTask(
            @PathVariable String taskId,
            @AuthenticationPrincipal UserDetails userDetails) {
        
        String userId = userDetails.getUsername();
        UnclaimTaskResponse response = unclaimTaskUseCase.execute(taskId, userId);
        return ResponseEntity.ok(response);
    }

    /**
     * Completa una tarea IN_PROGRESS y avanza la máquina de estados.
     *
     * El funcionario envía el formData del formulario del nodo.
     * La máquina de estados evalúa las condiciones de las aristas salientes,
     * libera las siguientes tareas y emite eventos WebSocket.
     *
     * ARCHITECTURE §3.1 — Flujo al completar una tarea.
     *
     * @param taskId  UUID del TaskRecord en estado IN_PROGRESS
     * @param request CompleteTaskRequest con formData (obligatorio, puede estar vacío {})
     * @return CompleteTaskResponse con taskStatus=COMPLETED e instanceStatus actualizado
     */
    @PatchMapping("/{taskId}/complete")
    @PreAuthorize("hasAnyRole('FUNCIONARIO', 'ADMIN')")
    public ResponseEntity<CompleteTaskResponse> completeTask(
            @PathVariable String taskId,
            @Valid @RequestBody CompleteTaskRequest request) {

        CompleteTaskResponse response = completeTaskUseCase.execute(taskId, request.getFormData());

        return ResponseEntity.ok(response);
    }

    @GetMapping("/admin/kpi")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdminTaskKpiResponse>> getAdminTasksKpi() {
        return ResponseEntity.ok(getAdminTasksKpiUseCase.execute());
    }

    @PostMapping("/{taskId}/reassign")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ReassignTaskResponse> reassignTask(
            @PathVariable String taskId,
            @AuthenticationPrincipal UserDetails userDetails,
            @Valid @RequestBody ReassignTaskRequest request) {
        ReassignTaskResponse response = reassignTaskUseCase.execute(
                taskId,
                userDetails.getUsername(),
                request.getNewDeadlineMinutes());
        return ResponseEntity.ok(response);
    }

    /**
     * Verifica si el UserDetails tiene ROLE_ADMIN usando las autoridades de Spring Security.
     * Fuente de verdad canónica: el SecurityContext ya validó el JWT antes de llegar aquí.
     */
    private boolean hasAdminRole(UserDetails userDetails) {
        return userDetails.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    /**
     * Lista las tareas PENDING/IN_PROGRESS de un funcionario específico (BE-52).
     * Usado antes de desactivar al usuario para planificar la reasignación.
     */
    @GetMapping("/pending")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<BulkReassignTasksUseCase.PendingTaskSummary>> getPendingTasksByUser(
            @RequestParam String userId) {
        return ResponseEntity.ok(bulkReassignTasksUseCase.getPendingTasksByUser(userId));
    }

    /**
     * Reasignación masiva de tareas de un funcionario a otro (BE-53).
     * Reasigna todas las tareas PENDING/IN_PROGRESS del usuario saliente al nuevo responsable.
     * Emite evento STOMP /topic/tasks/{newUserId} para cada tarea reasignada.
     */
    @PostMapping("/bulk-reassign")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<BulkReassignTasksUseCase.BulkReassignResult> bulkReassign(
            @Valid @RequestBody BulkReassignRequest request) {
        BulkReassignTasksUseCase.BulkReassignResult result =
                bulkReassignTasksUseCase.bulkReassign(request.getFromUserId(), request.getToUserId());
        return ResponseEntity.ok(result);
    }

    private String extractDepartmentId(String token) {
        Object rawClaim = jwtService.extractClaim(token, claims -> claims.get("departmentId"));
        if (rawClaim instanceof String value) {
            return value;
        }
        if (rawClaim instanceof Map<?, ?> map) {
            Object oid = map.get("$oid");
            if (oid instanceof String value) {
                return value;
            }
        }
        return rawClaim != null ? String.valueOf(rawClaim) : null;
    }
}
