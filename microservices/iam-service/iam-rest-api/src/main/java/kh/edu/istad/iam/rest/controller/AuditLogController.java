package kh.edu.istad.iam.rest.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import kh.edu.istad.iam.application.command.RecordAuditLogCommand;
import kh.edu.istad.iam.application.result.AuditLogResult;
import kh.edu.istad.iam.application.usecase.AuditLogUseCase;
import kh.edu.istad.iam.rest.dto.response.LogPageResponse;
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
@RequestMapping("/api/audit-logs")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditLogUseCase logs;

    @GetMapping
    @PreAuthorize("hasAuthority('ROLE_ADMIN') or hasRole('ADMIN')")
    public LogPageResponse<AuditLogResult> listAuditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String search) {
        return LogPageResponse.from(logs.list(page, size, action, search));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AuditLogResult> recordAudit(
            Authentication authentication,
            HttpServletRequest request,
            @RequestBody Map<String, String> body) {
        var command = new RecordAuditLogCommand(
                body.getOrDefault("action", "SYSTEM_EVENT"),
                authentication != null ? authentication.getName() : "system",
                body.getOrDefault("target", "system"), body.getOrDefault("details", ""), request.getRemoteAddr());
        return ResponseEntity.ok(logs.record(command));
    }
}
