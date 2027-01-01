package kh.edu.istad.iam.persistence.adapter;

import java.time.Instant;
import java.util.List;
import kh.edu.istad.iam.application.command.RecordLoginHistoryCommand;
import kh.edu.istad.iam.application.result.LoginHistoryResult;
import kh.edu.istad.iam.application.port.out.LoginHistoryRepository;
import kh.edu.istad.iam.application.port.out.PageResult;
import kh.edu.istad.iam.persistence.entity.LoginHistoryEntity;
import kh.edu.istad.iam.persistence.mapper.ActivityMapper;
import kh.edu.istad.iam.persistence.repository.JpaLoginHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class LoginHistoryPersistenceAdapter implements LoginHistoryRepository {
    private final JpaLoginHistoryRepository repository;
    private final ActivityMapper mapper;

    @Override
    public PageResult<LoginHistoryResult> findPage(int page, int size, String filter) {
        var pageable = PageRequest.of(page, size);
        Page<LoginHistoryEntity> logs;
        if ("SUSPICIOUS".equalsIgnoreCase(filter)) {
            logs = repository.findBySuspiciousTrueOrderByCreatedAtDesc(pageable);
        } else if ("FAILED".equalsIgnoreCase(filter) || "SUCCESS".equalsIgnoreCase(filter)) {
            logs = repository.findByStatusOrderByCreatedAtDesc(filter.toUpperCase(), pageable);
        } else {
            logs = repository.findAllByOrderByCreatedAtDesc(pageable);
        }
        return PersistenceSupport.page(logs, mapper::toResult);
    }

    @Override
    public List<LoginHistoryResult> findByUsername(String username) {
        return repository.findByUsernameOrderByCreatedAtDesc(username).stream().map(mapper::toResult).toList();
    }

    @Override
    public LoginHistoryResult save(RecordLoginHistoryCommand command, Instant createdAt) {
        return mapper.toResult(repository.save(mapper.toEntity(command, createdAt)));
    }
}
