package kh.edu.istad.iam.application.port.out;

import java.time.Instant;
import kh.edu.istad.iam.application.command.RecordAuditLogCommand;
import kh.edu.istad.iam.application.result.AuditLogResult;

public interface AuditLogRepository {
    PageResult<AuditLogResult> findPage(int page, int size, String action);
    AuditLogResult save(RecordAuditLogCommand command, Instant createdAt);
}
