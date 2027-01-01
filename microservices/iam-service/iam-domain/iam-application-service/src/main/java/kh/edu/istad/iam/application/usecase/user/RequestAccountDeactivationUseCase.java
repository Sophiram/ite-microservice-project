package kh.edu.istad.iam.application.usecase.user;

import java.time.Clock;
import kh.edu.istad.iam.application.command.RecordAuditLogCommand;
import kh.edu.istad.iam.application.port.out.AccountDeactivationRepository;
import kh.edu.istad.iam.application.result.AccountDeactivationResult;
import kh.edu.istad.iam.application.usecase.AuditLogUseCase;

public final class RequestAccountDeactivationUseCase {
    private final AccountDeactivationRepository requests;
    private final AuditLogUseCase audit;
    private final Clock clock;

    public RequestAccountDeactivationUseCase(AccountDeactivationRepository requests, AuditLogUseCase audit, Clock clock) {
        this.requests = requests;
        this.audit = audit;
        this.clock = clock;
    }

    public AccountDeactivationResult execute(String username, String reason) {
        var requestedAt = clock.instant();
        requests.save(username, reason, requestedAt);
        String status = "DEACTIVATION_REQUESTED";
        audit.record(new RecordAuditLogCommand(status, username, username,
                "Account deactivation requested: " + reason, null));
        return new AccountDeactivationResult(status, username, requestedAt);
    }
}
