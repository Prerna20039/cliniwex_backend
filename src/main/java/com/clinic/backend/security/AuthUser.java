package com.clinic.backend.security;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.security.Principal;
import java.util.List;

/** Identity taken from a verified token. Never built from request parameters. */
public record AuthUser(Long id, Role role, String email) implements Principal {

    @Override
    public String getName() {
        return role + ":" + id;
    }

    public UsernamePasswordAuthenticationToken toAuthentication() {
        return new UsernamePasswordAuthenticationToken(
                this, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }
}
