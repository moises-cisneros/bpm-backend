package com.software.bpm_backend.shared.security.annotation;

import com.software.bpm_backend.workflow.domain.model.UserRole;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * Aspecto para procesar la anotación @RequiresRole (BE-48).
 * Valida que el usuario autenticado tenga al menos uno de los roles requeridos.
 */
@Aspect
@Component
public class RequiresRoleAspect {

    @Before("@annotation(requiresRole) || @within(requiresRole)")
    public void checkRole(JoinPoint joinPoint, RequiresRole requiresRole) {
        if (requiresRole == null) {
            // Si la anotación está a nivel de clase
            MethodSignature signature = (MethodSignature) joinPoint.getSignature();
            requiresRole = signature.getMethod().getDeclaringClass().getAnnotation(RequiresRole.class);
        }

        if (requiresRole == null || requiresRole.value().length == 0) {
            return;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("No autenticado.");
        }

        List<String> userRoles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        boolean hasRole = Arrays.stream(requiresRole.value())
                .map(UserRole::name)
                .anyMatch(role -> userRoles.contains("ROLE_" + role));

        if (!hasRole) {
            throw new AccessDeniedException("Acceso denegado: se requiere rol " + Arrays.toString(requiresRole.value()));
        }
    }
}
