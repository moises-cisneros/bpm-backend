package com.software.bpm_backend.dashboard.infrastructure.web;

import com.software.bpm_backend.dashboard.application.dto.DepartmentStatusResponse;
import com.software.bpm_backend.dashboard.application.usecase.GetDepartmentsStatusUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final GetDepartmentsStatusUseCase getDepartmentsStatusUseCase;

    @GetMapping("/departments-status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<DepartmentStatusResponse>> getDepartmentsStatus() {
        return ResponseEntity.ok(getDepartmentsStatusUseCase.execute());
    }
}
