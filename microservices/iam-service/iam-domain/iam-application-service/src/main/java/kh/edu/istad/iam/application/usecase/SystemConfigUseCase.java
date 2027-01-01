package kh.edu.istad.iam.application.usecase;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import kh.edu.istad.iam.application.port.out.SystemConfigRepository;

public final class SystemConfigUseCase {
    private final SystemConfigRepository repository;
    private final Clock clock;

    public SystemConfigUseCase(SystemConfigRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public Map<String, Object> get() {
        Map<String, Object> result = new HashMap<>();
        repository.findAll().forEach((key, value) -> result.put(key, parse(value)));
        return result;
    }

    public Map<String, Object> save(Map<String, Object> payload) {
        payload.forEach((key, value) -> repository.save(key, String.valueOf(value), clock.instant()));
        return get();
    }

    private Object parse(String value) {
        if ("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value)) {
            return Boolean.parseBoolean(value);
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return value;
        }
    }
}
