package kh.edu.istad.iam.rest.controller;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import kh.edu.istad.iam.application.command.RecordAuditLogCommand;
import kh.edu.istad.iam.application.port.out.AccountDeactivationRepository;
import kh.edu.istad.iam.application.port.out.AuditLogRepository;
import kh.edu.istad.iam.application.port.out.LoginHistoryRepository;
import kh.edu.istad.iam.application.port.out.PageResult;
import kh.edu.istad.iam.application.port.out.StoredSessionRepository;
import kh.edu.istad.iam.application.port.out.SystemConfigRepository;
import kh.edu.istad.iam.application.result.AuditLogResult;
import kh.edu.istad.iam.application.result.LoginHistoryResult;
import kh.edu.istad.iam.application.result.StoredSessionResult;
import kh.edu.istad.iam.application.usecase.AuditLogUseCase;
import kh.edu.istad.iam.application.usecase.LoginHistoryUseCase;
import kh.edu.istad.iam.application.usecase.SystemConfigUseCase;
import kh.edu.istad.iam.application.usecase.user.RequestAccountDeactivationUseCase;
import kh.edu.istad.iam.application.usecase.user.StoredSessionUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ActivityControllerTest {
    private final Clock clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
    private final TestingAuthenticationToken actor = new TestingAuthenticationToken("sample", null, "ROLE_USER");
    private final AuditLogRepository audit = mock(AuditLogRepository.class);

    @Test
    void deactivationRecordsRequestBeforeAudit() {
        var requests = mock(AccountDeactivationRepository.class);
        var controller = new AccountDeactivationController(new RequestAccountDeactivationUseCase(
                requests, new AuditLogUseCase(audit, clock), clock));
        var response = controller.requestDeactivation(actor, null).getBody();
        var order = inOrder(requests, audit);
        order.verify(requests).save("sample", "User requested", Instant.EPOCH);
        order.verify(audit).save(new RecordAuditLogCommand("DEACTIVATION_REQUESTED", "sample", "sample",
                "Account deactivation requested: User requested", null), Instant.EPOCH);
        assertEquals(Instant.EPOCH.toString(), response.get("requestedAt"));
    }

    @Test
    void searchPreservesUnfilteredPageMetadata() {
        var entry = new AuditLogResult(1L, null, "READ", "sample", null, null, null, Instant.EPOCH);
        when(audit.findPage(1, 10, "READ")).thenReturn(new PageResult<>(List.of(entry), 1, 10, 21));
        var controller = new AuditLogController(new AuditLogUseCase(audit, clock));
        var page = controller.listAuditLogs(1, 10, "READ", "absent");
        assertTrue(page.content().isEmpty());
        assertEquals(21, page.totalElements());
        assertEquals(3, page.totalPages());
        assertEquals(1, page.currentPage());
        assertEquals(List.of(entry), controller.listAuditLogs(1, 10, "READ", "SAMPLE").content());
    }

    @Test
    void loginHistoryUsesPrincipalAndFiltersByThreatAssessment() {
        var history = mock(LoginHistoryRepository.class);
        var entry = new LoginHistoryResult(1L, null, "sample", "FAILED", null, null, null,
                null, "Unusual", true, Instant.EPOCH);
        when(history.findByUsername("sample")).thenReturn(List.of(entry));
        when(history.findPage(0, 10, "FAILED")).thenReturn(new PageResult<>(List.of(entry), 0, 10, 1));
        var controller = new LoginHistoryController(new LoginHistoryUseCase(history, clock));
        assertEquals(List.of(entry), controller.getMyLoginHistory(actor));
        assertEquals(List.of(entry), controller.getSystemLoginLogs(0, 10, "FAILED", "usual").content());
    }

    @Test
    void sessionOperationsUsePrincipal() {
        var sessions = mock(StoredSessionRepository.class);
        var entry = new StoredSessionResult("test", "sample", null, null, null, null, true, null, Instant.EPOCH);
        when(sessions.findByUsername("sample")).thenReturn(List.of(entry));
        var controller = new UserSessionController(new StoredSessionUseCase(sessions));
        assertEquals(List.of(entry), controller.getMySessions(actor));
        verify(sessions, never()).findAll();
        controller.terminateMyOtherSessions(actor);
        verify(sessions).deleteNonCurrent("sample");
    }

    @Test
    void savingConfigReadsBackTypedValues() {
        var config = mock(SystemConfigRepository.class);
        when(config.findAll()).thenReturn(Map.of("flag", "TRUE", "count", "3", "text", "other"));
        var controller = new SystemConfigController(new SystemConfigUseCase(config, clock));
        assertEquals(Map.of("flag", true, "count", 3, "text", "other"),
                controller.saveConfig(Map.of("count", 3)).getBody());
        verify(config).save("count", "3", Instant.EPOCH);
    }
}
