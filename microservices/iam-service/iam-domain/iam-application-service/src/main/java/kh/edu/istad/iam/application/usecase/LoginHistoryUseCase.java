package kh.edu.istad.iam.application.usecase;

import java.time.Clock;
import java.util.List;
import kh.edu.istad.iam.application.command.RecordLoginHistoryCommand;
import kh.edu.istad.iam.application.result.LoginHistoryResult;
import kh.edu.istad.iam.application.port.out.LoginHistoryRepository;
import kh.edu.istad.iam.application.port.out.PageResult;

public final class LoginHistoryUseCase {
    private final LoginHistoryRepository repository;
    private final Clock clock;

    public LoginHistoryUseCase(LoginHistoryRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public List<LoginHistoryResult> forUser(String username) {
        return repository.findByUsername(username);
    }

    public PageResult<LoginHistoryResult> list(int page, int size, String filter, String search) {
        var result = repository.findPage(page, size, filter);
        if (search == null || search.isBlank()) return result;

        // Search only the requested page, preserving the original pagination totals.
        String term = search.toLowerCase();
        var matches = result.content().stream().filter(log ->
                contains(log.username(), term) || contains(log.userAgent(), term)
                || contains(log.threatAssessment(), term)
                || (log.ipAddress() != null && log.ipAddress().contains(term))).toList();
        return new PageResult<>(matches, result.page(), result.size(), result.totalElements());
    }

    private boolean contains(String value, String term) {
        return value != null && value.toLowerCase().contains(term);
    }

    public LoginHistoryResult record(RecordLoginHistoryCommand command) {
        return repository.save(command, clock.instant());
    }
}
