package kh.edu.istad.iam.application.port.out;

import java.time.Instant;

public interface AccountDeactivationRepository {
    void save(String username, String reason, Instant requestedAt);
}
