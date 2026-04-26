package com.software.bpm_backend.policy.application.dto;

import com.software.bpm_backend.policy.domain.model.Edge;
import com.software.bpm_backend.policy.domain.model.Node;
import com.software.bpm_backend.policy.domain.model.PolicyStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Getter
@Builder
public class PolicyDetailResponse {

    private String id;
    private String name;
    private String description;
    private Integer version;
    private PolicyStatus status;
    private String hostAdminId;
    private List<Node> nodes;
    private List<Edge> edges;
    private Instant publishedAt;
    private Instant expiresAt;
    private Map<String, Integer> slaConfiguration;
}