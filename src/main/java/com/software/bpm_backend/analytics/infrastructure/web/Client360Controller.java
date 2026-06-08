package com.software.bpm_backend.analytics.infrastructure.web;

import com.software.bpm_backend.analytics.application.dto.Client360Response;
import com.software.bpm_backend.analytics.application.usecase.Client360UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/clients")
@RequiredArgsConstructor
public class Client360Controller {

    private final Client360UseCase client360UseCase;

    @GetMapping("/360-view")
    @PreAuthorize("hasAuthority('ROLE_ADMINISTRADOR')")
    public ResponseEntity<List<Client360Response>> get360View() {
        List<Client360Response> response = client360UseCase.getClients360View();
        return ResponseEntity.ok(response);
    }
}
