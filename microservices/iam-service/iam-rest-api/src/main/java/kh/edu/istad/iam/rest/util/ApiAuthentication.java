package kh.edu.istad.iam.rest.util;

import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.oauth2.jwt.Jwt;

public final class ApiAuthentication {
    private ApiAuthentication() { }

    public static String username(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authentication required");
        }
        Object username = switch (authentication.getPrincipal()) {
            case Jwt jwt -> jwt.getClaims().get("preferred_username");
            case OAuth2User user -> user.getAttribute("iam_username");
            default -> authentication.getName();
        };
        if (!(username instanceof String value) || value.isBlank()) {
            throw new AccessDeniedException("IAM username required");
        }
        return value;
    }

    public static UUID userUuid(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
