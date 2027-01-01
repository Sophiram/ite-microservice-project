package kh.edu.istad.iam.rest.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import kh.edu.istad.iam.application.command.RecordLoginHistoryCommand;
import kh.edu.istad.iam.application.result.LoginHistoryResult;
import kh.edu.istad.iam.application.usecase.LoginHistoryUseCase;
import kh.edu.istad.iam.rest.dto.response.LogPageResponse;
import kh.edu.istad.iam.rest.util.ApiAuthentication;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class LoginHistoryController {

    private final LoginHistoryUseCase logs;

    @GetMapping("/me/login-history")
    @PreAuthorize("isAuthenticated()")
    public List<LoginHistoryResult> getMyLoginHistory(Authentication authentication) {
        String username = ApiAuthentication.username(authentication);
        return logs.forUser(username);
    }

    @GetMapping("/admin/login-history")
    @PreAuthorize("hasAuthority('ROLE_ADMIN') or hasRole('ADMIN')")
    public LogPageResponse<LoginHistoryResult> getSystemLoginLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size,
            @RequestParam(required = false, defaultValue = "ALL") String filter,
            @RequestParam(required = false) String search) {
        return LogPageResponse.from(logs.list(page, size, filter, search));
    }

    @PostMapping("/login-history")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<LoginHistoryResult> recordLoginAttempt(
            Authentication authentication, HttpServletRequest request,
            @RequestBody Map<String, Object> body) {
        var command = new RecordLoginHistoryCommand(
                ApiAuthentication.username(authentication),
                String.valueOf(body.getOrDefault("status", "SUCCESS")),
                request.getRemoteAddr(), request.getHeader("User-Agent"),
                String.valueOf(body.getOrDefault("device", "Browser / Unknown")),
                String.valueOf(body.getOrDefault("location", "Phnom Penh, Cambodia")),
                String.valueOf(body.getOrDefault("threatAssessment", "Normal")),
                Boolean.TRUE.equals(body.get("isSuspicious")));
        return ResponseEntity.ok(logs.record(command));
    }
}
