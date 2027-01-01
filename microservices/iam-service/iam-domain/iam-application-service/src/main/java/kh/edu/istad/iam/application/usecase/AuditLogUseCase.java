package kh.edu.istad.iam.application.usecase;

import java.time.Clock;
import kh.edu.istad.iam.application.command.RecordAuditLogCommand;
import kh.edu.istad.iam.application.result.AuditLogResult;
import kh.edu.istad.iam.application.port.out.AuditLogRepository;
import kh.edu.istad.iam.application.port.out.PageResult;

public final class AuditLogUseCase {
    private final AuditLogRepository repository;
    private final Clock clock;

    public AuditLogUseCase(AuditLogRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public PageResult<AuditLogResult> list(int page, int size, String action, String search) {
        var result = repository.findPage(page, size, action);
        if (search == null || search.isBlank()) return result;

        // Search only the requested page, preserving the original pagination totals.
        String term = search.toLowerCase();
        var matches = result.content().stream().filter(log ->
                contains(log.actor(), term) || contains(log.target(), term) || contains(log.details(), term)
                || (log.clientIp() != null && log.clientIp().contains(term))).toList();
        return new PageResult<>(matches, result.page(), result.size(), result.totalElements());
    }

    private boolean contains(String value, String term) {
        return value != null && value.toLowerCase().contains(term);
    }

    public AuditLogResult record(RecordAuditLogCommand command) {
        return repository.save(command, clock.instant());
    }
}
