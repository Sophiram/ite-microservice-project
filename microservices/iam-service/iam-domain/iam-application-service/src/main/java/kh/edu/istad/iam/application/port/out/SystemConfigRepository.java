package kh.edu.istad.iam.application.port.out;

import java.time.Instant;
import java.util.Map;

public interface SystemConfigRepository {
    Map<String, String> findAll();
    void save(String key, String value, Instant updatedAt);
}
