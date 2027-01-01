package kh.edu.istad.iam.application.port.out;

import java.time.Instant;
import java.util.List;
import kh.edu.istad.iam.application.command.RecordLoginHistoryCommand;
import kh.edu.istad.iam.application.result.LoginHistoryResult;

public interface LoginHistoryRepository {
    PageResult<LoginHistoryResult> findPage(int page, int size, String filter);
    List<LoginHistoryResult> findByUsername(String username);
    LoginHistoryResult save(RecordLoginHistoryCommand command, Instant createdAt);
}
