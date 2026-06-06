package com.software.bpm_backend.shared.security.annotation;

import com.software.bpm_backend.workflow.domain.model.UserRole;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Anotación para proteger endpoints según el rol del usuario (BE-48).
 * Se procesa mediante RequiresRoleAspect.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresRole {
    UserRole[] value();
}
