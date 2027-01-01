package kh.edu.istad.iam.persistence.adapter;

import java.time.Instant;
import kh.edu.istad.iam.application.command.RecordAuditLogCommand;
import kh.edu.istad.iam.application.result.AuditLogResult;
import kh.edu.istad.iam.application.port.out.AuditLogRepository;
import kh.edu.istad.iam.application.port.out.PageResult;
import kh.edu.istad.iam.persistence.mapper.ActivityMapper;
import kh.edu.istad.iam.persistence.repository.JpaAuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AuditLogPersistenceAdapter implements AuditLogRepository {
    private final JpaAuditLogRepository repository;
    private final ActivityMapper mapper;

    @Override
    public PageResult<AuditLogResult> findPage(int page, int size, String action) {
        var pageable = PageRequest.of(page, size);
        var logs = action != null && !action.isBlank() && !"ALL".equalsIgnoreCase(action)
                ? repository.findByActionOrderByCreatedAtDesc(action, pageable)
                : repository.findAllByOrderByCreatedAtDesc(pageable);
        return PersistenceSupport.page(logs, mapper::toResult);
    }

    @Override
    public AuditLogResult save(RecordAuditLogCommand command, Instant createdAt) {
        return mapper.toResult(repository.save(mapper.toEntity(command, createdAt)));
    }
}
