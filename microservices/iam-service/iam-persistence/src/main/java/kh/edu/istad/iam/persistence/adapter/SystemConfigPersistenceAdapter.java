package kh.edu.istad.iam.persistence.adapter;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import kh.edu.istad.iam.application.port.out.SystemConfigRepository;
import kh.edu.istad.iam.persistence.entity.SystemConfigEntity;
import kh.edu.istad.iam.persistence.repository.JpaSystemConfigRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class SystemConfigPersistenceAdapter implements SystemConfigRepository {
    private final JpaSystemConfigRepository repository;

    @Override
    public Map<String, String> findAll() {
        Map<String, String> result = new HashMap<>();
        repository.findAll().forEach(entry -> result.put(entry.getKey(), entry.getValue()));
        return result;
    }

    @Override
    public void save(String key, String value, Instant updatedAt) {
        repository.save(new SystemConfigEntity(key, value, updatedAt));
    }
}
