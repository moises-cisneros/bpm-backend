package com.software.bpm_backend.workflow.infrastructure.web;

import com.software.bpm_backend.workflow.application.dto.Client360Response;
import com.software.bpm_backend.workflow.application.dto.ClientProcessResponse;
import com.software.bpm_backend.workflow.application.usecase.CustomerUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerUseCase customerUseCase;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<Client360Response>> getCustomers() {
        return ResponseEntity.ok(customerUseCase.getClients360View());
    }

    @GetMapping("/{id}/processes")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<List<ClientProcessResponse>> getCustomerProcesses(@PathVariable String id) {
        return ResponseEntity.ok(customerUseCase.getClientProcesses(id));
    }
}
