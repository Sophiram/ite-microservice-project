package kh.edu.istad.platform.customer.restapi.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

public final class AuthenticatedUserResolver {

    private AuthenticatedUserResolver() {
    }

    public record Identity(UUID iamUserId, String username) { }

    public static Identity resolve(Jwt jwt) {

        if (jwt == null || !(jwt.getClaims().get("sub") instanceof String subject)
                || !(jwt.getClaims().get("preferred_username") instanceof String username)
                || username.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid authenticated user");
        }

        try {
            UUID id = UUID.fromString(subject);
            // UUID.fromString also accepts shortened groups. IAM issues canonical UUIDs.
            if (id.toString().equalsIgnoreCase(subject)) {
                return new Identity(id, username);
            }
        } catch (IllegalArgumentException ignored) {
            // Malformed and non-canonical subjects share the same response.
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid IAM user ID");
    }
}
