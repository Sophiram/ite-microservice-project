package kh.edu.istad.iam.persistence.adapter;

import java.time.Instant;
import kh.edu.istad.iam.application.port.out.AccountDeactivationRepository;
import kh.edu.istad.iam.persistence.entity.AccountDeactivationEntity;
import kh.edu.istad.iam.persistence.repository.JpaAccountDeactivationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AccountDeactivationPersistenceAdapter implements AccountDeactivationRepository {
    private final JpaAccountDeactivationRepository repository;

    @Override
    public void save(String username, String reason, Instant requestedAt) {
        var entity = new AccountDeactivationEntity();
        entity.setUsername(username);
        entity.setReason(reason);
        entity.setRequestedAt(requestedAt);
        repository.save(entity);
    }
}
