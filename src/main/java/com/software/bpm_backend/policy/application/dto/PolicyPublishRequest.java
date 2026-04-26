package com.software.bpm_backend.policy.application.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.Map;

@Getter
@Setter
public class PolicyPublishRequest {

    @NotNull
    private Instant expiresAt;

    @NotEmpty
    private Map<String, Integer> slaConfiguration;
}
