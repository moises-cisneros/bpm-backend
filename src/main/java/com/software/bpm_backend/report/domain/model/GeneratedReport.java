package com.software.bpm_backend.report.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Colección: generated_reports
 * ARCHITECTURE §3.7
 * Almacena el historial de ejecución de reportes por lenguaje natural.
 * Regla: @Data PROHIBIDO en @Document. Usar @Getter + @Setter + @Builder.
 */
@Document(collection = "generated_reports")
@Getter
@Setter
@Builder
public class GeneratedReport {

    @Id
    private String id;

    @Field("user_id")
    private String userId;

    @Field("query_natural")
    private String queryNatural;

    @Field("query_generated")
    private QueryGenerated queryGenerated;

    @Field("created_at")
    private Instant createdAt;

    @Field("result_summary")
    private ResultSummary resultSummary;

    @Getter
    @Setter
    @Builder
    public static class QueryGenerated {
        private List<Map<String, Object>> pipeline;
    }

    @Getter
    @Setter
    @Builder
    public static class ResultSummary {
        @Field("total_rows")
        private Integer totalRows;

        @Field("execution_time_ms")
        private Long executionTimeMs;
    }
}
