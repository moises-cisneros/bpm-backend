package com.software.bpm_backend.policy.application.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class PolicySummaryResponse {

    private String id;
    private String name;
    private String description;
    private Integer version;
    private PolicyLifecycleStatus status;
    private PolicyMetricsResponse metrics;
}
