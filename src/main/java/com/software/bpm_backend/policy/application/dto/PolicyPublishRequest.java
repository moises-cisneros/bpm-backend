package com.software.bpm_backend.policy.application.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;

@Getter
@Setter
public class PolicyPublishRequest {

    @NotEmpty
    private Map<String, Integer> slaConfiguration;
}
