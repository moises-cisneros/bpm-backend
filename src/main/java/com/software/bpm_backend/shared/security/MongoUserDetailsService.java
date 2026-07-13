package com.software.bpm_backend.shared.security;

import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Implementación de UserDetailsService que carga el usuario desde MongoDB.
 * Necesario para que JwtAuthenticationFilter pueda verificar el token
 * contra el usuario almacenado.
 *
 * BE-51: Los usuarios con is_active=false no pueden autenticarse.
 * AGENTS.md §2.1: inyección por constructor con @RequiredArgsConstructor.
 */
@Service
@RequiredArgsConstructor
public class MongoUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        SystemUser user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + email));

        // BE-51: Bloquear login a usuarios desactivados por soft-delete
        if (!user.isActive()) {
            throw new UsernameNotFoundException(
                    "La cuenta de usuario '" + email + "' ha sido desactivada.");
        }

        List<SimpleGrantedAuthority> authorities = user.getRole() != null 
                ? List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())) 
                : List.of();

        return User.builder()
                .username(user.getEmail())
                .password(user.getPassword())
                .authorities(authorities)
                .build();
    }
}
