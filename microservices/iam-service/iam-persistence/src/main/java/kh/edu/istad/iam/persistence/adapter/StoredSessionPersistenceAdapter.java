package kh.edu.istad.iam.persistence.adapter;

import java.util.List;
import kh.edu.istad.iam.application.port.out.StoredSessionRepository;
import kh.edu.istad.iam.application.result.StoredSessionResult;
import kh.edu.istad.iam.persistence.mapper.ActivityMapper;
import kh.edu.istad.iam.persistence.repository.JpaUserSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
public class StoredSessionPersistenceAdapter implements StoredSessionRepository {
    private final JpaUserSessionRepository sessions;
    private final ActivityMapper mapper;

    @Override
    public List<StoredSessionResult> findAll() {
        return sessions.findAllByOrderByCreatedAtDesc().stream().map(mapper::toResult).toList();
    }

    @Override
    public List<StoredSessionResult> findByUsername(String username) {
        return sessions.findByUsernameOrderByCreatedAtDesc(username).stream().map(mapper::toResult).toList();
    }

    @Override
    public void deleteById(String id) {
        sessions.deleteById(id);
    }

    @Override
    @Transactional
    public boolean deleteByIdAndUsername(String id, String username) {
        return sessions.deleteByIdAndUsername(id, username) == 1;
    }

    @Override
    @Transactional
    public void deleteByUsername(String username) {
        sessions.deleteByUsername(username);
    }

    @Override
    @Transactional
    public void deleteNonCurrent(String username) {
        sessions.findByUsernameOrderByCreatedAtDesc(username).stream()
                .filter(session -> !Boolean.TRUE.equals(session.getCurrent()))
                .forEach(sessions::delete);
    }
}
