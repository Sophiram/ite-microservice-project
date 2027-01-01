package kh.edu.istad.iam.rest.controller;

import java.util.List;
import java.util.Map;
import kh.edu.istad.iam.application.result.StoredSessionResult;
import kh.edu.istad.iam.application.usecase.user.StoredSessionUseCase;
import kh.edu.istad.iam.rest.util.ApiAuthentication;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserSessionController {

    private final StoredSessionUseCase sessions;

    @GetMapping("/admin/sessions")
    @PreAuthorize("hasAuthority('ROLE_ADMIN') or hasRole('ADMIN')")
    public List<StoredSessionResult> getAllSessions() {
        return sessions.list();
    }

    @DeleteMapping("/admin/sessions/{id}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN') or hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> terminateAdminSession(@PathVariable String id) {
        sessions.terminate(id);
        return ResponseEntity.ok(Map.of("success", true, "sessionId", id));
    }

    @DeleteMapping("/admin/sessions/user/{username}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN') or hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> terminateAllUserSessions(@PathVariable String username) {
        sessions.terminateAll(username);
        return ResponseEntity.ok(Map.of("success", true, "username", username));
    }

    @GetMapping("/me/user-sessions")
    @PreAuthorize("isAuthenticated()")
    public List<StoredSessionResult> getMySessions(Authentication authentication) {
        String username = ApiAuthentication.username(authentication);
        return sessions.forUser(username);
    }

    @DeleteMapping("/me/user-sessions/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Map<String, Object>> terminateMySession(
            Authentication authentication, @PathVariable String id) {
        if (!sessions.terminateOwned(ApiAuthentication.username(authentication), id)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(Map.of("success", true, "sessionId", id));
    }

    @DeleteMapping("/me/user-sessions")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Map<String, Object>> terminateMyOtherSessions(Authentication authentication) {
        String username = ApiAuthentication.username(authentication);
        sessions.terminateOthers(username);
        return ResponseEntity.ok(Map.of("success", true));
    }
}
