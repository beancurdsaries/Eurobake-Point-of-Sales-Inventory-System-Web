package com.eurobake.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;

/** The signed-in employee, read from the verified JWT rather than from anything the client sends. */
public record CurrentUser(Long id, String username, List<String> roles) {

    public static final String SYSTEM = "system";

    public boolean isAdmin() {
        return roles.contains("ADMIN");
    }

    public static CurrentUser from(Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken token) {
            Object uid = token.getToken().getClaims().get("uid");
            List<String> roles = token.getToken().getClaimAsStringList(SecurityConfig.ROLES_CLAIM);
            return new CurrentUser(uid instanceof Number n ? n.longValue() : null, token.getName(),
                    roles == null ? List.of() : roles);
        }
        if (authentication != null && authentication.isAuthenticated()) {
            return new CurrentUser(null, authentication.getName(), List.of());
        }
        return new CurrentUser(null, SYSTEM, List.of());
    }

    public static CurrentUser current() {
        return from(SecurityContextHolder.getContext().getAuthentication());
    }
}
