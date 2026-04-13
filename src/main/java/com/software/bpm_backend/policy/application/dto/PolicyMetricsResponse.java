package com.software.bpm_backend.policy.application.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class PolicyMetricsResponse {

    private long totalInstances;
    private long activeInstances;
    private long completedInstances;
    private long cancelledInstances;
}
