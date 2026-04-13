package com.software.bpm_backend.policy.application.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class PolicyPublishResponse {

    private String id;
    private PolicyLifecycleStatus status;
    private String message;
}
