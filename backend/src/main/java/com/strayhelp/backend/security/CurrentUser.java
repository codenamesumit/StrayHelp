package com.strayhelp.backend.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.UUID;

// The logged-in caller, reduced to the two facts the service layer needs for
// authorization decisions. Controllers build it from the verified JWT and
// pass it down, so services stay free of Spring Security types and are easy
// to unit test: just call new CurrentUser(someId, false).
public record CurrentUser(UUID id, boolean admin) {

    // JwtAuthenticationToken is what Spring Security puts in the security
    // context after verifying a Bearer token (see SecurityConfig/JwtConfig):
    //   getToken().getSubject() -> the "sub" claim = our user id
    //   getAuthorities()        -> ROLE_USER / ROLE_ADMIN, mapped from the "role" claim
    public static CurrentUser from(JwtAuthenticationToken authentication) {
        UUID id = UUID.fromString(authentication.getToken().getSubject());
        boolean admin = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_ADMIN"::equals);
        return new CurrentUser(id, admin);
    }
}
