package com.software.bpm_backend.analytics.application;

import com.software.bpm_backend.analytics.domain.model.KpiCache;
import com.software.bpm_backend.analytics.domain.model.MlPrediction;
import com.software.bpm_backend.analytics.infrastructure.persistence.KpiCacheRepository;
import com.software.bpm_backend.analytics.infrastructure.persistence.MlPredictionRepository;
import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.domain.model.PolicyStatus;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import com.software.bpm_backend.workflow.domain.model.InstanceStatus;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

/**
 * Servicio de analytics y KPIs (BE-40/41/42/43).
 *
 * ARCHITECTURE §Épica 8 — Dashboard de KPIs:
 * - GET /api/v1/analytics/kpis — aggregation MongoDB para métricas (BE-40).
 * - @Scheduled job — actualización periódica cada hora (BE-41).
 * - GET /api/v1/predictions/{processId} — caché de predicciones ML (BE-42).
 * - POST /api/internal/ml/predictions — endpoint para ml-service (BE-43).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AnalyticsService {

    private final ProcessInstanceRepository processInstanceRepository;
    private final PolicyRepository policyRepository;
    private final KpiCacheRepository kpiCacheRepository;
    private final MlPredictionRepository mlPredictionRepository;

    /**
     * Calcula y retorna KPIs para una política en un rango temporal (BE-40).
     *
     * Métricas calculadas:
     * - totalInstances: total de trámites para la política
     * - activeInstances: trámites en estado ACTIVE
     * - completedInstances: trámites COMPLETED
     * - cancelledInstances: trámites CANCELLED
     * - avgCompletionMinutes: tiempo promedio de completación
     * - pendingTasks: total de tareas AVAILABLE o PENDING
     * - completedTasks: total de tareas COMPLETED
     * - bottleneckNodeId: ID del nodo con más tareas pendientes
     *
     * @param policyId ID de la política (requerido si no se quiere global)
     * @param from     Inicio del período (nullable — usa últimos 30 días por defecto)
     * @param to       Fin del período (nullable — usa ahora por defecto)
     */
    public Map<String, Object> getKpis(String policyId, Instant from, Instant to) {
        Instant effectiveTo = to != null ? to : Instant.now();
        Instant effectiveFrom = from != null ? from : effectiveTo.minus(30, ChronoUnit.DAYS);

        List<ProcessInstance> instances;
        if (policyId != null && !policyId.isBlank()) {
            instances = processInstanceRepository.findByPolicyPolicyId(policyId);
        } else {
            instances = processInstanceRepository.findAll();
        }

        // Filtrar por rango temporal
        instances = instances.stream()
                .filter(i -> i.getStartDate() != null
                        && !i.getStartDate().isBefore(effectiveFrom)
                        && !i.getStartDate().isAfter(effectiveTo))
                .toList();

        long total = instances.size();
        long active = instances.stream().filter(i -> i.getStatus() == InstanceStatus.ACTIVE).count();
        long completed = instances.stream().filter(i -> i.getStatus() == InstanceStatus.COMPLETED).count();
        long cancelled = instances.stream().filter(i -> i.getStatus() == InstanceStatus.CANCELLED).count();

        // Tiempo promedio de completación en minutos
        OptionalDouble avgCompletionMinutes = instances.stream()
                .filter(i -> i.getStatus() == InstanceStatus.COMPLETED
                        && i.getStartDate() != null)
                .mapToLong(i -> {
                    // Si la instancia está completada, calculamos el tiempo desde creación
                    // hasta que la última tarea fue completada
                    if (i.getTaskRecords() == null) return 0L;
                    return i.getTaskRecords().stream()
                            .filter(t -> t.getCompletedAt() != null)
                            .mapToLong(t -> ChronoUnit.MINUTES.between(i.getStartDate(), t.getCompletedAt()))
                            .max()
                            .orElse(0L);
                })
                .average();

        // Detectar cuello de botella: nodo con más tareas en estado AVAILABLE/PENDING
        Map<String, Long> pendingByNode = new HashMap<>();
        instances.stream()
                .filter(i -> i.getTaskRecords() != null)
                .flatMap(i -> i.getTaskRecords().stream())
                .filter(t -> t.getStatus() == TaskStatus.AVAILABLE
                        || t.getStatus() == TaskStatus.PENDING)
                .forEach(t -> pendingByNode.merge(t.getNodeId(), 1L, Long::sum));

        String bottleneckNodeId = pendingByNode.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);

        long pendingTasksTotal = pendingByNode.values().stream().mapToLong(Long::longValue).sum();
        long completedTasksTotal = instances.stream()
                .filter(i -> i.getTaskRecords() != null)
                .flatMap(i -> i.getTaskRecords().stream())
                .filter(t -> t.getStatus() == TaskStatus.COMPLETED)
                .count();

        Map<String, Object> result = new HashMap<>();
        result.put("policyId", policyId);
        result.put("from", effectiveFrom.toString());
        result.put("to", effectiveTo.toString());
        result.put("totalInstances", total);
        result.put("activeInstances", active);
        result.put("completedInstances", completed);
        result.put("cancelledInstances", cancelled);
        result.put("avgCompletionMinutes", avgCompletionMinutes.isPresent()
                ? Math.round(avgCompletionMinutes.getAsDouble()) : 0);
        result.put("pendingTasks", pendingTasksTotal);
        result.put("completedTasks", completedTasksTotal);
        result.put("bottleneckNodeId", bottleneckNodeId);

        return result;
    }

    /**
     * Job @Scheduled: actualiza el caché de KPIs cada hora (BE-41).
     *
     * Calcula KPIs para todas las políticas PUBLISHED y los persiste
     * en la colección kpi_cache para respuestas rápidas en el dashboard.
     */
    @Scheduled(cron = "0 0 * * * *") // Cada hora a los 0 minutos
    public void refreshKpiCache() {
        log.info("[KPI JOB] Iniciando actualización periódica de caché de KPIs.");
        Instant now = Instant.now();
        Instant from = now.minus(30, ChronoUnit.DAYS);

        List<Policy> publishedPolicies = policyRepository.findByStatus(PolicyStatus.PUBLISHED);
        log.info("[KPI JOB] Calculando KPIs para {} políticas PUBLISHED.", publishedPolicies.size());

        for (Policy policy : publishedPolicies) {
            try {
                Map<String, Object> metrics = getKpis(policy.getId(), from, now);

                KpiCache existing = kpiCacheRepository.findByPolicyId(policy.getId())
                        .orElse(KpiCache.builder()
                                .policyId(policy.getId())
                                .policyName(policy.getName())
                                .build());

                existing.setPolicyName(policy.getName());
                existing.setMetrics(metrics);
                existing.setPeriodFrom(from);
                existing.setPeriodTo(now);
                existing.setCalculatedAt(now);

                kpiCacheRepository.save(existing);
                log.debug("[KPI JOB] KPI actualizado para política '{}'.", policy.getId());
            } catch (Exception e) {
                log.error("[KPI JOB] Error al calcular KPI para política '{}': {}",
                        policy.getId(), e.getMessage());
            }
        }

        log.info("[KPI JOB] Actualización de KPIs completada. Políticas procesadas: {}",
                publishedPolicies.size());
    }

    /**
     * Consulta predicciones ML vigentes para un trámite (BE-42).
     *
     * @param processInstanceId ID del trámite
     * @return Lista de predicciones activas (validUntil > ahora)
     */
    public List<MlPrediction> getPredictions(String processInstanceId) {
        return mlPredictionRepository.findByProcessInstanceIdAndValidUntilAfter(
                processInstanceId, Instant.now());
    }

    /**
     * Recibe y persiste una predicción del ml-service externo (BE-43).
     *
     * @param processInstanceId ID del trámite
     * @param type              Tipo de predicción (DELAY_RISK, PRIORITY_RECOMMENDATION, ANOMALY)
     * @param value             Datos de la predicción { score, level, description }
     * @param validUntil        Momento hasta el que es válida (opcional, default: 24h)
     * @return MlPrediction persistida
     */
    public MlPrediction savePrediction(String processInstanceId,
                                        String type,
                                        Map<String, Object> value,
                                        Instant validUntil) {
        Instant now = Instant.now();
        Instant effectiveValidUntil = validUntil != null
                ? validUntil
                : now.plus(24, ChronoUnit.HOURS);

        MlPrediction prediction = MlPrediction.builder()
                .processInstanceId(processInstanceId)
                .type(type)
                .value(value)
                .generatedAt(now)
                .validUntil(effectiveValidUntil)
                .build();

        MlPrediction saved = mlPredictionRepository.save(prediction);
        log.info("[ML PREDICTION] Guardada. processId='{}', type='{}', validUntil='{}'",
                processInstanceId, type, effectiveValidUntil);
        return saved;
    }
}
