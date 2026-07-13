package com.software.bpm_backend.workflow.application.dto;

import lombok.Builder;
import lombok.Data;
import java.util.List;

@Data
@Builder
public class Client360Response {
    private String id;
    private String firstName;
    private String lastName;
    private String email;
    private String phone;
    
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean isActive;
    private List<ClientProcessResponse> tramites;
}
