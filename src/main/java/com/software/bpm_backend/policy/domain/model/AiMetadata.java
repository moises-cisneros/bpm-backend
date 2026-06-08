package com.software.bpm_backend.policy.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Field;

import java.util.List;

/**
 * Metadatos para clasificación por Inteligencia Artificial.
 */
@Getter
@Setter
@Builder
public class AiMetadata {

    @Field("intent_keywords")
    private List<String> intentKeywords;

    @Field("complexity_score")
    private Integer complexityScore;
}
