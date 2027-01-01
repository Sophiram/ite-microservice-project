package kh.edu.istad.iam.rest.controller;

import java.util.Map;
import kh.edu.istad.iam.application.usecase.user.RequestAccountDeactivationUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class AccountDeactivationController {

    private final RequestAccountDeactivationUseCase deactivation;

    @PostMapping("/deactivate")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Map<String, Object>> requestDeactivation(
            Authentication authentication,
            @RequestBody(required = false) Map<String, String> body) {
        String username = authentication != null ? authentication.getName() : "user";
        String reason = body != null ? body.getOrDefault("reason", "User requested deactivation") : "User requested";

        var result = deactivation.execute(username, reason);
        return ResponseEntity.ok(Map.of(
                "status", result.status(),
                "username", result.username(),
                "requestedAt", result.requestedAt().toString()
        ));
    }
}
